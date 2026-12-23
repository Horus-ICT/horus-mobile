/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/** The three questions the report answers. Every finding belongs to exactly one. */
enum class Question { SPY, MONEY, DOORS }

/**
 * Which question a finding answers:
 *  SPY    someone, or something, is or may be on the phone: spying apps, malware, a changed system, traffic that is read
 *  MONEY  bank and wallet apps, the messages that carry their codes, loan apps, and WhatsApp (the way most scams start)
 *  DOORS  nothing was found inside, but the way in is open: old software, no lock, installs from outside a store
 * A key nobody placed still shows: as SPY when it is a sign of compromise, else as DOORS. QuestionsTest reads the code
 * and fails when a finding was added without a place here.
 */
object Questions {
    internal val places: Map<Question, Set<String>> = mapOf(
        Question.SPY to setOf(
            "stalkerware", "hidden-app", "monitoring-tool", "watch-pattern", "daily-upload", "uploads", "keyboard",
            "accessibility", "device-admin", "device-owner", "notification-access", "known-malware", "preloaded-malware",
            "fake-system", "dropped-by", "spoofed-installer", "hooking", "c2-conn", "bait-opened", "proxy", "user-ca", "dns-hijack",
            "boot-failed", "bootloader-unlocked", "patch-mismatch", "attest-revoked",
            "root-exe", "root-nat", "root-hosts", "root-boot", "root-modules", "root-tmp",
        ),
        Question.MONEY to setOf(
            "fake-finance", "finance-lookalike", "banker-pattern", "eg-signature-changed", "eg-official-outside", "default-sms",
            "nfc-relay", "nfc-reader", "loan-data", "whatsapp-mod", "whatsapp-outside",
        ),
        Question.DOORS to setOf(
            "app-flaw", "app-flaw-used", "updates-stalled", "android-patch", "android-kev", "android-eol", "no-lock", "adb-wifi",
            "install-unknown-apps", "sideloaded-apps", "rooted", "root-selinux", "debug-build", "debug-signed",
        ),
    )

    fun of(f: Finding): Question {
        val k = f.key.substringBefore(':')
        return places.entries.firstOrNull { k in it.value }?.key ?: if (f.ioc) Question.SPY else Question.DOORS
    }

    fun findings(r: ScanResult, q: Question): List<Finding> = r.findings.filter { of(it) == q }

    /** FAIL: signs of compromise. WARN: something to check or close. PASS: nothing found, which is not a promise. */
    fun state(fs: List<Finding>): CheckState = when {
        fs.any { it.ioc } -> CheckState.FAIL
        fs.isNotEmpty() -> CheckState.WARN
        else -> CheckState.PASS
    }
}
