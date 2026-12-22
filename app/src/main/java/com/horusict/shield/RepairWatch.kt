/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo

/**
 * "The repair witness": which apps were opened while the phone was away, from Android's own usage log (Usage access).
 * It can only say that an app was opened, when and for how long: never what was seen, copied or sent. Read when the
 * person asks, shown on the phone, kept nowhere.
 */
object RepairWatch {
    /** What an app holds. PRIVATE kinds are not needed to test a repaired phone; the rest are. */
    enum class What(val private: Boolean) { PHOTOS(true), CHATS(true), MONEY(true), FILES(true), MAIL(true), CONTACTS(true), OTHER(false) }
    enum class Type { OPEN, CLOSE, UNLOCK, START }
    data class Ev(val type: Type, val at: Long, val pkg: String = "")
    data class Opened(val pkg: String, val what: What, val times: Int, val first: Long, val last: Long, val ms: Long, val unclosed: Boolean = false)
    /** [logFrom]: the first thing the phone remembers in the period, 0 if it remembers nothing. */
    data class Report(val from: Long, val to: Long, val unlocks: Int, val restarts: Int, val logFrom: Long, val apps: List<Opened>) {
        val private: List<Opened> get() = apps.filter { it.what.private }
        /** The log starts well after the phone was handed in: it was off, or the maker keeps less. Say so, never "nothing was opened". */
        val gap: Boolean get() = logFrom == 0L || logFrom - from > 6 * 3600_000L
    }

    private val photos = setOf("com.google.android.apps.photos", "com.google.android.apps.photosgo", "com.sec.android.gallery3d", "com.miui.gallery", "com.coloros.gallery3d", "com.oneplus.gallery", "com.huawei.photos", "com.hihonor.photos", "com.vivo.gallery", "com.gallery20", "com.android.gallery3d")
    private val chats = setOf("com.whatsapp", "com.whatsapp.w4b", "com.facebook.orca", "com.facebook.katana", "com.instagram.android", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.snapchat.android", "com.viber.voip", "com.imo.android.imoim",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms")
    private val files = setOf("com.google.android.documentsui", "com.android.documentsui", "com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer", "com.android.fileexplorer", "com.coloros.filemanager", "com.huawei.filemanager", "com.hihonor.filemanager", "com.vivo.filemanager", "com.google.android.apps.docs")
    private val mail = setOf("com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider", "com.yahoo.mobile.client.android.mail")
    private val contacts = setOf("com.google.android.contacts", "com.samsung.android.app.contacts", "com.android.contacts")

    /** [image]: Android itself lists the app as a photo app. */
    fun what(pkg: String, bank: Boolean, image: Boolean): What = when {
        bank -> What.MONEY
        pkg in photos -> What.PHOTOS
        pkg in chats -> What.CHATS
        pkg in files -> What.FILES
        pkg in mail -> What.MAIL
        pkg in contacts -> What.CONTACTS
        image -> What.PHOTOS
        else -> What.OTHER
    }

    /** Pure: tests feed it events. [skip]: the home screen, Horus itself and system panels, which say nothing. */
    fun report(events: List<Ev>, from: Long, to: Long, skip: Set<String>, what: (String) -> What): Report {
        val ev = events.filter { it.at in from..to }.sortedBy { it.at }
        class Acc { var times = 0; var first = 0L; var last = 0L; var ms = 0L; var openedAt = 0L; var closedAt = 0L; var depth = 0 }
        val by = LinkedHashMap<String, Acc>()
        for (e in ev) {
            if (e.pkg in skip || e.pkg.isEmpty()) continue
            when (e.type) {
                Type.OPEN -> by.getOrPut(e.pkg) { Acc() }.let { a ->
                    // moving between an app's own screens is one visit, not several
                    if (a.depth == 0 && (a.closedAt == 0L || e.at - a.closedAt > 2000L)) a.times++
                    if (a.first == 0L) a.first = e.at
                    if (a.depth == 0) a.openedAt = e.at
                    a.depth++
                    a.last = e.at
                }
                Type.CLOSE -> by[e.pkg]?.let { a ->
                    if (a.depth > 0) {
                        a.depth--
                        if (a.depth == 0 && a.openedAt > 0L) { a.ms += e.at - a.openedAt; a.openedAt = 0L; a.closedAt = e.at }
                    }
                }
                else -> { }
            }
        }
        val apps = by.map { (p, a) -> Opened(p, what(p), a.times, a.first, a.last, a.ms, unclosed = a.depth > 0) }
            .sortedWith(compareByDescending<Opened> { it.what.private }.thenBy { it.what.ordinal }.thenByDescending { it.ms })
        return Report(from, to, ev.count { it.type == Type.UNLOCK }, ev.count { it.type == Type.START }, ev.firstOrNull()?.at ?: 0L, apps)
    }

    /** null without Usage access. */
    fun read(ctx: Context, from: Long, to: Long): Report? {
        if (!DeepScan.hasUsageAccess(ctx) || from <= 0L || to <= from) return null
        val out = ArrayList<Ev>()
        try {
            val q = (ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager).queryEvents(from, to)
            val e = UsageEvents.Event()
            while (q.hasNextEvent()) {
                q.getNextEvent(e)
                // 1 and 2: a screen came to the front and left it; 18: the lock screen was passed (Android 9+); 27: the phone started (Android 10+)
                val t = when (e.eventType) { 1 -> Type.OPEN; 2 -> Type.CLOSE; 18 -> Type.UNLOCK; 27 -> Type.START; else -> null } ?: continue
                out += Ev(t, e.timeStamp, if (t == Type.OPEN || t == Type.CLOSE) e.packageName ?: "" else "")
            }
        } catch (x: Exception) { return null }
        val pm = ctx.packageManager
        val home = try { pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME), 0).mapNotNull { it.activityInfo?.packageName }.toSet() } catch (x: Exception) { emptySet() }
        return report(out, from, to, home + setOf(ctx.packageName, "android", "com.android.systemui")) { p ->
            val image = try { pm.getApplicationInfo(p, 0).category == ApplicationInfo.CATEGORY_IMAGE } catch (x: Exception) { false }
            what(p, EgApps.brandOf(p) != null, image)
        }
    }

    fun name(w: What): String = when (w) {
        What.PHOTOS -> L.t("الصور", "الصور", "Photos")
        What.CHATS -> L.t("المحادثات والرسائل", "الشاتات والرسايل", "Chats and messages")
        What.MONEY -> L.t("البنك والمحفظة", "البنك والمحفظة", "Bank and wallet")
        What.FILES -> L.t("الملفات", "الملفات", "Files")
        What.MAIL -> L.t("البريد", "الإيميل", "Email")
        What.CONTACTS -> L.t("جهات الاتصال", "الأسماء", "Contacts")
        What.OTHER -> L.t("تطبيقات أخرى", "تطبيقات تانية", "Other apps")
    }
}
