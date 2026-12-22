package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The map of eyes lists who can see what, outside-store apps first; only an outside-store keyboard becomes a finding. */
class EyesTest {
    private val p = "android.permission."
    private fun app(pkg: String, vararg g: String, system: Boolean = false, all: Boolean = false) =
        AppInfo(pkg, pkg, "1", null, 0L, system, true, g.map { p + it }.toSet(), emptySet(), emptyList(), emptyList(), false, null, allFiles = all)
    private fun dev(vararg a: AppInfo, sdk: Int = 34, acc: Set<String> = emptySet(), kb: Set<String> = emptySet(), cur: String? = null, sms: String? = null) = DeviceData(
        1L, "com.horusict.shield", a.toList(), acc, emptySet(), emptySet(), true, 0, false, false, false, sdk, "14", "", "", emptyList(), "", "", "", null, null, false, null, emptyList(), null, null,
        defaultSms = sms, keyboards = kb, keyboard = cur)
    private fun who(d: DeviceData, k: Eyes.Kind, outside: Set<String> = emptySet()) = Eyes.build(d) { it.pkg in outside }.first { it.kind == k }.who.map { it.pkg }

    @Test fun eachEyeListsItsApps() {
        val d = dev(app("a", "RECORD_AUDIO"), app("b", "READ_MEDIA_IMAGES"), app("c", all = true), app("d", "READ_SMS"), app("e"), app("sys", "READ_SMS", system = true), acc = setOf("e", "sys"), kb = setOf("e"), sms = "a")
        assertEquals(listOf("a"), who(d, Eyes.Kind.MICROPHONE)); assertEquals(setOf("b", "c"), who(d, Eyes.Kind.PHOTOS).toSet())
        assertEquals("the default SMS app sees them without the permission showing", setOf("a", "d"), who(d, Eyes.Kind.MESSAGES).toSet())
        assertEquals("apps that came with the phone are left out", listOf("e"), who(d, Eyes.Kind.SCREEN)); assertEquals(listOf("e"), who(d, Eyes.Kind.TYPING))
        assertEquals(Eyes.Kind.entries, Eyes.build(d) { false }.map { it.kind })
    }

    @Test fun storageReachesPhotosOnlyOnOlderAndroid() {
        assertTrue(Eyes.canSeePhotos(app("a", "READ_EXTERNAL_STORAGE"), 32)); assertFalse(Eyes.canSeePhotos(app("a", "READ_EXTERNAL_STORAGE"), 33))
        assertFalse("only the pictures the person picked", Eyes.canSeePhotos(app("a", "READ_MEDIA_VISUAL_USER_SELECTED"), 34))
    }

    @Test fun outsideStoreAppsComeFirst() = assertEquals(listOf("z", "a"), who(dev(app("a", "CAMERA"), app("z", "CAMERA")), Eyes.Kind.CAMERA, setOf("z")))

    @Test fun onlyAnOutsideStoreKeyboardIsAFinding() {
        val k = app("kb"); val d = dev(k, kb = setOf("kb"), cur = "kb")
        val f = Eyes.keyboardFinding(d, k, true, "kb", "?")!!
        assertEquals(Sev.HIGH, f.sev); assertTrue(f.ioc)
        assertEquals("spyware may read the alert", AlertRules.News.WATCHED, AlertRules.news(emptySet(), listOf(f), false, false))
        assertNull("a keyboard from a store", Eyes.keyboardFinding(d, k, false, "kb", "?"))
        assertNull("installed, not switched on", Eyes.keyboardFinding(dev(k), k, true, "kb", "?"))
        assertFalse("switched on, not in use", Eyes.keyboardFinding(dev(k, kb = setOf("kb"), cur = "other"), k, true, "kb", "?")!!.ioc)
    }
}
