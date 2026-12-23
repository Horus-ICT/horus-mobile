/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/** An old door is found, a phone that updates itself is left alone, and age alone never becomes an accusation. */
class DoorsTest {
    private val now = 1_798_000_000_000L     // 2026-12-23
    private fun ago(days: Int) = now - TimeUnit.DAYS.toMillis(days.toLong())
    private val gm = "com.google.android.apps.messaging"
    private fun app(pkg: String, days: Int, code: Long = 999_999_999L, system: Boolean = false, installer: String? = "com.android.vending", at: Long = ago(days), on: Boolean = true) =
        AppInfo(pkg, pkg.substringAfterLast('.'), "1", if (system) null else installer, 0L, system, true, emptySet(), emptySet(), emptyList(), emptyList(), false, null, versionCode = code, lastUpdate = at, enabled = on)
    private fun phone(vararg a: AppInfo, sms: String? = gm, web: String? = "com.google.android.webview", play: Boolean = true) =
        DeviceData(now, "self", a.toList() + if (play) listOf(app("com.android.vending", 1, system = true)) else emptyList(), emptySet(), emptySet(), emptySet(), true, 0, false, false, false, 34, "14", "", "", emptyList(), "", "", "", null, null, false, null, emptyList(), null, null,
            defaultSms = sms, webView = web, buildTime = ago(200))
    private fun run(d: DeviceData, f: List<AppFloor> = Doors.BUILTIN) = Doors.judge(d, f, 20, "2026-12")
    private fun keys(r: Doors.Report) = r.findings.map { it.key }

    @Test fun theMessagesFlawOf2026() {
        val old = run(phone(app(gm, 5, code = 322_065_063L, system = true)))
        assertEquals("the build the researcher broke", listOf("app-flaw:$gm"), keys(old))
        assertEquals(CheckState.FAIL, old.doors.first().state)
        assertTrue(old.findings[0].let { it.sev == Sev.HIGH && Fix.STORE_APP in it.fixes && it.pkg == gm && !it.ioc })
        for (fixed in listOf(328_483_063L, 328_483_000L, 329_290_063L)) assertEquals("$fixed", emptyList<String>(), keys(run(phone(app(gm, 5, code = fixed, system = true)))))
        assertEquals("another app gets the messages", emptyList<String>(), keys(run(phone(app(gm, 5, code = 322_065_063L, system = true), sms = "com.samsung.android.messaging"))))
        assertEquals("switched off", emptyList<String>(), keys(run(phone(app(gm, 5, code = 322_065_063L, system = true, on = false)))))
        assertEquals("the version could not be read", emptyList<String>(), keys(run(phone(app(gm, 5, code = 0L, system = true)))))
    }

    @Test fun onlyAFlawUsedInAttacksChangesTheVerdict() {
        val d = phone(app(gm, 5, code = 1L, system = true))
        assertEquals("clean", Verdict.of(run(d).findings))
        assertEquals("exposed", Verdict.of(run(d, listOf(AppFloor(gm, 2L, "", "", exploited = true))).findings))
    }

    @Test fun updatesThatStopped() {
        val r = run(phone(app(gm, 80, system = true), app("com.google.android.webview", 70, system = true), app("com.whatsapp", 90)))
        assertEquals(listOf("updates-stalled"), keys(r))
        assertTrue("one cause, one finding, and the newest update is the date shown", r.findings.single().title.contains("70"))
        assertTrue(r.doors.count { it.state == CheckState.WARN } == 3)
    }

    @Test fun aPhoneThatUpdatesIsLeftAlone() {
        assertEquals("one was updated last week", emptyList<String>(), keys(run(phone(app(gm, 80, system = true), app("com.google.android.webview", 7, system = true), app("com.whatsapp", 90)))))
        assertEquals("a short pause", emptyList<String>(), keys(run(phone(app(gm, 44, system = true), app("com.google.android.webview", 44, system = true), app("com.whatsapp", 44)))))
        assertEquals("two apps are too few to say", emptyList<String>(), keys(run(phone(app(gm, 80, system = true), app("com.google.android.webview", 80, system = true)))))
        assertEquals("no Google Play on this phone", emptyList<String>(), keys(run(phone(app(gm, 80, system = true), app("com.google.android.webview", 80, system = true), app("com.whatsapp", 90), play = false))))
        assertEquals("installed from its own site, updated there", emptyList<String>(), keys(run(phone(app(gm, 80, system = true), app("com.google.android.webview", 80, system = true), app("org.telegram.messenger", 90, installer = null)))))
    }

    @Test fun oneOldAppIsALineNotAFinding() {
        val r = run(phone(app(gm, 2, system = true), app("com.google.android.webview", 2, system = true), app("com.whatsapp", 120)))
        assertEquals(emptyList<String>(), keys(r)); assertEquals(CheckState.WARN, r.doors.first { it.app == "whatsapp" }.state)
        assertEquals("a maker's own SMS app updates on its own calendar", CheckState.PASS, run(phone(app("com.samsung.android.messaging", 300, system = true), sms = "com.samsung.android.messaging")).doors.first().state)
    }

    @Test fun datesThePhoneCannotVouchFor() {
        val factory = 1_230_768_000_000L     // 2009-01-01, what system files carry
        assertEquals("as old as the system image", 200, Doors.age(app(gm, 0, at = factory), now, ago(200)))
        assertNull(Doors.age(app(gm, 0, at = factory), now, 0L)); assertNull("the clock is wrong", Doors.age(app(gm, 0, at = now + 1), now, ago(200)))
    }

    @Test fun thePackListReplacesOursAndIsRead() {
        assertNull("no list in the pack: ours stays", Doors.parse(null))
        assertEquals("an empty list is an answer", 0, Doors.parse(JSONArray())!!.size)
        val l = Doors.parse(JSONArray("""[{"pkg":"com.whatsapp","min":5,"zeroClick":true,"exploited":true},{"pkg":"bad name","min":5},{"pkg":"com.x","min":0},{"pkg":"com.y"},7]"""))!!
        assertEquals(1, l.size); assertTrue(l[0].let { it.minCode == 5L && it.zeroClick && it.exploited && !it.smsOnly })
    }

    @Test fun picturesFollowTheSystemUpdate() {
        val d = phone(app(gm, 2, system = true))
        assertEquals(CheckState.FAIL, Doors.judge(d, emptyList(), 200, "2026-06").doors.last().state)
        assertFalse("no patch date, no claim", Doors.judge(d, emptyList(), null, "").doors.any { it.app == "Android" })
    }
}
