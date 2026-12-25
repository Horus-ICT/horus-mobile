/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Live protection never counts a watch whose warning cannot reach the person. */
class LiveTest {
    private val all = Live.State(guard = true, pause = true, net = true, notify = true, usage = true)

    @Test fun everythingOn() { assertEquals(3, Live.working(all)); assertFalse(Live.muted(all)) }
    @Test fun blockedNotificationsMeanNothingWorks() { val s = all.copy(notify = false); assertEquals(0, Live.working(s)); assertTrue(Live.muted(s)) }
    @Test fun pauseNeedsUsageAccessAndTheGuard() {
        assertEquals(2, Live.working(all.copy(usage = false)))
        assertEquals(1, Live.working(all.copy(guard = false)))
    }
    @Test fun allOffIsOffNotMuted() = assertFalse(Live.muted(Live.State(false, false, false, notify = false, usage = false)))
}
