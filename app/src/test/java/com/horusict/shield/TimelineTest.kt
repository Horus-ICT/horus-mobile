package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The timeline tells the story in order: outside-store installs that got risky permissions stand out, scans show only turning points. */
class TimelineTest {
    private val now = 1_800_000_000_000L
    private val day = 24 * 3600_000L
    private fun app(pkg: String, daysAgo: Int, installer: String? = "com.android.vending", system: Boolean = false, initiator: String? = null) =
        AppInfo(pkg, pkg, "1", installer, now - daysAgo * day, system, true, emptySet(), emptySet(), emptyList(), emptyList(), false, null, initiator)
    private fun device(apps: List<AppInfo>, acc: Set<String> = emptySet()) = DeviceData(
        atMillis = now, selfPkg = "com.horusict.shield", apps = apps, accessibility = acc, notifListeners = emptySet(), admins = emptySet(),
        secure = true, encryption = 3, devOptions = false, adb = false, adbWifi = false, sdk = 34, release = "14", patch = "2026-02-05", buildTags = "release-keys",
        suPaths = emptyList(), soc = "", maker = "x", model = "x", privateDnsActive = null, privateDnsHost = null, vpn = false, proxy = null, userCerts = emptyList(),
        prev = null, deep = null)
    private val side: (AppInfo) -> Boolean = { it.installer != "com.android.vending" }
    private val spoof: (AppInfo) -> Boolean = { it.installer == "com.android.vending" && it.initiator == "com.android.shell" }

    @Test fun outsideStoreAppWithAccessibilityIsDangerAndOrderIsNewestFirst() {
        val d = device(listOf(app("com.spy", 3, installer = null), app("com.store", 10), app("com.old", 200), app("com.horusict.shield", 1), app("com.sys", 1, system = true)), acc = setOf("com.spy"))
        val t = Timeline.build(d, emptyList(), emptyList(), now, side, spoof)
        assertEquals(listOf("com.spy", "com.store"), t.map { it.pkg })
        assertEquals(Timeline.Level.DANGER, t[0].level); assertTrue(t[0].detail.contains("Accessibility"))
        assertEquals(Timeline.Level.INFO, t[1].level)
    }

    @Test fun usbInstallClaimingAStoreIsCalledWhatItIs() {
        val t = Timeline.build(device(listOf(app("com.fake", 2, initiator = "com.android.shell"))), emptyList(), emptyList(), now, { spoof(it) }, spoof)
        assertTrue(t.single().title.contains("USB")); assertEquals(Timeline.Level.WARN, t.single().level)
    }

    @Test fun guardEventsAndScanTurningPoints() {
        val g = listOf(GuardRules.Event(GuardRules.Kind.MIC, now - day, alert = true, pkgs = listOf("com.spy")), GuardRules.Event(GuardRules.Kind.CAMERA, now - 2 * day, alert = false))
        val scans = listOf(History.Entry(now - 5 * day, 90, "clean", false, false, 100), History.Entry(now - 4 * day, 88, "clean", false, true, 100), History.Entry(now - 2 * day, 40, "suspicious", true, false, 101))
        val t = Timeline.build(null, g, scans, now, side, spoof)
        assertEquals(4, t.size) // 2 guard events + 2 scans (the second "clean" is not a turning point)
        assertEquals(Timeline.Level.DANGER, t.first { it.title == GuardRules.words(GuardRules.Kind.MIC) }.level)
        assertTrue("a camera use while the phone was in use reads neutrally", t.any { it.title == GuardRules.words(GuardRules.Kind.CAMERA, alert = false) && it.level == Timeline.Level.INFO })
        assertEquals(t.sortedByDescending { it.at }, t)
    }
}
