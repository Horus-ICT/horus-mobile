/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.time.LocalDate

data class Stalker(val name: String, val type: String, val packages: List<String>, val certs: List<String>)

/**
 * Bloom filter built by horus-intel (build_intel.py bloom()): SHA-256 of the item, h1 = bytes 0-7, h2 = bytes 8-15
 * (big-endian, unsigned), bit j = (h1 mod m + i * (h2 mod m)) mod m for i in 0 until k; byte j/8, mask 1 << (j % 8).
 * "false" is always right; "true" is wrong about 1 time in 10,000.
 */
class Bloom(val m: Long, val k: Int, private val bits: ByteArray) {
    fun has(item: String): Boolean {
        if (m <= 0 || bits.isEmpty()) return false
        val h = java.security.MessageDigest.getInstance("SHA-256").digest(item.toByteArray(Charsets.UTF_8))
        val bb = java.nio.ByteBuffer.wrap(h)
        val a = java.lang.Long.remainderUnsigned(bb.getLong(0), m)
        val b = java.lang.Long.remainderUnsigned(bb.getLong(8), m)
        for (i in 0 until k) {
            val j = (a + i * b) % m
            if ((bits[(j ushr 3).toInt()].toInt() and (1 shl (j and 7).toInt())) == 0) return false
        }
        return true
    }
    companion object {
        fun from(o: JSONObject?): Bloom? = try {
            if (o == null || !o.has("bits")) null
            else Bloom(o.getLong("m"), o.getInt("k"), android.util.Base64.decode(o.getString("bits"), android.util.Base64.DEFAULT))
        } catch (e: Exception) { null }
    }
}
/** [spl]: the security patch level that fixes it, from Google's bulletins (OSV); [splPixel]: only a Pixel bulletin did. */
data class Kev(val cve: String, val dateAdded: LocalDate?, val vendor: String, val product: String, val spl: LocalDate? = null, val splPixel: Boolean = false)

class IntelData(
    val generatedAt: String,
    val source: String,
    val stalkerware: List<Stalker>,
    val c2Domains: Map<String, String>,
    val c2Ips: Map<String, String>,
    val finance: List<Pair<String, Regex>>,
    val kev: List<Kev>,
    val malwareUrls: Set<String>,
    val malwareHashes: Set<String> = emptySet(),
    /** Active phishing domains (phishunt.io, kept 30 days; Phishing.Database while it was updated). */
    val phishing: Bloom? = null,
    /** The most visited domains (Chrome UX Report + Majestic, from popular.bin, else the pack's first 100,000).
     *  Only used to call a site "well known"; it never hides a warning. */
    val popular: Bloom? = null,
    /** Scam links and numbers reported by users and confirmed by the Horus team. */
    val communityDomains: Set<String> = emptySet(),
    val communityPhones: Set<String> = emptySet(),
    /** Fixes per security patch level in Android's bulletins (Pixel-only ones left out). */
    val splCounts: Map<LocalDate, Int> = emptyMap(),
    /** Serials of key-attestation certificates Google has revoked or suspended. */
    val attestRevoked: Set<String> = emptySet(),
    /** The oldest safe version of apps that open content from strangers (Doors.kt). */
    val appFloors: List<AppFloor> = Doors.BUILTIN,
    /** Keys known malware is signed with, by [SignerId]. */
    val badSigners: Map<String, BadSigner> = emptyMap(),
) {
    val byPackage: Map<String, Stalker> = buildMap { stalkerware.forEach { s -> s.packages.forEach { put(it, s) } } }
    val byCert: Map<String, Stalker> = buildMap { stalkerware.forEach { s -> s.certs.forEach { put(it.uppercase(), s) } } }
    val date: String get() = generatedAt.take(10)
}

/**
 * Threat intel. A snapshot ships inside the APK; newer packs are downloaded from
 * the Horus intel release and only accepted when the RSA-SHA256 signature matches
 * the Horus public key below (the same key the Windows program trusts).
 */
object Intel {
    /** Horus ICT's own address first; the old one still works through GitHub's redirect. The signature decides either way. */
    internal val BASES = listOf(
        "https://github.com/Horus-ICT/horus-intel/releases/download/intel/",
        "https://github.com/medhatsaif010/horus-intel/releases/download/intel/",
    )
    internal const val MODULUS = "m7EzVTWSees5FaYnwPvpC0eAz0Rebm/zrxKy1IEVxqgYkXE+CYn59P6Oa+cjvRuwVTIgpReazDskMU9eaHIwuhP1LcPVR74LRkMOMyF1zUWKVDaB6aY4vRFfem4cWxYABecMbx5ox6jO7W/wx25WRwArKJxNfrbUctf18DAwxCbJcHOpuhC6ytAv4cwzq4F7cobkaaLDEcxT2Ot9dkpa1FUSXv31KRO4IdPYTo/zG2J+cOGjaGOS+6EIOGnx4wYtLj8cznil90bqwsrN4bmIB1YhgapUC46JBH2dyw3fo8vH8yhXM3Xi/Lyyh0OzVf8YfjPS/0sBptuO6teUh42NG8iyakTxjs5uB2lontMi2jJy44rM3tq9bIXhPeGOC7TgcYMezPnnJUaRg7FofhgAov9/4BYwpVFBB1RcLz7IJSnKg/j8tP+VuBZaadLDNKfVl8u+4nVyDCxL49DVtEzGguPk7I8Lyo422isHx3aUnZOeHWlDv0/3STNtZT+wDh8f"
    internal const val EXPONENT = "AQAB"
    private const val CACHE = "intel-verified.json"
    private const val POPULAR = "popular.bin"

    @Volatile private var cached: IntelData? = null

    fun get(ctx: Context): IntelData {
        cached?.let { return it }
        val loaded = loadCache(ctx) ?: loadBundled(ctx)
        cached = loaded
        return loaded
    }

    private fun loadCache(ctx: Context): IntelData? = try {
        val f = File(ctx.filesDir, CACHE)
        if (f.exists()) JSONObject(f.readText()).let { parseSubset(it, "downloaded", popularFile(ctx, it)) } else null
    } catch (e: Exception) { null }

    /** popular.bin from disk, used only if it matches the SHA-256 and size that the signed pack gave for it. */
    private fun popularFile(ctx: Context, sub: JSONObject): Bloom? = try {
        val meta = sub.optJSONObject("popularFile")
        val f = File(ctx.filesDir, POPULAR)
        if (meta == null || !f.exists()) null
        else popularFrom(meta.optString("sha256"), meta.optLong("m"), meta.optInt("k"), f.readBytes())
    } catch (e: Exception) { null }

    /**
     * The monthly popular list as a Bloom filter, or null unless [bits] is exactly what the signed pack described:
     * same SHA-256 (64 hex characters), and m bits in m / 8 bytes with a sane k. No Android calls, so unit tests run it.
     */
    internal fun popularFrom(sha256: String, m: Long, k: Int, bits: ByteArray): Bloom? {
        if (!Regex("[0-9a-f]{64}").matches(sha256) || m <= 0 || m % 8 != 0L || k !in 1..32 || bits.size.toLong() != m / 8) return null
        val got = java.security.MessageDigest.getInstance("SHA-256").digest(bits).joinToString("") { "%02x".format(it) }
        return if (got == sha256) Bloom(m, k, bits) else null
    }

    private fun loadBundled(ctx: Context): IntelData = try {
        val s = ctx.assets.open("intel-snapshot.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        parseSubset(JSONObject(s), "bundled")
    } catch (e: Exception) {
        IntelData("", "none", emptyList(), emptyMap(), emptyMap(), emptyList(), emptyList(), emptySet())
    }

    fun ageDays(i: IntelData): Int? = try {
        val d = LocalDate.parse(i.generatedAt.take(10))
        java.time.temporal.ChronoUnit.DAYS.between(d, LocalDate.now()).toInt()
    } catch (e: Exception) { null }

    private fun strings(a: JSONArray?): List<String> {
        if (a == null) return emptyList()
        val out = ArrayList<String>(a.length())
        for (i in 0 until a.length()) { val v = a.optString(i, ""); if (v.isNotEmpty()) out.add(v) }
        return out
    }

    private fun parseSubset(o: JSONObject, source: String, popular: Bloom? = null): IntelData {
        val st = ArrayList<Stalker>()
        o.optJSONArray("stalkerware")?.let { a ->
            for (i in 0 until a.length()) {
                val x = a.optJSONObject(i) ?: continue
                st.add(Stalker(x.optString("name", "stalkerware"), x.optString("type", ""), strings(x.optJSONArray("packages")), strings(x.optJSONArray("certificates"))))
            }
        }
        val doms = HashMap<String, String>(); val ips = HashMap<String, String>()
        o.optJSONObject("c2")?.let { c ->
            c.optJSONArray("domains")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { doms[it.optString("d").lowercase()] = it.optString("tag", "malware") } }
            c.optJSONArray("ips")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { ips[it.optString("ip")] = it.optString("tag", "malware") } }
        }
        val fin = ArrayList<Pair<String, Regex>>()
        o.optJSONArray("finance_eg")?.let { a ->
            for (i in 0 until a.length()) {
                val x = a.optJSONObject(i) ?: continue
                try { fin.add(x.optString("brand") to Regex(x.optString("rx"), RegexOption.IGNORE_CASE)) } catch (e: Exception) { }
            }
        }
        val kev = ArrayList<Kev>()
        o.optJSONArray("android_kev")?.let { a ->
            for (i in 0 until a.length()) {
                val x = a.optJSONObject(i) ?: continue
                val d = try { LocalDate.parse(x.optString("dateAdded").take(10)) } catch (e: Exception) { null }
                val spl = try { LocalDate.parse(x.optString("spl").take(10)) } catch (e: Exception) { null }
                kev.add(Kev(x.optString("cve"), d, x.optString("vendor"), x.optString("product"), spl, x.optBoolean("splPixel", false)))
            }
        }
        val urls = HashSet<String>()
        o.optJSONArray("malware_urls")?.let { a -> for (i in 0 until a.length()) urls.add(a.optString(i).lowercase()) }
        val hashes = HashSet<String>()
        o.optJSONArray("malware_sha256")?.let { a -> for (i in 0 until a.length()) hashes.add(a.optString(i).lowercase()) }
        val cd = HashSet<String>(); val cp = HashSet<String>()
        o.optJSONObject("community")?.let { c ->
            c.optJSONArray("domains")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.optString("d")?.lowercase()?.takeIf { it.contains('.') }?.let { cd.add(it) } }
            c.optJSONArray("phones")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.optString("p")?.takeIf { it.isNotEmpty() }?.let { cp.add(it) } }
        }
        val splCounts = HashMap<LocalDate, Int>()
        o.optJSONObject("android_spl_counts")?.let { c -> c.keys().forEach { k -> try { splCounts[LocalDate.parse(k)] = c.optInt(k) } catch (e: Exception) { } } }
        val revoked = HashSet<String>()
        o.optJSONArray("attest_revoked")?.let { a -> for (i in 0 until a.length()) a.optString(i).lowercase().takeIf { it.isNotEmpty() }?.let { revoked.add(it) } }
        return IntelData(o.optString("generatedAt", ""), source, st, doms, ips, fin, kev, urls, hashes, Bloom.from(o.optJSONObject("phishing")), popular ?: Bloom.from(o.optJSONObject("popular")), cd, cp, splCounts, revoked, Doors.parse(o.optJSONArray("app_floors")) ?: Doors.BUILTIN, SignerId.parse(o.optJSONArray("malware_certs")))
    }

    /** Full signed pack -> the small subset the phone needs. */
    private fun toSubset(full: JSONObject): JSONObject {
        val o = JSONObject()
        o.put("generatedAt", full.optString("generatedAt"))
        val st = JSONArray()
        full.optJSONArray("stalkerware")?.let { a ->
            for (i in 0 until a.length()) {
                val x = a.optJSONObject(i) ?: continue
                st.put(JSONObject().put("name", x.optString("name")).put("type", x.optString("type"))
                    .put("packages", x.optJSONArray("packages") ?: JSONArray()).put("certificates", x.optJSONArray("certificates") ?: JSONArray()))
            }
        }
        o.put("stalkerware", st)
        o.put("c2", full.optJSONObject("c2") ?: JSONObject())
        o.put("finance_eg", full.optJSONArray("finance_eg") ?: JSONArray())
        o.put("android_kev", full.optJSONObject("kev")?.optJSONArray("android") ?: JSONArray())
        o.put("malware_urls", full.optJSONObject("malware")?.optJSONArray("urls") ?: JSONArray())
        o.put("malware_sha256", full.optJSONObject("malware")?.optJSONArray("sha256") ?: JSONArray())
        full.optJSONObject("malware")?.optJSONArray("certs")?.let { o.put("malware_certs", it) }
        full.optJSONObject("phishing")?.let { o.put("phishing", it) }
        full.optJSONObject("popular")?.let { o.put("popular", it) }
        full.optJSONObject("popularFile")?.let { o.put("popularFile", it) }
        full.optJSONObject("community")?.let { o.put("community", it) }
        full.optJSONObject("android_spl_counts")?.let { o.put("android_spl_counts", it) }
        full.optJSONArray("attest_revoked")?.let { o.put("attest_revoked", it) }
        full.optJSONArray("app_floors")?.let { o.put("app_floors", it) }
        return o
    }

    internal fun download(url: String, max: Int): ByteArray {
        var cur = URL(url)
        repeat(5) {
            val c = cur.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000; c.readTimeout = 60000
            c.setRequestProperty("User-Agent", "HorusShield")
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: throw Exception("redirect without location")
                c.disconnect(); cur = URL(cur, loc)
                if (cur.protocol != "https") throw Exception("insecure redirect")
                return@repeat
            }
            if (code != 200) { c.disconnect(); throw Exception("HTTP $code") }
            c.inputStream.use { ins ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16384)
                while (true) {
                    val n = ins.read(buf); if (n < 0) break
                    out.write(buf, 0, n); if (out.size() > max) throw Exception("too large")
                }
                return out.toByteArray()
            }
        }
        throw Exception("too many redirects")
    }

    private fun verify(data: ByteArray, sigB64: String): Boolean = try {
        verifyWith(BigInteger(1, Base64.decode(MODULUS, Base64.DEFAULT)), BigInteger(1, Base64.decode(EXPONENT, Base64.DEFAULT)), data, Base64.decode(sigB64.trim(), Base64.DEFAULT))
    } catch (e: Exception) { false }

    /** RSA with SHA-256 against one public key; false on any error. No Android calls, so unit tests run it with their own keys. */
    internal fun verifyWith(modulus: BigInteger, exponent: BigInteger, data: ByteArray, sig: ByteArray): Boolean = try {
        val key = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(modulus, exponent))
        val s = Signature.getInstance("SHA256withRSA")
        s.initVerify(key); s.update(data)
        s.verify(sig)
    } catch (e: Exception) { false }

    /**
     * Downloads popular.bin when the signed pack names a different one than the phone has (about once a month).
     * It is kept only if it matches the pack's SHA-256 and size; on any failure the pack's smaller inline list is used.
     */
    private fun refreshPopular(ctx: Context, sub: JSONObject) {
        val meta = sub.optJSONObject("popularFile") ?: return
        if (popularFile(ctx, sub) != null) return
        for (base in BASES) {
            try {
                val bits = download(base + POPULAR, 16_000_000)
                if (popularFrom(meta.optString("sha256"), meta.optLong("m"), meta.optInt("k"), bits) == null) continue
                val tmp = File(ctx.filesDir, "$POPULAR.part")
                tmp.writeBytes(bits)
                tmp.renameTo(File(ctx.filesDir, POPULAR))
                return
            } catch (e: Exception) { }
        }
    }

    /**
     * Unzips a phone pack whose signature was already checked, refusing to grow past [max] bytes.
     * No Android calls, so unit tests run it.
     */
    internal fun gunzip(gz: ByteArray, max: Int): ByteArray {
        java.util.zip.GZIPInputStream(gz.inputStream()).use { ins ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16384)
            while (true) {
                val n = ins.read(buf); if (n < 0) break
                out.write(buf, 0, n); if (out.size() > max) throw Exception("too large")
            }
            return out.toByteArray()
        }
    }

    /**
     * The phone's part of the pack (about a third of the full one), signed over the gzipped bytes and checked before
     * anything is unzipped. Null when it is not published (older intel releases); a bad signature throws.
     */
    private fun phonePack(): JSONObject? {
        for (base in BASES) {
            val gz = try { download(base + "horus-intel-phone.json.gz", 15_000_000) } catch (e: Exception) { continue }
            val sig = try { String(download(base + "horus-intel-phone.sig", 10_000), Charsets.UTF_8) } catch (e: Exception) { continue }
            if (!verify(gz, sig)) throw SecurityException("badsig")
            return JSONObject(String(gunzip(gz, 40_000_000), Charsets.UTF_8))
        }
        return null
    }

    /** The full signed pack cut down to the phone's part; null if its signature fails. */
    private fun fullPack(): JSONObject? {
        var got: Pair<ByteArray, String>? = null
        var last: Exception? = null
        for (base in BASES) {
            try { got = download(base + "horus-intel.json", 40_000_000) to String(download(base + "horus-intel.sig", 10_000), Charsets.UTF_8); break }
            catch (e: Exception) { last = e }
        }
        val (data, sig) = got ?: throw (last ?: Exception("net"))
        if (!verify(data, sig)) return null
        var text = String(data, Charsets.UTF_8)
        if (text.startsWith("﻿")) text = text.substring(1)
        return toSubset(JSONObject(text))
    }

    /** Background updates on mobile data wait until the pack is this many days old; on Wi-Fi they run daily. */
    private const val METERED_DAYS = 3

    /** Whether an automatic update should download now. A user tapping Update always downloads. No Android calls. */
    internal fun dueForUpdate(ageDays: Int, metered: Boolean): Boolean = ageDays >= (if (metered) METERED_DAYS else 1)

    /** The phone has a network that says it reaches the internet. Unknown counts as yes, so a site is never excused by mistake. */
    fun connected(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (e: Exception) { true }

    /** True on mobile data, a hotspot or any network the user may pay for by the byte; true when unknown, to be careful. */
    fun metered(ctx: Context): Boolean = try {
        (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered
    } catch (e: Exception) { true }

    /**
     * Blocking: call from a background thread. Returns an error kind or null on success.
     * On a [metered] network the monthly popular.bin (about 4 MB) waits for Wi-Fi; the pack's inline list is used meanwhile.
     */
    fun update(ctx: Context, metered: Boolean = false): String? {
        return try {
            val sub = try { phonePack() } catch (e: SecurityException) { return "badsig" } ?: fullPack() ?: return "badsig"
            val current = get(ctx)
            if (sub.optString("generatedAt") < current.generatedAt) return null
            File(ctx.filesDir, CACHE).writeText(sub.toString())
            if (!metered) refreshPopular(ctx, sub)
            cached = parseSubset(sub, "downloaded", popularFile(ctx, sub))
            Prefs.putLong("intelChecked", System.currentTimeMillis())
            null
        } catch (e: Exception) { "net" }
    }
}
