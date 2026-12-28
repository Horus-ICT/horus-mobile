/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Automatic tracker watch: off until the person switches it on, and off again whenever they like. Every 10 to 20
 * minutes it listens for 30 seconds and notes a rough place, so a tracker that travels along is found without opening
 * the app. It is a foreground service of type location started from the open app, so it needs no "all the time"
 * location permission; the price is that after a restart Android lets it go on only once the app has been opened.
 */
object TrackerWatch {
    private const val SWITCH = "trackerWatch"
    private const val ALERTS = "trackerAlerts"
    private const val STATUS_CHANNEL = "tracker_status"
    private const val ALERT_CHANNEL = "tracker_alerts"
    const val STATUS_ID = 78
    private const val MIN = 60_000L
    private const val DAY = 24 * 60 * MIN

    /** One warning: which device, its type, since when and at how many places. Kept two days. */
    data class Alert(val addr: String, val type: String, val since: Long, val at: Long, val places: Int)

    val on: Boolean get() = Prefs.str(SWITCH) == "1"
    var running by mutableStateOf(false)
    /** "off" (Bluetooth), "location", "perm", "fail" or null, as of the last check. */
    var problem by mutableStateOf<String?>(null)
    var checkedAt by mutableStateOf(0L)

    fun permissions(): Array<String> = Trackers.permissions() + (if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray())

    fun start(ctx: Context) { Prefs.put(SWITCH, "1"); resume(ctx) }

    fun stop(ctx: Context) {
        Prefs.put(SWITCH, null)
        try { ctx.stopService(Intent(ctx, TrackerWatchService::class.java)) } catch (e: Exception) { }
        try { NotificationManagerCompat.from(ctx).cancel(STATUS_ID) } catch (e: Exception) { }
    }

    /** Call only while the app is on screen: Android refuses a location service started from the background. */
    fun resume(ctx: Context) {
        if (!on || running) return
        if (!Trackers.hasPermissions(ctx)) { problem = "perm"; return }
        try { ContextCompat.startForegroundService(ctx, Intent(ctx, TrackerWatchService::class.java)) } catch (e: Exception) { problem = "fail" }
    }

    /**
     * Whether to warn. Three hearings, 30 minutes and 400 m are what AirGuard (TU Darmstadt, arXiv 2202.11813) uses.
     * Never for a tracker whose owner is beside it, for AirPods or an Apple phone, for one the person said is theirs,
     * or twice in a day for the same one.
     */
    fun due(spots: List<Trackers.Spot>, type: String, sep: Boolean?, mine: Boolean, warnedAt: Long?, now: Long): Boolean {
        if (mine || sep == false || type == "APPLE:0" || type == "APPLE:3") return false
        if (warnedAt != null && now - warnedAt < DAY) return false
        return spots.size >= 3 && spots.maxOf { it.t } - spots.minOf { it.t } >= 30 * MIN && Trackers.movesWith(spots)
    }

    /** More often while the person is on the move: that is when a tracker shows itself. */
    fun nextDelay(moved: Boolean): Long = if (moved) 10 * MIN else 20 * MIN

    fun alerts(now: Long = System.currentTimeMillis()): List<Alert> = try {
        val a = org.json.JSONArray(Prefs.str(ALERTS) ?: "[]")
        (0 until a.length()).map { val o = a.getJSONObject(it); Alert(o.getString("a"), o.getString("y"), o.getLong("s"), o.getLong("t"), o.getInt("p")) }.filter { now - it.at < 2 * DAY }
    } catch (e: Exception) { emptyList() }

    fun saveAlerts(l: List<Alert>) = Prefs.put(ALERTS, if (l.isEmpty()) null else org.json.JSONArray().apply {
        l.takeLast(20).forEach { put(org.json.JSONObject().put("a", it.addr).put("y", it.type).put("s", it.since).put("t", it.at).put("p", it.places)) }
    }.toString())

    /** After a check: warn about each device that is due. */
    fun judge(ctx: Context, heard: List<Trackers.Heard>, now: Long) {
        MyTrackers.load()
        val log = Trackers.log(); val old = alerts(now)
        val fresh = heard.mapNotNull { h ->
            val spots = log.byAddr[h.addr] ?: return@mapNotNull null
            val mine = MyTrackers.isMine(h.addr, h.kind, MyTrackers.marks, now)
            if (!due(spots, h.type, h.sep, mine, old.filter { it.addr == h.addr }.maxOfOrNull { it.at }, now)) null
            else Alert(h.addr, h.type, spots.minOf { it.t }, now, spots.map { it.lat to it.lon }.distinct().size)
        }
        if (fresh.isEmpty()) return
        saveAlerts(old.filter { o -> fresh.none { it.addr == o.addr } } + fresh)
        notifyAlert(ctx, fresh.first())
    }

    fun typeName(type: String): String {
        val k = Trackers.Kind.entries.firstOrNull { it.name == type.substringBefore(':') } ?: return type
        return Trackers.label(k, type.substringAfter(':').toIntOrNull())
    }

    fun words(a: Alert): String {
        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(a.since))
        val n = typeName(a.type)
        return L.t("$n: يتحرك معك منذ الساعة $time، وظهر في ${a.places} أماكن. قد يكون جهازك أنت. افتح التطبيق لتتأكد.",
            "$n: بيتحرك معاك من الساعة $time، وظهر في ${a.places} أماكن. ممكن يكون جهازك إنت. افتح البرنامج واتأكد.",
            "$n: moving with you since $time, heard at ${a.places} places. It may be your own. Open the app to check.")
    }

    // ---------------------------------------------------------------- notifications
    private fun channels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(STATUS_CHANNEL, L.t("مراقبة أجهزة التتبع تعمل", "مراقبة أجهزة التتبع شغالة", "Tracker watch is on"), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(ALERT_CHANNEL, L.t("تنبيهات أجهزة التتبع", "تنبيهات أجهزة التتبع", "Tracker alerts"), NotificationManager.IMPORTANCE_HIGH))
    }

    private fun open(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 78, Intent(ctx, MainActivity::class.java).putExtra("horus_trackers", true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun problemText(p: String?): String? = when (p) {
        null -> null
        "off" -> L.t("متوقفة: البلوتوث مغلق", "واقفة: البلوتوث مقفول", "Paused: Bluetooth is off")
        "location" -> L.t("متوقفة: خدمة الموقع مغلقة", "واقفة: الموقع (Location) مقفول", "Paused: Location is off")
        "perm" -> L.t("متوقفة: يلزم إذن الأجهزة القريبة والموقع", "واقفة: محتاجة إذن الأجهزة القريبة والموقع", "Paused: nearby devices and location permission needed")
        else -> L.t("متوقفة: افتح Horus Shield لتعود للعمل", "واقفة: افتح Horus Shield علشان ترجع تشتغل", "Paused: open Horus Shield to go on")
    }

    /** With "details in notifications" off, nothing here says that trackers are being looked for. */
    fun status(ctx: Context, ongoing: Boolean) = run {
        channels(ctx)
        val say = Guard.detailed
        NotificationCompat.Builder(ctx, STATUS_CHANNEL).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(if (say) L.t("مراقبة أجهزة التتبع", "مراقبة أجهزة التتبع", "Tracker watch") else "Horus Shield")
            .setContentText(if (!say) null else problemText(problem) ?: L.t("تعمل. توقفها من شاشة أجهزة التتبع", "شغالة. تقدر توقفها من شاشة أجهزة التتبع", "On. Switch it off on the Trackers screen"))
            .setOngoing(ongoing).setAutoCancel(!ongoing).setOnlyAlertOnce(true).setPriority(NotificationCompat.PRIORITY_LOW).setContentIntent(open(ctx)).build()
    }

    @SuppressLint("MissingPermission")
    fun showStatus(ctx: Context, ongoing: Boolean) { try { NotificationManagerCompat.from(ctx).notify(STATUS_ID, status(ctx, ongoing)) } catch (e: Exception) { } }

    /** After a restart or an update: say it is waiting instead of looking as if it still watches. */
    fun paused(ctx: Context) { if (on) { problem = "fail"; showStatus(ctx, false) } }

    @SuppressLint("MissingPermission")
    private fun notifyAlert(ctx: Context, a: Alert) {
        try {
            channels(ctx)
            val title = if (Guard.detailed) L.t("جهاز تتبع قد يتحرك معك", "جهاز تتبع ممكن يكون بيتحرك معاك", "A tracker may be moving with you") else "Horus Shield"
            val text = if (Guard.detailed) words(a) else L.t("حدث شيء يحتاج إلى انتباهك. افتح التطبيق.", "فيه حاجة محتاجة انتباهك. افتح البرنامج.", "Something needs your attention. Open the app.")
            NotificationManagerCompat.from(ctx).notify(79, NotificationCompat.Builder(ctx, ALERT_CHANNEL).setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(open(ctx)).setColor(0xFFD4AF37.toInt())
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(NotificationCompat.Builder(ctx, ALERT_CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle("Horus Shield").build()).build())
        } catch (e: Exception) { }
    }
}

class TrackerWatchService : Service() {
    private val scope = MainScope()
    private var busy = false
    private var last: Trackers.Spot? = null
    private val tick = "com.horusict.shield.TRACKER_TICK"
    private val rx = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { check() } }
    private val alarm: PendingIntent by lazy { PendingIntent.getBroadcast(this, 78, Intent(tick).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this); L.load()
        TrackerWatch.problem = null
        try {
            ServiceCompat.startForeground(this, TrackerWatch.STATUS_ID, TrackerWatch.status(this, true), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        } catch (e: Exception) { TrackerWatch.paused(this); stopSelf(); return } // Android restarted it while the app was closed
        ContextCompat.registerReceiver(this, rx, IntentFilter(tick), ContextCompat.RECEIVER_NOT_EXPORTED)
        TrackerWatch.running = true
        check()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = if (TrackerWatch.on) START_STICKY else { stopSelf(); START_NOT_STICKY }

    override fun onDestroy() {
        TrackerWatch.running = false
        scope.cancel()
        try { (getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(alarm) } catch (e: Exception) { }
        try { unregisterReceiver(rx) } catch (e: Exception) { }
        super.onDestroy()
    }

    private fun check() {
        if (busy) return
        busy = true
        // the phone may be asleep: stay awake for this one check, never longer than a minute
        val lock = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "horus:trackers").apply { setReferenceCounted(false); acquire(60_000L) }
        scope.launch {
            var moved = false
            try {
                val was = TrackerWatch.problem
                val why = Trackers.blocked(this@TrackerWatchService)
                if (why == null) {
                    val place = async { Trackers.locate(this@TrackerWatchService) }
                    val heard = Trackers.sweep(this@TrackerWatchService, 30_000L)
                    val p = place.await(); val now = System.currentTimeMillis()
                    TrackerWatch.problem = if (heard == null) "fail" else null
                    if (heard != null) {
                        if (p != null) {
                            val here = Trackers.note(heard, p.first, p.second, now, true)
                            moved = last?.let { Trackers.metersBetween(it, here) >= Trackers.FAR } ?: true
                            last = here
                            TrackerWatch.judge(this@TrackerWatchService, heard, now)
                        }
                        TrackerWatch.checkedAt = now
                    }
                    if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "trackerwatch heard=${heard?.size} place=${p != null}")
                } else TrackerWatch.problem = why
                if (was != TrackerWatch.problem) TrackerWatch.showStatus(this@TrackerWatchService, true)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { TrackerWatch.problem = "fail"
            } finally {
                busy = false
                if (TrackerWatch.running) try {
                    (getSystemService(Context.ALARM_SERVICE) as AlarmManager).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + TrackerWatch.nextDelay(moved), alarm)
                } catch (e: Exception) { }
                if (lock.isHeld) lock.release()
            }
        }
    }
}
