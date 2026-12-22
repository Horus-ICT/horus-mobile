/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * When Horus Guard alerts, and when it only writes the event down. Pure: the service feeds it facts, tests feed it cases.
 *
 * The rule of thumb is "started while nobody was using the phone". Since Android 9, an app in the background cannot
 * use the camera or microphone; to do it anyway it must run as a foreground service, which is exactly what spyware
 * does. So the camera or microphone being turned on while the screen is off or locked, outside a call, is the moment
 * that matters. Recording that the person started themselves (a voice note, then locking the phone) began with the
 * screen on and is not an alert. Android's own always-on listening ("Hey Google", source HOTWORD) is never an alert.
 */
object GuardRules {
    /** MediaRecorder.AudioSource.HOTWORD (a hidden constant): the assistant's own wake-word listening. */
    const val HOTWORD = 1999

    enum class Kind { CAMERA, MIC, ACCESSIBILITY, ADMIN, NOTIF_ACCESS, SIDELOAD, UPLOAD, BAIT, NET, CALL_BANK, REMOTE, CHAIN }
    data class Event(val kind: Kind, val at: Long, val alert: Boolean, val pkgs: List<String> = emptyList(), val detail: String = "")

    data class Moment(val screenOn: Boolean, val locked: Boolean, val inCall: Boolean, val at: Long)

    /** Camera opened by someone. [suspects] are apps that started a foreground service around that moment. */
    fun camera(m: Moment, suspects: List<String>): Event {
        val unattended = !m.screenOn || m.locked
        return Event(Kind.CAMERA, m.at, alert = unattended && !m.inCall, pkgs = suspects)
    }

    /**
     * A recording started. [sources] are the active recordings' audio sources; [silenced] means Android is feeding
     * them silence (the app cannot hear); [lastedMs] is how long it was still running when checked.
     */
    fun mic(m: Moment, sources: List<Int>, silenced: Boolean, lastedMs: Long, suspects: List<String>): Event? {
        val real = sources.filter { it != HOTWORD }
        if (real.isEmpty()) return null
        val unattended = (!m.screenOn || m.locked) && !m.inCall && !silenced
        return Event(Kind.MIC, m.at, alert = unattended && lastedMs >= 3000, pkgs = suspects)
    }

    /** Settings that let an app watch everything: an alert the moment a non-system app gets one. */
    fun newGrants(kind: Kind, before: Set<String>, now: Set<String>, isSystem: (String) -> Boolean, at: Long): Event? {
        val added = (now - before).filterNot(isSystem)
        return if (added.isEmpty()) null else Event(kind, at, alert = true, pkgs = added.sorted())
    }

    /** An app installed from outside a store (the same rule as the scan uses). */
    fun install(pkg: String, sideloaded: Boolean, at: Long): Event? = if (sideloaded) Event(Kind.SIDELOAD, at, alert = true, pkgs = listOf(pkg)) else null

    /**
     * Data sent while the screen stayed off. Alert only when the app is hidden (no launcher icon) or came from
     * outside a store and sent a lot: phone backups and chat apps upload at night too, so they are only written down.
     */
    fun upload(pkg: String, bytes: Long, hidden: Boolean, sideloaded: Boolean, at: Long): Event? {
        if (bytes < 20L * 1024 * 1024) return null
        return Event(Kind.UPLOAD, at, alert = (hidden || sideloaded) && bytes >= 30L * 1024 * 1024, pkgs = listOf(pkg), detail = "${bytes / (1024 * 1024)} MB")
    }

    /** What happened, in a few words, for alerts and the timeline. [alert] false: only written down (the phone was in use). */
    fun words(k: Kind, alert: Boolean = true): String = when (k) {
        Kind.CAMERA -> if (!alert) L.t("استُخدمت الكاميرا", "الكاميرا اتستخدمت", "The camera was used") else L.t("الكاميرا اشتغلت والهاتف مقفول", "الكاميرا اشتغلت والموبايل مقفول", "The camera turned on while the phone was locked")
        Kind.MIC -> if (!alert) L.t("استُخدم الميكروفون", "المايك اتستخدم", "The microphone was used") else L.t("الميكروفون اشتغل والهاتف مقفول", "المايك اشتغل والموبايل مقفول", "The microphone turned on while the phone was locked")
        Kind.ACCESSIBILITY -> L.t("تطبيق حصل الآن على صلاحية Accessibility", "تطبيق خد دلوقتي صلاحية Accessibility", "An app was just given Accessibility")
        Kind.NOTIF_ACCESS -> L.t("تطبيق حصل الآن على قراءة الإشعارات", "تطبيق خد دلوقتي صلاحية قراية الإشعارات", "An app was just given notification access")
        Kind.ADMIN -> L.t("تطبيق أصبح الآن مسؤول جهاز", "تطبيق بقى دلوقتي مسؤول جهاز", "An app just became a device admin")
        Kind.SIDELOAD -> L.t("تطبيق ثُبّت الآن من خارج المتجر", "تطبيق اتسطّب دلوقتي من برّه المتجر", "An app was just installed from outside a store")
        Kind.UPLOAD -> L.t("تطبيق أرسل بيانات كثيرة والشاشة مطفأة", "تطبيق بعت بيانات كتير والشاشة مطفية", "An app sent a lot of data while the screen was off")
        Kind.NET -> L.t("تطبيق اتصل بخادم تجسس معروف", "تطبيق كلّم سيرفر تجسس معروف", "An app contacted a known spyware server")
        Kind.CALL_BANK -> L.t("أنت في مكالمة وتطبيق أموالك مفتوح", "إنت في مكالمة وتطبيق فلوسك مفتوح", "You are on a call and your money app is open")
        Kind.REMOTE -> L.t("توقف: برنامج تحكم عن بعد أثناء مكالمة", "استنى: برنامج تحكم عن بعد وإنت في مكالمة", "Stop: a remote-control app during a call")
        Kind.CHAIN -> L.t("لا تكتب كلمة مرور البنك الآن", "متكتبش باسورد البنك دلوقتي", "Do not type your bank password now")
        Kind.BAIT -> L.t("فُتح رابط ملف الطُعم: ملفاتك أُخذت", "حد فتح لينك ملف الطُعم: ملفاتك اتاخدت", "The bait file's link was opened: your files were taken")
    }
}
