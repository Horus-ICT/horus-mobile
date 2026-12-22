/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * What happened on the phone, in order: apps installed recently (and from where), what Horus Guard saw, and how
 * each scan judged the phone. Read in order it turns signs into a story ("installed over USB at 23:04, given
 * Accessibility two minutes later, uploading since"), which is what a person, or a lawyer, needs. Pure: tests feed it
 * data. Built from what is already on the phone; nothing is sent.
 */
object Timeline {
    enum class Level { DANGER, WARN, INFO }
    data class Entry(val at: Long, val level: Level, val title: String, val detail: String = "", val pkg: String? = null)

    private const val DAY = 24 * 3600_000L

    /** [sideloaded] and [spoofed] are the scan's own rules (Analyzer.isSideloaded / spoofedStore), passed in so tests can run without the analyzer. */
    fun build(d: DeviceData?, guard: List<GuardRules.Event>, scans: List<History.Entry>, now: Long, sideloaded: (AppInfo) -> Boolean, spoofed: (AppInfo) -> Boolean,
              days: Int = 90, label: (String) -> String = { it }): List<Entry> {
        val out = ArrayList<Entry>()
        val from = now - days * DAY
        if (d != null) {
            for (a in d.apps) {
                if (a.system || a.pkg == d.selfPkg || a.firstInstall < from || a.firstInstall <= 0) continue
                val side = sideloaded(a)
                val risky = buildList {
                    if (a.pkg in d.accessibility) add("Accessibility")
                    if (a.pkg in d.admins) add(L.t("مسؤول جهاز", "مسؤول جهاز", "Device admin"))
                    if (a.pkg in d.notifListeners) add(L.t("قراءة الإشعارات", "قراية الإشعارات", "Notification access"))
                    if (a.pkg == d.defaultSms) add(L.t("تطبيق الرسائل الافتراضي", "تطبيق الرسايل الافتراضي", "Default SMS app"))
                }
                val how = when {
                    spoofed(a) -> L.t("من كمبيوتر عبر USB (يدّعي أنه من متجر)", "من كمبيوتر بكابل USB (بيدّعي إنه من متجر)", "from a computer over USB (claims a store)")
                    a.initiator == "com.android.shell" -> L.t("من كمبيوتر عبر USB", "من كمبيوتر بكابل USB", "from a computer over USB")
                    side && d.apps.any { it.pkg == a.initiator && !it.system } -> L.t("ثبّته ", "سطّبه ", "by ") + label(a.initiator!!)
                    side -> L.t("من خارج المتجر", "من برّه المتجر", "from outside a store")
                    else -> L.t("من المتجر", "من المتجر", "from a store")
                }
                val level = when { side && risky.isNotEmpty() -> Level.DANGER; side || risky.isNotEmpty() -> Level.WARN; else -> Level.INFO }
                out += Entry(a.firstInstall, level, L.t("ثُبّت ${label(a.pkg)} $how", "اتسطّب ${label(a.pkg)} $how", "${label(a.pkg)} installed $how"),
                    if (risky.isEmpty()) "" else L.t("يملك الآن: ", "معاه دلوقتي: ", "Now holds: ") + risky.joinToString(", "), a.pkg)
            }
        }
        for (e in guard) {
            if (e.at < from) continue
            out += Entry(e.at, if (!e.alert) Level.INFO else if (e.kind == GuardRules.Kind.CALL_BANK) Level.WARN else Level.DANGER, GuardRules.words(e.kind, e.alert),
                (e.pkgs.take(3).joinToString(", ") { label(it) } + if (e.detail.isNotEmpty()) " · " + e.detail else "").trim(' ', '·'), e.pkgs.firstOrNull())
        }
        // scans: only when the verdict changed, so the list shows turning points, not every scan
        var prev: String? = null
        for (s in scans.sortedBy { it.at }) {
            if (s.at >= from && s.verdict != prev) {
                out += Entry(s.at, when (s.verdict) { "compromised" -> Level.DANGER; "suspicious", "exposed" -> Level.WARN; else -> Level.INFO },
                    L.t("الفحص: ", "الفحص: ", "Scan: ") + verdictWords(s.verdict), "${s.score}%")
            }
            prev = s.verdict
        }
        return out.sortedByDescending { it.at }
    }

    private fun verdictWords(v: String) = when (v) {
        "compromised" -> L.t("علامات اختراق", "علامات اختراق", "signs of compromise")
        "suspicious" -> L.t("يحتاج إلى مراجعة", "محتاج مراجعة", "needs a review")
        "exposed" -> L.t("مكشوف لثغرات مستغلة", "مكشوف لثغرات مستغلة", "open to exploited flaws")
        else -> L.t("لا علامات اختراق", "مفيش علامات اختراق", "no signs of compromise")
    }
}
