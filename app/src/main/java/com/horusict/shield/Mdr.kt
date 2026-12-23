/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Horus review (managed monitoring for individuals): optional, free, and off until the person turns it on.
 *
 * Joining also sends, once, a certificate from the phone's security chip (key attestation, decision 0002), so Horus
 * can tell a real phone with this app from a script. It says the chip made a key for this app, and the chip's boot
 * state and patch level; it holds no phone number, IMEI or serial. The consent screen says so (text v2).
 *
 * The person chooses on the consent screen which of three things may be sent to Horus ICT, each with its own switch,
 * all off at first: the scan summary, Horus Guard alerts, network watch alerts. Only those are ever sent, and the
 * server refuses any type the person left off. What is in a summary: the verdict, score, security patch date, Android
 * version, phone model, app version, the security chip's state, and each finding's id, level and title, with the
 * package name only of an app that was flagged. Never: messages, photos, files, contacts, calls, location, the links
 * checked, or the list of installed apps.
 * Every send is kept on the phone ("What was sent to Horus", last 50) exactly as sent. The person can switch any type
 * off, or delete everything on Horus's side at once. Horus can only reply with advice; nothing here lets anyone
 * control the phone.
 */
object Mdr {
    internal const val BASE = "https://horusict.com/api/mdr/"
    /** The consent screen's text version the server accepts (functions/api/mdr CONSENT_TEXTS). v2 adds the chip's certificate. */
    const val TEXT = "v2"
    enum class Kind(val wire: String) { SUMMARY("summary"), GUARD("guard"), NETWORK("network") }
    data class Consent(val summary: Boolean, val guard: Boolean, val network: Boolean) {
        fun allows(k: Kind) = when (k) { Kind.SUMMARY -> summary; Kind.GUARD -> guard; Kind.NETWORK -> network }
        val any: Boolean get() = summary || guard || network
        fun json(): JSONObject = JSONObject().put("summary", summary).put("guard", guard).put("network", network)
    }
    /** How the consent screen opens: everything off. The person turns each one on; a switch already on is not a choice. */
    val START = Consent(summary = false, guard = false, network = false)
    data class Sent(val at: Long, val kind: String, val body: String, val ok: Boolean)
    data class Message(val at: String, val text: String)
    data class Opened(val at: String, val by: String, val what: String)

    /**
     * Shown unless features.json or the signed control file says "review": false (the shipped file says so for now), and
     * always on a phone that has joined (so it can always stop and delete) or on a tester's phone. Being shown sends nothing.
     */
    val offered: Boolean get() = Studio.on("review") || joined || tester
    var tester: Boolean
        get() = Prefs.str("mdrTester") == "1"
        set(v) { Prefs.put("mdrTester", if (v) "1" else null) }
    val joined: Boolean get() = !Prefs.str("mdrId").isNullOrEmpty() && !Prefs.str("mdrToken").isNullOrEmpty()
    val id: String get() = Prefs.str("mdrId") ?: ""
    val consent: Consent get() = parseConsent(Prefs.str("mdrConsent"))

    internal fun parseConsent(s: String?): Consent = try {
        val o = JSONObject(s ?: "{}"); Consent(o.optBoolean("summary"), o.optBoolean("guard"), o.optBoolean("network"))
    } catch (e: Exception) { Consent(false, false, false) }

    // ---------------------------------------------------------------- what is sent (pure: tests check these)
    private val PKG = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val HOST = Regex("^(?=.{3,253}$)([a-z0-9-]{1,63}\\.)+[a-z]{2,63}$")
    internal fun pkgOrNull(p: String?): String? = p?.takeIf { it.length <= 150 && PKG.matches(it) }
    internal fun wireVerdict(v: String): String = when (v) { "compromised", "suspicious", "exposed" -> v; else -> "clear" }
    internal fun androidMajor(release: String, sdk: Int): Int =
        release.substringBefore('.').toIntOrNull()?.takeIf { it in 8..40 } ?: when { sdk >= 29 -> sdk - 19; sdk == 28 -> 9; else -> 8 }.coerceIn(8, 40)
    internal fun integrityOf(a: Attest.Result?): String = when {
        a == null -> "unknown"
        a.status == Attest.Status.UNTRUSTED || a.status == Attest.Status.REVOKED || a.boot == Attest.Boot.FAILED -> "untrusted"
        a.locked == false -> "unlocked"
        a.status == Attest.Status.HARDWARE && a.boot == Attest.Boot.VERIFIED && a.locked == true -> "ok"
        else -> "unknown"
    }
    internal fun findingId(key: String): String = key.lowercase().replace(Regex("[^a-z0-9_.-]"), "-").take(40).ifEmpty { "finding" }
    internal fun sevOf(s: Sev): String = when (s) { Sev.CRIT, Sev.HIGH -> "high"; Sev.MED -> "medium"; Sev.LOW -> "low" }

    /** The scan summary, exactly the fields the consent screen names. Clean apps are never listed. */
    fun summary(r: ScanResult, patch: String, release: String, sdk: Int, model: String, attest: Attest.Result?): JSONObject {
        val f = JSONArray()
        r.findings.sortedBy { it.sev.rank }.take(30).forEach { x ->
            val o = JSONObject().put("id", findingId(x.key)).put("sev", sevOf(x.sev)).put("title", x.title.take(160))
            pkgOrNull(x.pkg)?.let { o.put("pkg", it) }
            f.put(o)
        }
        return JSONObject().put("kind", Kind.SUMMARY.wire).put("verdict", wireVerdict(r.verdict)).put("score", r.score.coerceIn(0, 100))
            .put("patch", patch.takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) } ?: "")
            .put("android", androidMajor(release, sdk)).put("model", model.take(60)).put("app", BuildConfig.VERSION_NAME.take(20))
            .put("integrity", integrityOf(attest)).put("findings", f)
    }

    /** A Guard alert (or a network watch match) as sent; null for events that are only written down, not alerts. */
    fun event(e: GuardRules.Event): Pair<Kind, JSONObject>? {
        if (!e.alert) return null
        val pkg = e.pkgs.firstNotNullOfOrNull { pkgOrNull(it) } ?: ""
        if (e.kind == GuardRules.Kind.NET) {
            val host = e.detail.substringBefore(' ').lowercase()
            if (!HOST.matches(host)) return null
            return Kind.NETWORK to JSONObject().put("kind", Kind.NETWORK.wire).put("host", host).put("pkg", pkg)
                .put("list", e.detail.substringAfter('(', "").substringBefore(')').take(40))
        }
        val what = when (e.kind) {
            GuardRules.Kind.CAMERA -> "camera"; GuardRules.Kind.MIC -> "mic"; GuardRules.Kind.ACCESSIBILITY -> "accessibility"
            GuardRules.Kind.ADMIN -> "admin"; GuardRules.Kind.NOTIF_ACCESS -> "notifications"; GuardRules.Kind.SIDELOAD -> "install"
            GuardRules.Kind.BAIT -> "bait"; else -> return null
        }
        // camera and microphone alerts happen only while nobody was using the phone (GuardRules)
        val screenOff = e.kind == GuardRules.Kind.CAMERA || e.kind == GuardRules.Kind.MIC
        return Kind.GUARD to JSONObject().put("kind", Kind.GUARD.wire).put("what", what).put("pkg", pkg).put("screenOff", screenOff)
    }

    /** The one gate every send passes: joined, and this type switched on by the person. */
    fun maysend(k: Kind, joined: Boolean = this.joined, c: Consent = consent): Boolean = joined && c.allows(k)

    // ---------------------------------------------------------------- network (background threads only)
    private class Reply(val code: Int, val json: JSONObject?)

    private fun call(path: String, body: JSONObject?, auth: Boolean = true): Reply {
        var c: HttpURLConnection? = null
        return try {
            val url = URL(BASE + path)
            // only ever horusict.com over HTTPS
            if (url.protocol != "https" || url.host != "horusict.com") return Reply(-1, null)
            c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 10_000; c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "HorusShield/" + BuildConfig.VERSION_NAME)
            if (auth) c.setRequestProperty("Authorization", "Bearer " + id + "." + (Prefs.str("mdrToken") ?: ""))
            if (body != null) {
                c.requestMethod = "POST"; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText().take(65536) }
            Reply(code, try { JSONObject(text ?: "") } catch (e: Exception) { null })
        } catch (e: Exception) { Reply(-1, null) } finally { c?.disconnect() }
    }

    /**
     * What joining sends: the choices, the consent text's version, app version and language, an invite code if typed,
     * and the chip's certificate chain for the server's challenge when the phone can make one.
     */
    internal fun joinBody(c: Consent, invite: String?, lang: String, challenge: String? = null, chain: List<String>? = null): JSONObject {
        val o = JSONObject().put("consent", c.json()).put("text", TEXT).put("app", BuildConfig.VERSION_NAME).put("lang", lang)
        invite?.trim()?.uppercase()?.takeIf { Regex("^[A-HJ-NP-Z2-9]{8}$").matches(it) }?.let { o.put("invite", it) }
        if (challenge != null && CHALLENGE.matches(challenge) && chain != null && chain.size in 2..8)
            o.put("attest", JSONObject().put("challenge", challenge).put("chain", JSONArray(chain)))
        return o
    }
    private val CHALLENGE = Regex("^[0-9a-f]{64}$")
    internal fun hexBytes(h: String): ByteArray = ByteArray(h.length / 2) { i -> h.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

    /** Joins with the person's choices. Returns null on success, else the reason: closed, bad-invite, full, slow-down, offline. */
    fun join(c: Consent, invite: String? = null): String? {
        if (!c.any) return "nothing-chosen"
        // the chip's certificate for a fresh challenge from Horus; without one (no chip, old phone) the phone still joins
        val ch = call("challenge", JSONObject(), auth = false).json?.optString("challenge")?.takeIf { CHALLENGE.matches(it) }
        val chain = ch?.let { Attest.chainFor(hexBytes(it)) }
        val body = joinBody(c, invite, L.lang, ch, chain)
        val r = call("enroll", body, auth = false)
        log(Sent(System.currentTimeMillis(), "join", body.toString(), r.code == 200))
        val id = r.json?.optString("id").orEmpty(); val token = r.json?.optString("token").orEmpty()
        if (r.code != 200 || id.isEmpty() || token.isEmpty()) return r.json?.optString("error")?.ifEmpty { null } ?: "offline"
        Prefs.put("mdrId", id); Prefs.put("mdrToken", token); Prefs.put("mdrConsent", c.json().toString())
        return null
    }

    /** Changes the switches on Horus's side first, then here. */
    fun change(c: Consent): Boolean {
        val r = call("consent", JSONObject().put("consent", c.json()).put("text", TEXT))
        if (r.code == 401) { leaveLocally(); return false }
        if (r.code != 200) return false
        Prefs.put("mdrConsent", c.json().toString())
        return true
    }

    /** Deletes everything about this phone on Horus's side, then here. */
    fun forget(): Boolean {
        val r = call("forget", JSONObject())
        if (r.code != 200 && r.code != 401) return false
        leaveLocally(); return true
    }

    private fun leaveLocally() { listOf("mdrId", "mdrToken", "mdrConsent", "mdrQueue", "mdrInbox", "mdrAudit", "mdrSeenMsg").forEach { Prefs.put(it, null) } }

    private fun send(k: Kind, body: JSONObject): Boolean {
        if (!maysend(k)) return false
        val r = call("report", body)
        log(Sent(System.currentTimeMillis(), k.wire, body.toString(), r.code == 200))
        if (r.code == 401) leaveLocally()
        return r.code == 200
    }

    /** After every scan (by hand or automatic). Sends the summary only if the person allowed it. Background thread. */
    fun afterScan(d: DeviceData, r: ScanResult) {
        if (!maysend(Kind.SUMMARY)) return
        send(Kind.SUMMARY, summary(r, d.patch, d.release, d.sdk, listOf(d.maker, d.model).filter { it.isNotBlank() }.joinToString(" "), d.attest))
    }

    /** Called for every Guard event; queues alerts of an allowed type and sends them off the caller's thread. */
    fun onGuardEvent(e: GuardRules.Event) {
        val (k, body) = event(e) ?: return
        if (!maysend(k)) return
        Thread { if (!send(k, body)) queue(k, body) }.start()
    }

    @Synchronized private fun queue(k: Kind, body: JSONObject) {
        val a = try { JSONArray(Prefs.str("mdrQueue") ?: "[]") } catch (e: Exception) { JSONArray() }
        a.put(JSONObject().put("k", k.name).put("b", body))
        val keep = JSONArray(); for (i in maxOf(0, a.length() - 20) until a.length()) keep.put(a.get(i))
        Prefs.put("mdrQueue", keep.toString())
    }

    /**
     * Alerts that could not be sent, then advice from Horus and who opened the data. From the background worker
     * (notify = true), and when the person opens Horus review (notify = false: they are already reading it).
     */
    fun sync(ctx: Context, notify: Boolean = true) {
        if (!joined) return
        val q = try { JSONArray(Prefs.str("mdrQueue") ?: "[]") } catch (e: Exception) { JSONArray() }
        Prefs.put("mdrQueue", null)
        for (i in 0 until q.length()) {
            val o = q.optJSONObject(i) ?: continue
            val k = try { Kind.valueOf(o.optString("k")) } catch (e: Exception) { continue }
            val b = o.optJSONObject("b") ?: continue
            if (!send(k, b)) queue(k, b)
        }
        val r = call("inbox", null)
        if (r.code == 401) { leaveLocally(); return }
        val j = r.json ?: return
        if (r.code != 200) return
        Prefs.put("mdrInbox", (j.optJSONArray("messages") ?: JSONArray()).toString())
        Prefs.put("mdrAudit", (j.optJSONArray("audit") ?: JSONArray()).toString())
        val newest = messages().firstOrNull()?.at.orEmpty()
        if (newest.isNotEmpty() && newest != Prefs.str("mdrSeenMsg")) { Prefs.put("mdrSeenMsg", newest); if (notify) notifyMessage(ctx) }
    }

    // ---------------------------------------------------------------- what the person sees
    @Synchronized private fun log(s: Sent) {
        val a = try { JSONArray(Prefs.str("mdrLog") ?: "[]") } catch (e: Exception) { JSONArray() }
        a.put(JSONObject().put("at", s.at).put("kind", s.kind).put("body", s.body).put("ok", s.ok))
        val keep = JSONArray(); for (i in maxOf(0, a.length() - 50) until a.length()) keep.put(a.get(i))
        Prefs.put("mdrLog", keep.toString())
    }

    fun sent(): List<Sent> = try {
        val a = JSONArray(Prefs.str("mdrLog") ?: "[]")
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { Sent(it.optLong("at"), it.optString("kind"), it.optString("body"), it.optBoolean("ok")) } }.reversed()
    } catch (e: Exception) { emptyList() }

    fun messages(): List<Message> = try {
        val a = JSONArray(Prefs.str("mdrInbox") ?: "[]")
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { Message(it.optString("at"), it.optString("text")) } }
    } catch (e: Exception) { emptyList() }

    fun opened(): List<Opened> = try {
        val a = JSONArray(Prefs.str("mdrAudit") ?: "[]")
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { Opened(it.optString("at"), it.optString("by"), it.optString("what")) } }
    } catch (e: Exception) { emptyList() }

    fun clearSentLog() = Prefs.put("mdrLog", null)

    private fun notifyMessage(ctx: Context) {
        try {
            val ch = "horus_review"
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(ch) == null) nm.createNotificationChannel(NotificationChannel(ch, L.t("رسائل فريق حورس", "رسايل فريق حورس", "Messages from the Horus team"), NotificationManager.IMPORTANCE_DEFAULT))
            val open = Intent(ctx, MainActivity::class.java).putExtra("horus_open_review", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pi = PendingIntent.getActivity(ctx, 5, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, ch).setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(L.t("رسالة من فريق حورس", "رسالة من فريق حورس", "A message from the Horus team"))
                .setContentText(L.t("افتح Horus Shield لقراءة الخطوات.", "افتح Horus Shield علشان تقرا الخطوات.", "Open Horus Shield to read the steps."))
                .setAutoCancel(true).setContentIntent(pi).setColor(0xFFD4AF37.toInt())
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
            if (Build.VERSION.SDK_INT < 33 || NotificationManagerCompat.from(ctx).areNotificationsEnabled()) NotificationManagerCompat.from(ctx).notify(45, n)
        } catch (e: SecurityException) { } catch (e: Exception) { }
    }
}
