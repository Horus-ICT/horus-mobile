/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/**
 * The bait file (opt-in, Android 10+). Horus Shield puts a file that looks like saved passwords in Downloads, with a
 * link that carries a random token. Nobody has a reason to open that link except someone who took the file, so when
 * horusict.com says it was opened, that is evidence the phone's files were taken (spyware that uploads files, or a
 * person who copied them). It catches only some spyware; when it fires, it is proof rather than a guess.
 *
 * What leaves the phone: once a day, a request to horusict.com/api/canary/<token> with that random token and nothing
 * else. The token says nothing about the person. Off by default; switching it off deletes the file.
 */
object Canary {
    private const val BASE = "https://horusict.com"
    private const val ALPHA = "abcdefghijklmnopqrstuvwxyz234567"
    const val FILE = "passwords_backup.txt"

    val supported: Boolean get() = Build.VERSION.SDK_INT >= 29
    val on: Boolean get() = Prefs.str("canaryToken") != null
    /** When the link was first opened (from the server), 0 if never. */
    val openedAt: Long get() = Prefs.long("canaryOpened")
    val openedCountry: String get() = Prefs.str("canaryCountry") ?: ""

    /** 26 random base32 letters: what the server accepts, and nothing else. */
    internal fun newToken(rnd: SecureRandom = SecureRandom()): String = (1..26).map { ALPHA[rnd.nextInt(32)] }.joinToString("")
    internal fun link(token: String) = "$BASE/c/$token"

    /** Looks like something worth taking; says nothing about Horus Shield except the link's host. */
    internal fun content(token: String) = """Backup - accounts (do not share)

Gmail / Google
  recovery page: ${link(token)}

Bank app + InstaPay
  login help: ${link(token)}

Facebook
  see the same page
"""

    fun enable(ctx: Context): Boolean {
        if (!supported) return false
        val token = newToken()
        return try {
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, FILE)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(content(token).toByteArray(Charsets.UTF_8)) } ?: return false
            Prefs.put("canaryToken", token); Prefs.put("canaryUri", uri.toString())
            Prefs.putLong("canaryOpened", 0L); Prefs.put("canaryCountry", null); Prefs.putLong("canaryChecked", 0L)
            true
        } catch (e: Exception) { false }
    }

    fun disable(ctx: Context) {
        Prefs.str("canaryUri")?.let { try { ctx.contentResolver.delete(Uri.parse(it), null, null) } catch (e: Exception) { } }
        Prefs.put("canaryToken", null); Prefs.put("canaryUri", null)
        Prefs.putLong("canaryOpened", 0L); Prefs.put("canaryCountry", null)
    }

    /** {opened, first, country} from the server's answer; null if it cannot be read. */
    internal fun parse(body: String): Triple<Boolean, String, String>? = try {
        val o = JSONObject(body)
        if (!o.optBoolean("ok")) null else Triple(o.optBoolean("opened"), o.optString("first"), o.optString("country").take(2))
    } catch (e: Exception) { null }

    /**
     * Asks once a day whether the link was opened. Background thread only. The first time it was, the person is
     * alerted at once (even with Horus Guard off) and the event goes into the timeline; the next scan reports it.
     */
    fun check(ctx: Context, force: Boolean = false) {
        val token = Prefs.str("canaryToken") ?: return
        if (openedAt > 0) return
        if (!force && System.currentTimeMillis() - Prefs.long("canaryChecked") < 20 * 3600_000L) return
        var c: HttpURLConnection? = null
        try {
            c = URL("$BASE/api/canary/$token").openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000; c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "HorusShield/" + BuildConfig.VERSION_NAME)
            if (c.responseCode != 200) return
            val r = parse(c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(4096) }) ?: return
            Prefs.putLong("canaryChecked", System.currentTimeMillis())
            if (!r.first) return
            val at = try { java.time.Instant.parse(r.second).toEpochMilli() } catch (e: Exception) { System.currentTimeMillis() }
            Prefs.putLong("canaryOpened", at); Prefs.put("canaryCountry", r.third)
            val e = GuardRules.Event(GuardRules.Kind.BAIT, at, alert = true, detail = r.third)
            Guard.log(e); Guard.alert(ctx, e)
        } catch (e: Exception) { } finally { c?.disconnect() }
    }
}
