package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Monitoring apps no list knows: the shape must be caught, and the messengers and backups people live with must not. */
class WatchRulesTest {
    private val spy = arrayOf("RECORD_AUDIO", "CAMERA", "ACCESS_BACKGROUND_LOCATION", "READ_SMS", "READ_CALL_LOG", "READ_CONTACTS")
    private fun app(vararg g: String, icon: Boolean = true, system: Boolean = false, monitor: String? = null) =
        AppInfo("com.x", "X", "1", null, 0L, system, icon, g.map { "android.permission.$it" }.toSet(), emptySet(), emptyList(), emptyList(), false, null, monitor = monitor)
    private val d = DeviceData(1L, "self", emptyList(), emptySet(), emptySet(), emptySet(), true, 0, false, false, false, 34, "14", "", "", emptyList(), "", "", "", null, null, false, null, emptyList(), null, null)

    @Test fun theShapeOfSpyware() {
        assertTrue("outside a store, six senses", WatchRules.pattern(app(*spy), d, true))
        assertTrue("hidden, five senses", WatchRules.pattern(app(*spy.take(5).toTypedArray(), icon = false), d, false))
        assertTrue("sees the screen too", WatchRules.pattern(app(*spy.take(5).toTypedArray()), d.copy(accessibility = setOf("com.x")), true))
        assertTrue(WatchRules.patternFinding(app(*spy), d, "x", "y").let { it.ioc && it.stalker })
    }

    @Test fun everydayAppsAreQuiet() {
        assertFalse("a messenger from a store has as many", WatchRules.pattern(app(*spy), d, false))
        assertFalse("a messenger from its own site: mic, camera, contacts, photos, notifications", WatchRules.pattern(app("RECORD_AUDIO", "CAMERA", "READ_CONTACTS", "READ_MEDIA_IMAGES"), d.copy(notifListeners = setOf("com.x")), true))
        assertFalse(WatchRules.pattern(app(*spy, icon = false, system = true), d, true))
        assertEquals("images and video are one sense", 1, WatchRules.senses(app("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO"), d).size)
        assertFalse("location only while in use", "location always" in WatchRules.senses(app("ACCESS_FINE_LOCATION"), d))
    }

    @Test fun aLittleEveryDay() {
        val a = app("RECORD_AUDIO", "READ_CONTACTS")
        assertTrue(WatchRules.drip(a, d, true, listOf(3, 4, 2, 5, 3, 2, 4)))
        assertTrue("the phone was off one day", WatchRules.drip(a, d, true, listOf(3, 4, 0, 5, 3, 2, 4)))
        assertFalse("used on some days", WatchRules.drip(a, d, true, listOf(9, 0, 0, 8, 0, 0, 9)))
        assertFalse("a big upload has its own rule", WatchRules.drip(a, d, true, listOf(20, 20, 20, 20, 20, 20, 20)))
        assertFalse("a store app", WatchRules.drip(a, d, false, listOf(3, 4, 2, 5, 3, 2, 4)))
        assertFalse("reaches nothing private", WatchRules.drip(app(), d, true, listOf(3, 4, 2, 5, 3, 2, 4)))
        assertFalse("no Usage access", WatchRules.drip(a, d, true, emptyList()))
    }

    @Test fun declaredMonitoring() {
        assertNull(WatchRules.declared(app(), "x", "y", true))
        val f = WatchRules.declared(app(monitor = "child_monitoring"), "x", "y", false)!!
        assertTrue(f.ioc && f.stalker)
        assertEquals("the alert must not warn whoever is watching", AlertRules.News.WATCHED, AlertRules.news(emptySet(), listOf(f), false, false))
        assertFalse("a work phone", WatchRules.declared(app(monitor = "enterprise_management"), "x", "y", false)!!.ioc)
    }

    @Test fun sayingCompanyIsNotADisguise() {
        for (v in listOf("enterprise_management", " Enterprise_Management ")) {
            val f = WatchRules.declared(app(monitor = v), "x", "y", true)!!
            assertTrue("from outside a store: $v", f.sev == Sev.HIGH && f.ioc && f.stalker)
            assertEquals("from a store: $v", Sev.MED, WatchRules.declared(app(monitor = v), "x", "y", false)!!.sev)
        }
    }

    @Test fun aBlankFlagDeclaresNothing() {
        for (v in listOf(null, "", "  ", "\n")) {
            assertNull(WatchRules.flag(v))
            assertNull(WatchRules.declared(app(monitor = v), "x", "y", true))
        }
        assertEquals("child_monitoring", WatchRules.flag(" Child_Monitoring "))
    }

    @Test fun dailyUploadAdviceStartsWithSafety() {
        val days = listOf(3L, 4L, 2L, 5L, 3L, 2L, 4L)
        for (icon in listOf(true, false)) {
            val todo = WatchRules.dripFinding(app(icon = icon), days, "x").todo
            assertTrue(listOf("safety plan", "خطة الأمان").any { it in todo })
        }
        assertNull("an app with an icon is not an alert", AlertRules.news(emptySet(), listOf(WatchRules.dripFinding(app(), days, "x")), false, false))
        assertEquals("a hidden one is, and stays neutral", AlertRules.News.WATCHED, AlertRules.news(emptySet(), listOf(WatchRules.dripFinding(app(icon = false), days, "x")), false, false))
    }
}
