package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * When Horus Guard alerts. The cases are the everyday ones that must stay quiet (face unlock, a voice note, a call,
 * "Hey Google", a backup at night) and the spyware ones that must not (camera or microphone started while locked,
 * a new Accessibility or admin app, an outside-store install, a hidden app uploading).
 */
class GuardRulesTest {
    private val locked = GuardRules.Moment(screenOn = false, locked = true, inCall = false, at = 1L)
    private val inUse = GuardRules.Moment(screenOn = true, locked = false, inCall = false, at = 1L)

    @Test fun cameraWhileLockedAlerts() {
        assertTrue(GuardRules.camera(locked, listOf("com.spy")).alert)
        assertTrue("screen on but still on the lock screen", GuardRules.camera(inUse.copy(locked = true), emptyList()).alert)
        assertFalse("the person is using the phone", GuardRules.camera(inUse, emptyList()).alert)
        assertFalse("a video call", GuardRules.camera(locked.copy(inCall = true), emptyList()).alert)
    }

    @Test fun micStartedWhileLockedAlertsButNotEverydayUse() {
        assertTrue(GuardRules.mic(locked, listOf(1), silenced = false, lastedMs = 4000, suspects = listOf("com.spy"))!!.alert)
        assertFalse("during a call", GuardRules.mic(locked.copy(inCall = true), listOf(7), false, 4000, emptyList())!!.alert)
        assertFalse("started by the person with the screen on", GuardRules.mic(inUse, listOf(1), false, 60_000, emptyList())!!.alert)
        assertFalse("Android feeds the app silence", GuardRules.mic(locked, listOf(1), true, 4000, emptyList())!!.alert)
        assertFalse("too short to matter", GuardRules.mic(locked, listOf(1), false, 1000, emptyList())!!.alert)
        assertNull("the assistant's own wake word listening", GuardRules.mic(locked, listOf(GuardRules.HOTWORD), false, 60_000, emptyList()))
        assertTrue("wake word plus a real recording", GuardRules.mic(locked, listOf(GuardRules.HOTWORD, 1), false, 4000, emptyList())!!.alert)
    }

    @Test fun newRiskyGrantsToNonSystemAppsAlert() {
        val sys = setOf("com.google.android.marvin.talkback")
        val e = GuardRules.newGrants(GuardRules.Kind.ACCESSIBILITY, setOf("a"), setOf("a", "com.spy", "com.google.android.marvin.talkback"), { it in sys }, 5L)!!
        assertTrue(e.alert); assertEquals(listOf("com.spy"), e.pkgs)
        assertNull("only a system app was added", GuardRules.newGrants(GuardRules.Kind.ADMIN, emptySet(), sys, { it in sys }, 5L))
        assertNull("something was removed, nothing added", GuardRules.newGrants(GuardRules.Kind.NOTIF_ACCESS, setOf("a", "b"), setOf("a"), { false }, 5L))
    }

    @Test fun outsideStoreInstallAlerts() {
        assertTrue(GuardRules.install("com.x", sideloaded = true, at = 1L)!!.alert)
        assertNull(GuardRules.install("com.x", sideloaded = false, at = 1L))
    }

    @Test fun nightUploadsAlertOnlyForHiddenOrOutsideStoreApps() {
        val mb = 1024L * 1024
        assertTrue(GuardRules.upload("com.spy", 40 * mb, hidden = true, sideloaded = false, at = 1L)!!.alert)
        assertTrue(GuardRules.upload("com.apk", 40 * mb, hidden = false, sideloaded = true, at = 1L)!!.alert)
        assertFalse("a store app backing up at night is written down only", GuardRules.upload("com.google.android.apps.photos", 500 * mb, false, false, 1L)!!.alert)
        assertFalse("between 20 and 30 MB is written down only", GuardRules.upload("com.spy", 25 * mb, true, false, 1L)!!.alert)
        assertNull("small traffic is not even written down", GuardRules.upload("com.spy", 5 * mb, true, true, 1L))
    }
}
