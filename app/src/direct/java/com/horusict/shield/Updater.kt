/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * App updates for builds installed outside Google Play. Reads version.json from the
 * GitHub release, downloads the new APK over HTTPS, checks its SHA-256 against
 * version.json, then hands it to Android's installer. Android always asks the user
 * to confirm; the app cannot update itself silently.
 */
object Updater {
    private val META = listOf(
        "https://github.com/Horus-ICT/horus-mobile-releases/releases/download/apk/version.json",
        // the old owner's address, served by GitHub's redirect: a fallback only
        "https://github.com/medhatsaif010/horus-mobile-releases/releases/download/apk/version.json",
    )
    private val allowedHosts = Regex("(^|\\.)(github\\.com|githubusercontent\\.com)$")
    private val sha256Hex = Regex("[0-9a-f]{64}")

    /** GitHub accounts updates may come from: the company, and the old account whose URLs redirect to it. */
    private val owners = META.map { it.removePrefix("https://github.com/").substringBefore('/').lowercase() }.toSet()

    /**
     * The only places an update may come from: HTTPS on GitHub (CLAUDE.md hard rule 3), and on github.com and
     * raw.githubusercontent.com only under our own accounts. The release CDNs (objects. / release-assets.
     * githubusercontent.com) use opaque signed paths with no owner in them, so there only the host is checked;
     * the SHA-256 and the same-signer check still decide what is installed.
     */
    internal fun allowedUrl(u: URL): Boolean {
        val h = u.host.lowercase()
        if (u.protocol != "https" || !allowedHosts.containsMatchIn(h)) return false
        val owner = u.path.trim('/').substringBefore('/').lowercase()
        return when {
            h == "github.com" || h == "www.github.com" || h == "raw.githubusercontent.com" -> owner in owners
            h.endsWith(".github.com") -> false
            else -> true
        }
    }
    internal fun allowedUrl(u: String): Boolean = try { allowedUrl(URL(u)) } catch (e: Exception) { false }

    /** What version.json must say before anything is downloaded: a newer build, from GitHub over HTTPS, with a real SHA-256. */
    internal fun accept(info: UpdateInfo, currentCode: Int): Boolean =
        info.code > currentCode && allowedUrl(info.url) && sha256Hex.matches(info.sha256)

    /** Same signing key (at least one certificate in common) and the same app. Empty means unknown, so it fails. */
    internal fun signersMatch(mine: Set<String>, theirs: Set<String>, newPackage: String?, myPackage: String): Boolean =
        mine.isNotEmpty() && theirs.isNotEmpty() && mine.intersect(theirs).isNotEmpty() && newPackage == myPackage

    /** Blocking. Returns the newer version, or null if this is the latest. Throws on network errors. */
    fun check(): UpdateInfo? {
        var last: Exception? = null
        var text: String? = null
        for (u in META) { try { text = String(Intel.download(u, 20_000), Charsets.UTF_8); break } catch (e: Exception) { last = e } }
        val o = JSONObject(text ?: throw (last ?: Exception("net")))
        val info = UpdateInfo(
            o.optInt("versionCode"), o.optString("versionName"), o.optString("url"),
            o.optString("sha256").lowercase(), o.optString("notes"),
        )
        Prefs.putLong("updateChecked", System.currentTimeMillis())
        // during a staged rollout from Horus Studio only part of the phones are offered the newest version yet
        return if (accept(info, BuildConfig.VERSION_CODE) && Control.offers(info.code)) info else null
    }

    fun canInstall(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        val tries = listOf(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)),
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
        )
        for (i in tries) { try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) { } }
    }

    /** Blocking. Downloads and verifies; returns the file or throws with "sha" / "net". */
    fun download(ctx: Context, info: UpdateInfo, progress: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "HorusShield-${info.code}.apk")
        var cur = URL(info.url)
        for (hop in 0 until 6) {
            if (!allowedUrl(cur)) throw Exception("net")
            val c = cur.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000; c.readTimeout = 60000
            c.setRequestProperty("User-Agent", "HorusShield")
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: throw Exception("net")
                c.disconnect(); cur = URL(cur, loc); continue
            }
            if (code != 200) { c.disconnect(); throw Exception("net") }
            val total = c.contentLengthLong
            val md = MessageDigest.getInstance("SHA-256")
            c.inputStream.use { ins ->
                out.outputStream().use { os ->
                    val buf = ByteArray(32768); var done = 0L; var last = -1
                    while (true) {
                        val n = ins.read(buf); if (n < 0) break
                        os.write(buf, 0, n); md.update(buf, 0, n); done += n
                        if (done > 200_000_000) throw Exception("net")
                        if (total > 0) { val p = (done * 100 / total).toInt(); if (p != last) { last = p; progress(p) } }
                    }
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (hex != info.sha256) { out.delete(); throw Exception("sha") }
            // the new build must be signed with the same key as the app that is running now
            if (!sameSigner(ctx, out)) { out.delete(); throw Exception("sha") }
            return out
        }
        throw Exception("net")
    }

    @Suppress("DEPRECATION")
    private fun signerDigests(ctx: Context, info: android.content.pm.PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory } else info.signatures
        return sigs.orEmpty().map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun sameSigner(ctx: Context, apk: File): Boolean = try {
        val flag = if (Build.VERSION.SDK_INT >= 28) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES else android.content.pm.PackageManager.GET_SIGNATURES
        val pm = ctx.packageManager
        val mine = signerDigests(ctx, pm.getPackageInfo(ctx.packageName, flag))
        val theirs = signerDigests(ctx, pm.getPackageArchiveInfo(apk.path, flag))
        val newInfo = pm.getPackageArchiveInfo(apk.path, 0)
        signersMatch(mine, theirs, newInfo?.packageName, ctx.packageName)
    } catch (e: Exception) { false }

    /** Debug self-test: the signer check must accept the app's own APK. */
    fun signerSelfTest(ctx: Context): Boolean = sameSigner(ctx, File(ctx.applicationInfo.sourceDir))

    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    @Suppress("unused")
    private val sdk = Build.VERSION.SDK_INT
}
