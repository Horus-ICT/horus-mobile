package com.horusict.shield

import com.horusict.shield.RepairWatch.Ev
import com.horusict.shield.RepairWatch.Type
import com.horusict.shield.RepairWatch.What
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The repair witness must report what was opened in the period, and never read an empty log as "nothing happened". */
class RepairWatchTest {
    private val t0 = 1_700_000_000_000L
    private val min = 60_000L
    private val what = { p: String -> RepairWatch.what(p, bank = p == "com.bank", image = p == "com.some.gallery") }
    private fun rep(vararg e: Ev, to: Long = t0 + 300 * min) = RepairWatch.report(e.toList(), t0, to, setOf("com.launcher"), what)

    @Test fun privateAppsComeFirstWithTimesAndDuration() {
        val r = rep(Ev(Type.UNLOCK, t0 + min), Ev(Type.OPEN, t0 + 2 * min, "com.android.settings"), Ev(Type.CLOSE, t0 + 9 * min, "com.android.settings"),
            Ev(Type.OPEN, t0 + 10 * min, "com.miui.gallery"), Ev(Type.CLOSE, t0 + 14 * min, "com.miui.gallery"),
            Ev(Type.OPEN, t0 + 20 * min, "com.miui.gallery"), Ev(Type.CLOSE, t0 + 21 * min, "com.miui.gallery"))
        assertEquals(listOf("com.miui.gallery", "com.android.settings"), r.apps.map { it.pkg })
        val g = r.private.single()
        assertEquals(What.PHOTOS, g.what); assertEquals(2, g.times); assertEquals(5 * min, g.ms); assertEquals(t0 + 10 * min, g.first)
        assertEquals(1, r.unlocks); assertFalse(r.gap)
    }

    @Test fun onlyThePeriodCounts() {
        val r = rep(Ev(Type.OPEN, t0 - min, "com.whatsapp"), Ev(Type.OPEN, t0 + min, "com.android.settings"), Ev(Type.OPEN, t0 + 400 * min, "com.miui.gallery"))
        assertEquals("before handing in and after getting it back is the owner", listOf("com.android.settings"), r.apps.map { it.pkg })
    }

    @Test fun movingInsideAnAppIsOneVisitAndTheHomeScreenIsNotListed() {
        val r = rep(Ev(Type.OPEN, t0 + min, "com.whatsapp"), Ev(Type.CLOSE, t0 + 2 * min, "com.whatsapp"), Ev(Type.OPEN, t0 + 2 * min + 100, "com.whatsapp"), Ev(Type.OPEN, t0 + 3 * min, "com.launcher"))
        assertEquals(1, r.apps.single().times)
    }

    @Test fun anEmptyOrLateLogIsAGapNotAnAllClear() {
        assertTrue(rep().gap)
        assertTrue(rep(Ev(Type.START, t0 + 7 * 60 * min), to = t0 + 600 * min).gap)
        assertFalse(rep(Ev(Type.START, t0 + 60 * min)).gap)
    }

    @Test fun whatEachAppHolds() {
        assertEquals(What.MONEY, what("com.bank")); assertEquals(What.CHATS, what("com.whatsapp")); assertEquals(What.FILES, what("com.sec.android.app.myfiles"))
        assertEquals("a gallery not on the list, by Android's own category", What.PHOTOS, what("com.some.gallery"))
        assertEquals("testing the camera is part of a repair", What.OTHER, what("com.sec.android.app.camera"))
    }

    @Test fun overlappingOpensAndUnclosedVisit() {
        val r = rep(
            Ev(Type.OPEN, t0 + min, "com.whatsapp"),
            Ev(Type.OPEN, t0 + 2 * min, "com.whatsapp"),
            Ev(Type.CLOSE, t0 + 3 * min, "com.whatsapp"),
            Ev(Type.CLOSE, t0 + 6 * min, "com.whatsapp"),
            Ev(Type.OPEN, t0 + 10 * min, "com.miui.gallery"),
        )
        val wa = r.apps.single { it.pkg == "com.whatsapp" }
        assertEquals(1, wa.times)
        assertEquals(5 * min, wa.ms)
        assertFalse(wa.unclosed)
        val gal = r.apps.single { it.pkg == "com.miui.gallery" }
        assertEquals(0L, gal.ms)
        assertTrue(gal.unclosed)
    }
}
