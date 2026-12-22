package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** An app installed by another app is a dropper's trace; stores, the person and phone-to-phone transfer must never look like one. */
class InstallTreeTest {
    private val play = "com.android.vending"
    private fun app(pkg: String, installer: String? = null, initiator: String? = null, system: Boolean = false) =
        AppInfo(pkg, pkg, "1", installer, 0L, system, true, emptySet(), emptySet(), emptyList(), emptyList(), false, null, initiator = initiator)
    private val others = listOf(app("com.dropper"), app("org.fdroid.fdroid"), app(play, system = true), app("com.google.android.packageinstaller", system = true), app("com.sec.android.easyMover", system = true), app("com.horusict.shield"))
    private fun parent(a: AppInfo) = InstallTree.parent(a, (others + a).associateBy { it.pkg }, setOf(play), "com.horusict.shield")?.pkg

    @Test fun aDropperIsFound() {
        assertEquals("com.dropper", parent(app("com.payload", "com.dropper", "com.dropper")))
        assertEquals("claiming a store does not hide who started it", "com.dropper", parent(app("com.payload", play, "com.dropper")))
        assertEquals("before Android 11 only the installer name exists", "com.dropper", parent(app("com.payload", "com.dropper")))
    }

    @Test fun ordinaryInstallsAreQuiet() {
        assertNull("from the store", parent(app("a", play, play)))
        assertNull("an APK the person opened", parent(app("a", "com.google.android.packageinstaller", "com.google.android.packageinstaller")))
        assertNull("moved from the old phone", parent(app("a", play, "com.sec.android.easyMover")))
        assertNull("a store the person chose", parent(app("a", "org.fdroid.fdroid", "org.fdroid.fdroid")))
        assertNull("an app that updates itself", parent(app("a", "a", "a")))
        assertNull("USB has its own finding", parent(app("a", "com.dropper", "com.android.shell")))
        assertNull("the installer is gone", parent(app("a", "com.gone", "com.gone")))
        assertNull(parent(app("a")))
    }

    @Test fun howSerious() {
        fun f(outside: Boolean) = InstallTree.finding(app("com.payload"), app("com.dropper"), outside, "p", "d", "")
        assertEquals("suspicious", Verdict.of(listOf(f(true)))); assertTrue(f(true).ioc)
        assertEquals("a store app did it: look, do not alarm", "clean", Verdict.of(listOf(f(false)))); assertFalse(f(false).ioc)
    }
}
