package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Card-relay malware by what it must declare. The cases follow CERT Polska's NGate analysis (payment service + internet)
 * and the "hold your card to the phone" kind (NFC + internet only). Wallets from a store must never be flagged.
 */
class NfcRulesTest {
    private val net = "android.permission.INTERNET"
    private fun app(pay: Boolean, vararg p: String, system: Boolean = false) = AppInfo("com.x", "X", "1", null, 0L, system, true, emptySet(), p.toSet(), emptyList(), emptyList(), false, null, nfcPay = pay)

    @Test fun paymentServiceFromOutsideAStoreIsARelay() {
        assertEquals(NfcRules.Risk.RELAY, NfcRules.judge(app(true, net, NfcRules.NFC), true, null))
        assertEquals("another app is the default", NfcRules.Risk.RELAY, NfcRules.judge(app(true, net), true, "com.google.android.apps.walletnfcrel"))
        assertEquals("the phone pays with it", NfcRules.Risk.DEFAULT, NfcRules.judge(app(true, net), true, "com.x"))
        assertEquals(NfcRules.Risk.READER, NfcRules.judge(app(false, net, NfcRules.NFC), true, null))
    }

    @Test fun honestAppsAreQuiet() {
        assertNull("a wallet from a store", NfcRules.judge(app(true, net, NfcRules.NFC), false, "com.x"))
        assertNull("the maker's own wallet", NfcRules.judge(app(true, net, system = true), true, "com.x"))
        assertNull("no internet: nothing to relay to", NfcRules.judge(app(false, NfcRules.NFC), true, null))
        assertNull("no NFC", NfcRules.judge(app(false, net), true, null))
    }

    @Test fun howSerious() {
        fun f(r: NfcRules.Risk) = NfcRules.finding(app(true, net), r, "X", "?")
        assertEquals("compromised", Verdict.of(listOf(f(NfcRules.Risk.DEFAULT))))
        assertEquals("suspicious", Verdict.of(listOf(f(NfcRules.Risk.RELAY))))
        assertEquals("reading cards alone proves nothing", "clean", Verdict.of(listOf(f(NfcRules.Risk.READER))))
        assertFalse(f(NfcRules.Risk.READER).ioc)
        for (r in NfcRules.Risk.entries) { val t = listOf("ar", "eg", "en").map { L.lang = it; f(r).title }; L.lang = "en"; assertTrue("$r", t.toSet().size >= 2) }
    }
}
