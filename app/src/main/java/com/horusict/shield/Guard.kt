/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.admin.DevicePolicyManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.net.ConnectivityManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Horus Guard: optional, switched on by the person in Settings. A foreground service (with its own quiet notification)
 * that listens to what Android itself announces and alerts at the moment something matters (GuardRules.kt):
 *  - the camera or microphone turned on while the phone is off or locked, outside a call
 *  - Accessibility, notification access or device admin given to a non-system app
 *  - an app installed from outside a store
 *  - a hidden or outside-store app sending a lot of data while the screen stayed off (needs Usage access)
 * It only listens: it never blocks, changes or removes anything. Events are kept on the phone (last 300) for the
 * report's timeline. Nothing is sent anywhere, unless the person joined Horus review and switched Guard alerts on (Mdr.kt).
 */
object Guard {
    private const val STATUS_CHANNEL = "guard_status"
    private const val ALERT_CHANNEL = "guard_alerts"
    const val STATUS_ID = 77
    /** "I know the caller" on a call warning: quiet until this call ends. */
    const val TRUST_CALL = "horus.guard.TRUST_CALL"

    val on: Boolean get() = Prefs.str("guardOn") == "1"
    /** Every alert (Guard, network, bait, automatic scan) says what happened (default). Off: a neutral "open the app" text, for someone who fears a person reads their notifications. */
    var detailed: Boolean
        get() = Prefs.str("guardDetail") != "0"
        set(v) { Prefs.put("guardDetail", if (v) "1" else "0") }

    /** Horus Pause: warn when a bank app is opened during a call or right after a risky app got access. On with Guard. */
    var pause: Boolean
        get() = Prefs.str("guardPause") != "0"
        set(v) { Prefs.put("guardPause", if (v) "1" else "0") }

    fun start(ctx: Context) {
        Prefs.put("guardOn", "1")
        try { ContextCompat.startForegroundService(ctx, Intent(ctx, GuardService::class.java)) } catch (e: Exception) { }
    }

    fun stop(ctx: Context) {
        Prefs.put("guardOn", null)
        try { ctx.stopService(Intent(ctx, GuardService::class.java)) } catch (e: Exception) { }
    }

    // ---------------------------------------------------------------- event log (on the phone only)
    @Synchronized fun log(e: GuardRules.Event) {
        val a = try { JSONArray(Prefs.str("guardLog") ?: "[]") } catch (x: Exception) { JSONArray() }
        a.put(JSONObject().put("k", e.kind.name).put("at", e.at).put("alert", e.alert).put("pkgs", JSONArray(e.pkgs)).put("d", e.detail))
        val keep = JSONArray(); val from = maxOf(0, a.length() - 300)
        for (i in from until a.length()) keep.put(a.get(i))
        Prefs.put("guardLog", keep.toString())
        if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "guard-event ${e.kind} alert=${e.alert} ${e.pkgs.joinToString(",")}")
        // Horus review: sent only if the person joined and switched Guard or network alerts on (Mdr.kt)
        Mdr.onGuardEvent(e)
    }

    fun events(): List<GuardRules.Event> = try {
        val a = JSONArray(Prefs.str("guardLog") ?: "[]")
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val k = try { GuardRules.Kind.valueOf(o.optString("k")) } catch (x: Exception) { return@mapNotNull null }
            val p = o.optJSONArray("pkgs")
            GuardRules.Event(k, o.optLong("at"), o.optBoolean("alert"), if (p == null) emptyList() else (0 until p.length()).map { p.optString(it) }, o.optString("d"))
        }.reversed()
    } catch (x: Exception) { emptyList() }

    fun clear() = Prefs.put("guardLog", null)

    // ---------------------------------------------------------------- words
    fun title(e: GuardRules.Event): String = GuardRules.words(e.kind, e.alert)

    fun body(ctx: Context, e: GuardRules.Event): String {
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(e.at))
        val names = e.pkgs.take(3).joinToString("، ") { labelOf(ctx, it) }
        return when (e.kind) {
            GuardRules.Kind.CAMERA, GuardRules.Kind.MIC ->
                L.t("الساعة $time، دون مكالمة. ", "الساعة $time، ومفيش مكالمة. ", "At $time, outside a call. ") +
                    (if (names.isNotEmpty()) L.t("بدأ في اللحظة نفسها: $names. ", "اشتغل في نفس اللحظة: $names. ", "Started at that moment: $names. ") else "") +
                    L.t("إن لم تكن أنت، فافتح Horus Shield وأجرِ فحصًا عميقًا.", "لو مش إنت، افتح Horus Shield واعمل فحص عميق.", "If it was not you, open Horus Shield and run a deep scan.")
            GuardRules.Kind.NET -> L.t("${names.ifEmpty { "تطبيق" }} سأل عن ${e.detail}، وهو في قائمة خوادم التجسس والبرامج الضارة في قاعدة التهديدات. افتح Horus Shield وأجرِ فحصًا عميقًا.",
                "${names.ifEmpty { "تطبيق" }} سأل عن ${e.detail}، وده في قايمة سيرفرات التجسس والبرامج الضارة في قاعدة التهديدات. افتح Horus Shield واعمل فحص عميق.",
                "${names.ifEmpty { "An app" }} looked up ${e.detail}, which is on the threat pack's list of spyware and malware servers. Open Horus Shield and run a deep scan.")
            GuardRules.Kind.BAIT -> L.t("فتح أحدهم الرابط الموجود في ملف الطُعم${if (e.detail.isNotEmpty()) " (من ${e.detail})" else ""}. لا أحد يعرف هذا الرابط إلا من أخذ الملف من هاتفك. إن لم تفتحه أنت، فافتح Horus Shield وأجرِ فحصًا عميقًا.",
                "حد فتح اللينك اللي في ملف الطُعم${if (e.detail.isNotEmpty()) " (من ${e.detail})" else ""}. محدش يعرف اللينك ده غير اللي خد الملف من موبايلك. لو مش إنت اللي فتحته، افتح Horus Shield واعمل فحص عميق.",
                "Someone opened the link in the bait file${if (e.detail.isNotEmpty()) " (from ${e.detail})" else ""}. Only whoever took the file from your phone knows that link. If you did not open it, open Horus Shield and run a deep scan.")
            GuardRules.Kind.CALL_BANK -> L.t("البنك لا يطلب منك تحويل المال أو قراءة كود في مكالمة. إن قال المتصل إنه من البنك أو إنستاباي، فأغلق واتصل أنت بالرقم المكتوب على ظهر بطاقتك.",
                "البنك عمره ما يطلب منك تحوّل فلوس أو تقرا كود في مكالمة. لو اللي بيكلمك قال إنه من البنك أو إنستاباي، اقفل واتصل إنت بالرقم اللي على ضهر الكارت.",
                "A bank never asks you to move money or read out a code on a call. If the caller says they are from the bank or InstaPay, hang up and call the number on the back of your card yourself.")
            GuardRules.Kind.REMOTE -> { val app = e.pkgs.firstOrNull()?.let { labelOf(ctx, it) } ?: ""
                L.t("$app يتيح لغيرك رؤية شاشتك والتحكم في هاتفك. لا يطلبه موظف بنك أبدًا. إن طلبه المتصل، فأغلق المكالمة وأغلق البرنامج ولا تفتح تطبيق البنك.",
                    "$app بيخلي غيرك يشوف شاشتك ويتحكم في موبايلك. مفيش موظف بنك بيطلبه. لو اللي بيكلمك طلبه، اقفل المكالمة واقفل البرنامج ومتفتحش تطبيق البنك.",
                    "$app lets someone else see your screen and control your phone. Bank staff never ask for it. If the caller asked for it, hang up, close it and do not open your bank app.") }
            GuardRules.Kind.CHAIN -> { val app = e.pkgs.firstOrNull()?.let { labelOf(ctx, it) } ?: ""
                L.t("$app جاء من خارج المتجر وحصل منذ قليل على صلاحية تتيح له قراءة شاشتك أو رسائلك، وقد فتحت الآن تطبيق البنك. هذا ترتيب سرقة الحسابات. أغلق تطبيق البنك واحذف $app أولًا.",
                    "$app جه من برّه المتجر وخد من شوية صلاحية تخليه يقرا شاشتك أو رسايلك، وإنت فتحت تطبيق البنك دلوقتي. ده ترتيب سرقة الحسابات. اقفل تطبيق البنك وامسح $app الأول.",
                    "$app came from outside a store and was just given access that lets it read your screen or messages, and you have now opened your bank app. That is how accounts are stolen. Close the bank app and remove $app first.") }
            GuardRules.Kind.UPLOAD -> L.t("$names أرسل ${e.detail} والشاشة مطفأة. إن لم تعرف التطبيق، فافتح Horus Shield.", "$names بعت ${e.detail} والشاشة مطفية. لو مش عارف التطبيق، افتح Horus Shield.", "$names sent ${e.detail} while the screen was off. If you do not know the app, open Horus Shield.")
            else -> L.t("$names، الساعة $time. إن لم تفعل ذلك أنت الآن، فقد يكون أحد يمسك هاتفك أو تطبيق يخدعك: افتح Horus Shield.",
                "$names، الساعة $time. لو مش إنت اللي عملت كده دلوقتي، ممكن حد ماسك موبايلك أو تطبيق بيضحك عليك: افتح Horus Shield.",
                "$names, at $time. If you did not just do this, someone may be holding your phone or an app is tricking you: open Horus Shield.")
        }
    }

    fun labelOf(ctx: Context, pkg: String): String = try { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }

    // ---------------------------------------------------------------- notifications
    private fun channels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(STATUS_CHANNEL) == null) nm.createNotificationChannel(NotificationChannel(STATUS_CHANNEL, L.t("حارس حورس يعمل", "حارس حورس شغال", "Horus Guard is on"), NotificationManager.IMPORTANCE_MIN))
        if (nm.getNotificationChannel(ALERT_CHANNEL) == null) nm.createNotificationChannel(NotificationChannel(ALERT_CHANNEL, L.t("تنبيهات حارس حورس", "تنبيهات حارس حورس", "Horus Guard alerts"), NotificationManager.IMPORTANCE_HIGH))
    }

    private fun openApp(ctx: Context): PendingIntent =
        PendingIntent.getActivity(ctx, 3, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun statusNotification(ctx: Context) = run {
        channels(ctx)
        NotificationCompat.Builder(ctx, STATUS_CHANNEL).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(L.t("حارس حورس يعمل", "حارس حورس شغال", "Horus Guard is on"))
            .setContentText(L.t("ينبهك إن اشتغلت الكاميرا أو الميكروفون أو تغيّرت صلاحية خطيرة", "بينبهك لو الكاميرا أو المايك اشتغلوا أو صلاحية خطيرة اتغيّرت", "Alerts you if the camera or microphone turns on or a risky permission changes"))
            .setOngoing(true).setPriority(NotificationCompat.PRIORITY_MIN).setContentIntent(openApp(ctx)).build()
    }

    /** A tap opens the event itself in "What happened on your phone". */
    private fun openEvent(ctx: Context, e: GuardRules.Event): PendingIntent =
        PendingIntent.getActivity(ctx, AlertRules.id(e), Intent(ctx, MainActivity::class.java).putExtra("horus_open_alert", e.at).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    @SuppressLint("MissingPermission")
    fun alert(ctx: Context, e: GuardRules.Event) {
        try {
            channels(ctx)
            // a warning about a scam happening now must be readable; watched-device alerts (C2/bait) stay neutral on purpose
            val watched = e.kind == GuardRules.Kind.NET || e.kind == GuardRules.Kind.BAIT
            val say = (detailed && !watched) || ChainRules.live(e.kind)
            val title = if (say) title(e) else "Horus Shield"
            val text = if (say) body(ctx, e) else L.t("حدث شيء يحتاج إلى انتباهك. افتح التطبيق.", "فيه حاجة محتاجة انتباهك. افتح البرنامج.", "Something needs your attention. Open the app.")
            val n = NotificationCompat.Builder(ctx, ALERT_CHANNEL).setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(openEvent(ctx, e)).setColor(0xFFD4AF37.toInt())
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(NotificationCompat.Builder(ctx, ALERT_CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle("Horus Shield").build())
            if (e.kind == GuardRules.Kind.CALL_BANK || e.kind == GuardRules.Kind.REMOTE) {
                val id = AlertRules.id(e)
                val know = Intent(ctx, GuardService::class.java).setAction(TRUST_CALL).putExtra("id", id)
                n.addAction(0, L.t("أعرف المتصل", "ده حد أعرفه", "I know the caller"), PendingIntent.getService(ctx, id, know, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            NotificationManagerCompat.from(ctx).notify(AlertRules.id(e), n.build())
        } catch (x: Exception) { }
    }
}

class GuardService : Service() {
    private val h = Handler(Looper.getMainLooper())
    private var cams: CameraManager? = null
    private var audio: AudioManager? = null
    private val busyCams = HashSet<String>()
    private var lastCam = 0L
    private var lastMic = 0L
    private var micSince = 0L
    private var micMoment: GuardRules.Moment? = null
    private var acc = emptySet<String>()
    private var nls = emptySet<String>()
    private var admins = emptySet<String>()
    private var screenOffSince = 0L
    private var lastUploadCheck = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this); L.load()
        try {
            ServiceCompat.startForeground(this, Guard.STATUS_ID, Guard.statusNotification(this),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (e: Exception) { stopSelf(); return }
        acc = accessibility(); nls = listeners(); admins = adminSet()
        if (!(getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive) screenOffSince = System.currentTimeMillis()
        lastUploadCheck = System.currentTimeMillis()
        listenCamera(); listenMic(); listenSettings(); listenBroadcasts()
        h.postDelayed(hourly, 3600_000L)
        lastGrant = Guard.events().firstOrNull { it.kind == GuardRules.Kind.ACCESSIBILITY || it.kind == GuardRules.Kind.NOTIF_ACCESS }?.at ?: 0L
        if (screenOffSince == 0L) h.post(appWatch)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Guard.TRUST_CALL) {
            trusted = inCall()
            try { NotificationManagerCompat.from(this).cancel(intent.getIntExtra("id", 0)) } catch (e: Exception) { }
        }
        return stay()
    }

    private fun stay(): Int = if (Guard.on) START_STICKY else { stopSelf(); START_NOT_STICKY }

    override fun onDestroy() {
        try { cams?.unregisterAvailabilityCallback(camCb) } catch (e: Exception) { }
        try { audio?.unregisterAudioRecordingCallback(micCb) } catch (e: Exception) { }
        try { contentResolver.unregisterContentObserver(settingsObs) } catch (e: Exception) { }
        try { unregisterReceiver(rx) } catch (e: Exception) { }
        h.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /** A normal call, or an internet call (WhatsApp, Messenger...). Only the state: never who is calling. */
    private fun inCall(): Boolean = (audio?.mode ?: AudioManager.MODE_NORMAL).let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }

    private fun moment(): GuardRules.Moment {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return GuardRules.Moment(pm.isInteractive, km.isKeyguardLocked, inCall(), System.currentTimeMillis())
    }

    private fun record(e: GuardRules.Event?) {
        if (e == null) return
        if (e.kind == GuardRules.Kind.ACCESSIBILITY || e.kind == GuardRules.Kind.NOTIF_ACCESS) lastGrant = e.at
        Guard.log(e)
        if (e.alert) Guard.alert(this, e)
    }

    // ---------------------------------------------------------------- Horus Pause (ChainRules): which app is in front, only while it matters
    private var lastGrant = 0L
    private var trusted = false
    private var callWarned = false
    private var remoteApp: String? = null
    private var remoteWarned = false
    private var front: String? = null
    private var lastLook = 0L

    /**
     * Runs only while the screen is on. It reads which app is in front only during a call or in the half hour after an
     * app was given risky access; the rest of the time it checks the call state and nothing else.
     */
    private val appWatch = object : Runnable {
        override fun run() {
            val call = inCall(); val now = System.currentTimeMillis()
            if (!call) { trusted = false; callWarned = false; remoteApp = null; remoteWarned = false }
            if (Guard.pause && (call || now - lastGrant in 0..ChainRules.WINDOW) && DeepScan.hasUsageAccess(this@GuardService)) look(now, call)
            else { front = null; lastLook = 0L }
            h.postDelayed(this, if (call) 2000L else 5000L)
        }
    }

    private fun look(now: Long, call: Boolean) {
        val first = lastLook == 0L
        val seen = ArrayList<String>()
        try {
            val um = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            // the first look finds what was already open; later ones overlap a little, as events can arrive late
            val ev = um.queryEvents(if (first) now - 10 * 60_000L else lastLook - 3000L, now)
            val e = UsageEvents.Event()
            while (ev.hasNextEvent()) { ev.getNextEvent(e); if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && e.packageName != null) seen += e.packageName }
        } catch (x: Exception) { return }
        lastLook = now
        val fresh = if (first) seen.takeLast(1) else seen
        for (p in fresh.distinct()) if (p != front) opened(p, now, call)
        seen.lastOrNull()?.let { front = it }
    }

    private fun opened(pkg: String, now: Long, call: Boolean) {
        val bank = EgApps.brandOf(pkg) != null
        if (!bank && !ChainRules.isRemote(pkg)) return
        if (call && ChainRules.isRemote(pkg)) remoteApp = pkg
        val e = ChainRules.opened(pkg, bank, now, call, trusted, remoteApp, Guard.events(), ::outside) ?: return
        // once per call each: a warning that repeats every time the app is opened is one people learn to ignore
        when (e.kind) {
            GuardRules.Kind.CALL_BANK -> { if (callWarned) return; callWarned = true }
            GuardRules.Kind.REMOTE -> { if (remoteWarned && !bank) return; if (remoteWarned && callWarned) return; remoteWarned = true; if (bank) callWarned = true }
            else -> { }
        }
        record(e)
    }

    private fun outside(pkg: String): Boolean = try {
        packageManager.getApplicationInfo(pkg, 0)
        Analyzer.isSideloaded(AppInfo(pkg, pkg, "", Collector.installerOf(packageManager, pkg), 0L, isSystem(pkg), false, emptySet(), emptySet(), emptyList(), emptyList(), false, null,
            initiator = Collector.initiatorOf(packageManager, pkg)), packageName)
    } catch (e: Exception) { false }

    /** Non-system apps that started a foreground service in the seconds around [at] (Android 10+, needs Usage access). */
    private fun suspects(at: Long): List<String> {
        if (Build.VERSION.SDK_INT < 29 || !DeepScan.hasUsageAccess(this)) return emptyList()
        return try {
            val um = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val ev = um.queryEvents(at - 15_000L, at + 2_000L)
            val out = LinkedHashSet<String>(); val e = UsageEvents.Event()
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.FOREGROUND_SERVICE_START && e.packageName != packageName && !isSystem(e.packageName)) out += e.packageName
            }
            out.toList()
        } catch (x: Exception) { emptyList() }
    }

    private fun isSystem(pkg: String): Boolean = try {
        (packageManager.getApplicationInfo(pkg, 0).flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
    } catch (e: Exception) { false }

    // ---------------------------------------------------------------- camera
    private val camCb = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(id: String) { busyCams.remove(id) }
        override fun onCameraUnavailable(id: String) {
            busyCams.add(id)
            val m = moment()
            // check again shortly: face unlock opens the camera just as the screen turns on
            h.postDelayed({
                if (id in busyCams && System.currentTimeMillis() - lastCam > 60_000L) {
                    val now = moment()
                    val e = GuardRules.camera(m.copy(screenOn = m.screenOn || now.screenOn && !now.locked, locked = m.locked && now.locked), suspects(m.at))
                    if (e.alert || System.currentTimeMillis() - lastCam > 600_000L) { lastCam = System.currentTimeMillis(); record(e) }
                }
            }, 1500L)
        }
    }

    private fun listenCamera() {
        try { cams = getSystemService(Context.CAMERA_SERVICE) as CameraManager; cams?.registerAvailabilityCallback(camCb, h) } catch (e: Exception) { }
    }

    // ---------------------------------------------------------------- microphone
    private val micCb = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
            val active = !configs.isNullOrEmpty()
            if (active && micSince == 0L) {
                micSince = System.currentTimeMillis(); micMoment = moment()
                h.postDelayed(micCheck, 3500L)
            } else if (!active) { micSince = 0L; micMoment = null }
        }
    }

    private val micCheck = Runnable {
        val m = micMoment ?: return@Runnable
        val cur = try { audio?.activeRecordingConfigurations.orEmpty() } catch (e: Exception) { emptyList() }
        if (cur.isEmpty() || System.currentTimeMillis() - lastMic < 60_000L) return@Runnable
        val silenced = Build.VERSION.SDK_INT >= 29 && cur.all { it.isClientSilenced }
        val e = GuardRules.mic(m, cur.map { it.clientAudioSource }, silenced, System.currentTimeMillis() - micSince, suspects(m.at)) ?: return@Runnable
        if (e.alert || System.currentTimeMillis() - lastMic > 600_000L) { lastMic = System.currentTimeMillis(); record(e) }
    }

    private fun listenMic() {
        try { audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager; audio?.registerAudioRecordingCallback(micCb, h) } catch (e: Exception) { }
    }

    // ---------------------------------------------------------------- risky settings
    private fun accessibility(): Set<String> = (try { Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) } catch (e: Exception) { null })
        .orEmpty().split(':').mapNotNull { it.substringBefore('/').trim().ifEmpty { null } }.toSet()
    private fun listeners(): Set<String> = try { NotificationManagerCompat.getEnabledListenerPackages(this) } catch (e: Exception) { emptySet() }
    private fun adminSet(): Set<String> = try { (getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager).activeAdmins?.map { it.packageName }?.toSet() ?: emptySet() } catch (e: Exception) { emptySet() }

    private fun checkGrants() {
        val now = System.currentTimeMillis()
        val a = accessibility(); record(GuardRules.newGrants(GuardRules.Kind.ACCESSIBILITY, acc, a, ::isSystem, now)); acc = a
        val n = listeners(); record(GuardRules.newGrants(GuardRules.Kind.NOTIF_ACCESS, nls, n, ::isSystem, now)); nls = n
        val d = adminSet(); record(GuardRules.newGrants(GuardRules.Kind.ADMIN, admins, d, ::isSystem, now)); admins = d
    }

    private val settingsObs = object : ContentObserver(h) { override fun onChange(selfChange: Boolean) = checkGrants() }

    private fun listenSettings() {
        try {
            contentResolver.registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, settingsObs)
            contentResolver.registerContentObserver(Settings.Secure.getUriFor("enabled_notification_listeners"), false, settingsObs)
        } catch (e: Exception) { }
    }

    // ---------------------------------------------------------------- installs and the screen
    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> { screenOffSince = System.currentTimeMillis(); h.removeCallbacks(appWatch) }
                Intent.ACTION_SCREEN_ON -> { screenOffSince = 0L; checkGrants(); h.removeCallbacks(appWatch); h.post(appWatch) }
                Intent.ACTION_PACKAGE_ADDED -> {
                    if (i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                    val pkg = i.data?.schemeSpecificPart ?: return
                    if (pkg == packageName || isSystem(pkg)) return
                    val a = AppInfo(pkg, pkg, "", Collector.installerOf(packageManager, pkg), 0L, false, false, emptySet(), emptySet(), emptyList(), emptyList(), false, null,
                        initiator = Collector.initiatorOf(packageManager, pkg))
                    record(GuardRules.install(pkg, Analyzer.isSideloaded(a, packageName), System.currentTimeMillis()))
                    h.postDelayed({ checkGrants() }, 2000L)
                }
            }
        }
    }

    private fun listenBroadcasts() {
        try {
            ContextCompat.registerReceiver(this, rx, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) }, ContextCompat.RECEIVER_NOT_EXPORTED)
            ContextCompat.registerReceiver(this, rx, IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") }, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (e: Exception) { }
    }

    // ---------------------------------------------------------------- hourly: admins (no change signal) and night uploads
    private val hourly = object : Runnable {
        override fun run() {
            checkGrants()
            Thread { checkUploads() }.start()
            h.postDelayed(this, 3600_000L)
        }
    }

    private fun checkUploads() {
        val end = System.currentTimeMillis(); val start = lastUploadCheck; lastUploadCheck = end
        // only a stretch the screen stayed off for the whole time
        if (screenOffSince == 0L || screenOffSince > start || !DeepScan.hasUsageAccess(this)) return
        try {
            val nsm = getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            val byUid = HashMap<Int, Long>()
            for (type in listOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)) {
                try {
                    val st = nsm.querySummary(type, null, start, end)
                    val b = NetworkStats.Bucket()
                    while (st.hasNextBucket()) { st.getNextBucket(b); byUid[b.uid] = (byUid[b.uid] ?: 0L) + b.txBytes }
                    st.close()
                } catch (e: Exception) { }
            }
            val launcher = try {
                packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).mapNotNull { it.activityInfo?.packageName }.toSet()
            } catch (e: Exception) { emptySet() }
            for ((uid, tx) in byUid) {
                val pk = try { packageManager.getPackagesForUid(uid) } catch (e: Exception) { null } ?: continue
                if (pk.size != 1 || pk[0] == packageName || isSystem(pk[0])) continue
                val a = AppInfo(pk[0], pk[0], "", Collector.installerOf(packageManager, pk[0]), 0L, false, false, emptySet(), emptySet(), emptyList(), emptyList(), false, null,
                    initiator = Collector.initiatorOf(packageManager, pk[0]))
                record(GuardRules.upload(pk[0], tx, pk[0] !in launcher, Analyzer.isSideloaded(a, packageName), end))
            }
        } catch (e: Exception) { }
    }
}

/** Starts Horus Guard and network watch again after the phone restarts or the app is updated, if the person had them on. */
class GuardBoot : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Prefs.init(c)
        if (Guard.on) Guard.start(c)
        TrackerWatch.paused(c) // it needs the app on screen to go on: say so
        // network watch, if it was on and the VPN is still allowed
        if (NetWatch.on && NetWatch.supported && NetWatch.consent(c) == null) NetWatch.start(c)
    }
}
