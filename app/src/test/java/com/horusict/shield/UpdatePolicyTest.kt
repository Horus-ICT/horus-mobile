package com.horusict.shield

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Automatic threat-intel updates: daily on Wi-Fi, every 3 days on mobile data (a tap on Update always downloads). */
class UpdatePolicyTest {
    @Test fun wifiUpdatesDaily() {
        assertFalse("a pack from today is not downloaded again", Intel.dueForUpdate(0, metered = false))
        assertTrue("a day-old pack is refreshed on Wi-Fi", Intel.dueForUpdate(1, metered = false))
    }

    @Test fun mobileDataWaitsThreeDays() {
        assertFalse(Intel.dueForUpdate(0, metered = true))
        assertFalse("one day old: wait for Wi-Fi or day 3", Intel.dueForUpdate(1, metered = true))
        assertFalse(Intel.dueForUpdate(2, metered = true))
        assertTrue("three days old: download even on mobile data", Intel.dueForUpdate(3, metered = true))
        assertTrue("an unknown age (99) always downloads", Intel.dueForUpdate(99, metered = true))
    }
}
