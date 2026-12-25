/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The kept report comes back exactly as it was, or not at all. */
class LastReportTest {
    private val r = ScanResult(
        atMillis = 1_766_000_000_000L, score = 71, grade = "B", verdict = "compromised", headline = "علامات",
        findings = listOf(
            Finding("stalkerware:com.x", Sev.CRIT, "برنامج تجسس", "why", "do", listOf("com.x 1.0", "\"q\""), "com.x", listOf(Fix.UNINSTALL, Fix.APP_SETTINGS), ioc = true, stalker = true),
            Finding("no-lock", Sev.HIGH, "t", "w", "d", fixes = listOf(Fix.LOCK))),
        checks = listOf(Check("lock", CheckState.FAIL, "off", "set one", Fix.LOCK), Check("adb", CheckState.PASS, "off")),
        changes = listOf("1 new app"), verified = listOf("ok"), exposure = listOf(Exposure("Camera", listOf("a", "b"))),
        appCount = 200, userAppCount = 40, intelDate = "2026-12-25", deep = true, iocCount = 1, basis = listOf("برنامج تجسس"),
        doors = listOf(Door("Chats", "WhatsApp", CheckState.WARN, "60 days")))

    @Test fun roundTrip() = assertEquals(r, LastReport.read(LastReport.write(r, "eg"), "eg"))
    @Test fun anotherLanguageIsNotShown() = assertNull(LastReport.read(LastReport.write(r, "eg"), "en"))
    @Test fun aBrokenFileIsNotHalfShown() {
        val s = LastReport.write(r, "eg")
        assertNull(LastReport.read(s.dropLast(20), "eg")); assertNull(LastReport.read("", "eg"))
        assertNull(LastReport.read(s.replace("\"CRIT\"", "\"NEW\""), "eg")); assertNull(LastReport.read(s.replace("\"v\":1", "\"v\":2"), "eg"))
    }
}
