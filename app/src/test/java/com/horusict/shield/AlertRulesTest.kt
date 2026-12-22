package com.horusict.shield

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every alert has a short line of its own in the three languages, and a sign of being watched never leaks into it. */
class AlertRulesTest {
    private fun f(key: String, ioc: Boolean = true, stalker: Boolean = false) = Finding(key, Sev.HIGH, "t", "w", "d", ioc = ioc, stalker = stalker)
    private fun news(vararg f: Finding, before: Set<String> = emptySet(), access: Boolean = false, outside: Boolean = false) = AlertRules.news(before, f.toList(), access, outside)

    @After fun back() { L.lang = "en" }

    @Test fun theMostImportantNewThingWins() {
        assertEquals(AlertRules.News.WATCHED, news(f("fake-finance:a"), f("stalkerware:b", stalker = true), access = true))
        assertEquals(AlertRules.News.FAKE_APP, news(f("known-malware:a"), f("fake-finance:b"), outside = true))
        assertEquals(AlertRules.News.RISK, news(f("known-malware:a"), access = true))
        assertEquals(AlertRules.News.ACCESS, news(access = true, outside = true))
        assertEquals(AlertRules.News.OUTSIDE, news(outside = true))
    }

    @Test fun nothingNewSaysNothing() {
        assertNull(news())
        assertNull("already known", news(f("known-malware:a"), before = setOf("known-malware:a")))
        assertNull("a setting to improve is not an alert", news(f("no-lock", ioc = false)))
    }

    @Test fun signsOfBeingWatchedStayNeutralEvenWithDetailsOn() {
        for (k in listOf("stalkerware:x", "hidden-app:x", "spoofed-installer:x", "device-owner:x", "c2-conn:x", "bait-opened", "keyboard:x"))
            assertEquals(k, AlertRules.News.WATCHED, news(f(k)))
        assertEquals("a finding marked as stalkerware, whatever its key", AlertRules.News.WATCHED, news(f("known-malware:x", stalker = true)))
        for (l in listOf("ar", "eg", "en")) { L.lang = l; assertEquals(AlertRules.neutral(), AlertRules.scan(AlertRules.News.WATCHED, detailed = true)) }
    }

    @Test fun everyOtherAlertSaysWhatHappenedInEachLanguage() {
        val others = AlertRules.News.entries - AlertRules.News.WATCHED
        for (n in others) {
            val lines = listOf("ar", "eg", "en").map { L.lang = it; AlertRules.scan(n, true) }
            assertEquals("$n: three different texts", 3, lines.map { it.first }.toSet().size)
            lines.forEach { assertNotEquals("Horus Shield", it.first); assertTrue("$n is one short line", it.first.length in 8..45); assertFalse(it.second.isBlank()) }
            L.lang = "en"
            assertEquals("details off", AlertRules.neutral(), AlertRules.scan(n, false))
        }
        assertEquals(others.size, others.map { AlertRules.scan(it, true).first }.toSet().size)
        for (k in GuardRules.Kind.entries) for (l in listOf("ar", "eg", "en")) { L.lang = l; assertTrue("$k $l", GuardRules.words(k, true).length > 5) }
    }

    @Test fun repeatsReplaceEachOtherAndDifferentEventsDoNot() {
        fun e(k: GuardRules.Kind, p: String, at: Long) = GuardRules.Event(k, at, true, listOf(p), "")
        val a = AlertRules.id(e(GuardRules.Kind.ACCESSIBILITY, "com.spy", 1))
        assertEquals(a, AlertRules.id(e(GuardRules.Kind.ACCESSIBILITY, "com.spy", 999_999)))
        assertNotEquals(a, AlertRules.id(e(GuardRules.Kind.ADMIN, "com.spy", 1)))
        assertNotEquals(a, AlertRules.id(e(GuardRules.Kind.ACCESSIBILITY, "com.other", 1)))
        for (k in GuardRules.Kind.entries) assertTrue("never one of the fixed ids (42-45, 77)", AlertRules.id(e(k, "com.spy", 1)) >= 1000)
    }
}
