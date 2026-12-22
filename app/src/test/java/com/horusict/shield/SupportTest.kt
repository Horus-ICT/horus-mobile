package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    @Test fun itIsExposureNotAnAttack() {
        val f = Support.finding("12", "2024-05-01")
        assertFalse(f.ioc); assertEquals("exposed", Verdict.of(listOf(f)))
    }
}
