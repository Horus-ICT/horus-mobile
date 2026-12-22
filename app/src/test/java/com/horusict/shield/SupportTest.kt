package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Google's bulletin of 2026-12-01 covers Android 14 and later. */
class SupportTest {
    @Test fun oldVersionsWithoutRecentFixes() {
        assertTrue("Android 13, no patch for a year", Support.ended(33, 365))
        assertTrue("the patch date cannot be read", Support.ended(30, null))
        assertFalse("Android 13 still patched by its maker", Support.ended(33, 40))
        assertFalse("Android 14 late with its update: an update can still come", Support.ended(34, 365))
    }
    /** What the scan passes when Build.VERSION.SECURITY_PATCH is empty or not a date: no age at all. */
    @Test fun anUnreadablePatchDateStillGetsThePlan() {
        for (raw in listOf("", "  ", "unknown", "2024-13-99")) {
            val date = try { java.time.LocalDate.parse(raw) } catch (e: Exception) { null }
            assertNull("not a date: '$raw'", date)
            val f = Support.judge(33, "13", null, raw)
            assertEquals("'$raw'", "android-eol", f?.key)
            assertTrue("never an empty line in the evidence", f!!.evidence.none { it.trimEnd().endsWith(":") })
        }
        assertNull("Android 14 can still be updated", Support.judge(34, "14", null, ""))
        assertNull("Android 13 patched last month", Support.judge(33, "13", 30, "2026-11-01"))
    }

    @Test fun itIsExposureNotAnAttack() {
        val f = Support.finding("12", "2024-05-01")
        assertFalse(f.ioc); assertEquals("exposed", Verdict.of(listOf(f)))
    }
}
