package com.horusict.shield

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Network watch leaves genuine bank and wallet apps outside its VPN (some refuse to pay while a VPN is on).
 * Whatever goes around it is not watched, so a fake must never be taken for the real one.
 */
class NetWatchBanksTest {
    private val play = "com.android.vending"
    private val vodafone = "com.emeint.android.myservices"
    private fun app(pkg: String = vodafone, installer: String? = play, initiator: String? = play, system: Boolean = false, certs: List<String> = listOf("AA11")) =
        AppInfo(pkg, pkg, "1", installer, 0L, system, true, emptySet(), emptySet(), certs, emptyList(), false, null, initiator = initiator)
    private fun around(a: AppInfo, learnt: Map<String, Set<String>> = emptyMap(), starterIsSystem: Boolean = false) =
        EgApps.genuine(a, "com.horusict.shield", learnt, starterIsSystem)

    @Test fun theRealWalletGoesAround() {
        assertTrue("from Google Play", around(app()))
        assertTrue("the certificate seen before", around(app(), mapOf(vodafone to setOf("AA11"))))
        assertTrue("before Android 11 only the installer is known", around(app(initiator = null)))
        assertTrue("came with the phone", around(app(installer = null, initiator = null, system = true)))
        assertTrue("moved from the old phone", around(app(initiator = "com.sec.android.easyMover"), starterIsSystem = true))
    }

    @Test fun aFakeStaysWatched() {
        assertFalse("an APK file", around(app(installer = null, initiator = null)))
        assertFalse("a file opened by the person", around(app(installer = "com.google.android.packageinstaller", initiator = "com.google.android.packageinstaller"), starterIsSystem = true))
        assertFalse("over USB, claiming the store", around(app(initiator = "com.android.shell"), starterIsSystem = true))
        assertFalse("by a dropper claiming the store", around(app(initiator = "com.dropper")))
        assertFalse("another certificate", around(app(certs = listOf("BB22")), mapOf(vodafone to setOf("AA11"))))
        assertFalse("another certificate, even preinstalled", around(app(system = true, certs = listOf("BB22")), mapOf(vodafone to setOf("AA11"))))
        assertFalse("no readable certificate", around(app(certs = emptyList())))
    }

    @Test fun everyOtherAppStaysWatched() {
        assertFalse("an ordinary store app", around(app(pkg = "com.example.game")))
        assertFalse("named like the wallet", around(app(pkg = "com.emeint.android.myservices.pay")))
        assertFalse("WhatsApp is not a payment app", around(app(pkg = "com.whatsapp")))
    }
}
