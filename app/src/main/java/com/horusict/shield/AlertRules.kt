/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * What a phone notification says. The rule (owner, 2026-12-22): every alert reaches the person as a notification with
 * one short line; the details are inside the app. Pure, so tests cover it.
 *
 * One exception keeps people safe: when the automatic scan finds signs that someone is watching this phone, the
 * notification stays neutral. Whoever planted the spyware may read the notifications (or the lock screen), and a line
 * that names it would warn them before the person has seen the safety plan.
 */
object AlertRules {
    enum class News { WATCHED, FAKE_APP, RISK, ACCESS, OUTSIDE }

    private val watching = listOf("stalkerware:", "hidden-app:", "spoofed-installer:", "device-owner:", "c2-conn:", "bait-opened", "keyboard:", "daily-upload:")
    private val fake = listOf("fake-finance:", "eg-signature-changed:", "eg-official-outside:", "whatsapp-mod:")

    /** The most important new thing since the previous scan; null when nothing new matters. */
    fun news(before: Set<String>, findings: List<Finding>, newAccess: Boolean, newOutside: Boolean): News? {
        val fresh = findings.filter { it.ioc && it.key !in before }
        return when {
            fresh.any { f -> f.stalker || watching.any { f.key.startsWith(it) } } -> News.WATCHED
            fresh.any { f -> fake.any { f.key.startsWith(it) } } -> News.FAKE_APP
            fresh.isNotEmpty() -> News.RISK
            newAccess -> News.ACCESS
            newOutside -> News.OUTSIDE
            else -> null
        }
    }

    /** Title and text of the scan's notification. [detailed] is the person's choice in Settings. */
    fun scan(n: News, detailed: Boolean): Pair<String, String> {
        val more = L.t("افتح Horus Shield لترى التفاصيل.", "افتح Horus Shield علشان تشوف التفاصيل.", "Open Horus Shield to see the details.")
        val line = when (n) {
            News.WATCHED -> null
            News.FAKE_APP -> L.t("تطبيق يبدو مزيفًا على هاتفك", "فيه تطبيق شكله مزيف على موبايلك", "An app on your phone looks fake")
            News.RISK -> L.t("وجد الفحص شيئًا خطيرًا", "الفحص لقى حاجة خطيرة", "The scan found something dangerous")
            News.ACCESS -> L.t("تطبيق حصل على صلاحية خطيرة", "فيه تطبيق خد صلاحية خطيرة", "An app was given risky access")
            News.OUTSIDE -> L.t("تطبيق جديد من خارج المتجر", "فيه تطبيق جديد من برّه المتجر", "A new app from outside a store")
        }
        return if (line == null || !detailed) neutral() else line to more
    }

    fun neutral(): Pair<String, String> =
        "Horus Shield" to L.t("لديك نتيجة فحص جديدة. افتح التطبيق لمراجعتها.", "عندك نتيجة فحص جديدة. افتح البرنامج علشان تراجعها.", "You have a new scan result. Open the app to review it.")

    /** The same kind of event from the same app replaces its older notification, so repeats never pile up. */
    fun id(e: GuardRules.Event): Int = 1000 + ((e.kind.ordinal * 7919 + (e.pkgs.firstOrNull() ?: "").hashCode()) and 0xFFFF)
}
