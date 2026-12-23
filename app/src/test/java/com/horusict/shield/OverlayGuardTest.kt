/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.view.MotionEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayGuardTest {
    private val full = MotionEvent.FLAG_WINDOW_IS_OBSCURED
    private val part = MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED

    @Test fun aCoveredTouchNeverAgreesToSendAnything() {
        for (s in listOf(Screen.REVIEW, Screen.SCAMREPORT)) {
            for (sdk in listOf(26, 28, 29, 35)) assertTrue("$s $sdk", OverlayGuard.refuses(s, full, sdk))
            assertTrue(OverlayGuard.refuses(s, part, 29))
            assertTrue("other flags do not hide it", OverlayGuard.refuses(s, full or 0x800, 30))
        }
    }

    @Test fun anOrdinaryTouchWorks() {
        for (s in Screen.entries) assertFalse("$s", OverlayGuard.refuses(s, 0, 35))
    }

    @Test fun aBlueLightFilterDoesNotLockTheRestOfTheApp() {
        for (s in listOf(Screen.HOME, Screen.LINK, Screen.RESULT, Screen.HELP, Screen.SETTINGS)) assertFalse("$s", OverlayGuard.refuses(s, full or part, 35))
    }
}
