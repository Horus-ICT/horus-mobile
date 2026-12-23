/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The first-start permissions: only what was ticked is asked for, and only what fits this phone and this build is offered. */
class PermsTest {
    private fun offered(sdk: Int = 34, selfUpdate: Boolean = true, bluetooth: Boolean = true, role: Boolean = true, vpn: Boolean = false) = Perms.offered(sdk, selfUpdate, bluetooth, role, vpn)

    @Test fun nothingIsAskedThatWasNotTicked() {
        assertEquals(emptyList<Need>(), Perms.plan(offered(), emptySet(), emptySet()))
        assertEquals(listOf(Need.USAGE), Perms.plan(offered(), setOf(Need.USAGE), emptySet()))
        assertEquals("already allowed", emptyList<Need>(), Perms.plan(offered(), setOf(Need.USAGE), setOf(Need.USAGE)))
        assertEquals("not offered here", emptyList<Need>(), Perms.plan(offered(vpn = true), setOf(Need.VPN), emptySet()))
    }

    @Test fun quickDialogsComeBeforeSettingsPages() =
        assertEquals(listOf(Need.NOTIFY, Need.RADAR, Need.VPN, Need.LINKS, Need.USAGE, Need.UPDATES), Perms.plan(offered(), Need.entries.toSet(), emptySet()))

    @Test fun theGooglePlayBuildNeverOffersInstallingUpdates() = assertFalse(Need.UPDATES in offered(selfUpdate = false))

    @Test fun thePersonsOwnVpnIsLeftAlone() = assertFalse(Need.VPN in offered(vpn = true))

    @Test fun olderAndSimplerPhones() {
        assertEquals("Android 8: no dialog for notifications, no roles, no network watch", listOf(Need.RADAR, Need.USAGE, Need.UPDATES), offered(sdk = 26))
        assertFalse(Need.RADAR in offered(bluetooth = false)); assertFalse(Need.LINKS in offered(role = false))
    }
}
