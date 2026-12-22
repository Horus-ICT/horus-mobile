package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Horus Pause: warns at the moments money is lost, and stays quiet in everyday use of a bank app. */
class ChainRulesTest {
    private val now = 1_000_000_000L
    private val min = 60_000L
    private val bank = "com.egyptianbanks.instapay"
    private fun ev(k: GuardRules.Kind, at: Long, vararg p: String) = GuardRules.Event(k, at, true, p.toList())
    private fun open(pkg: String, inCall: Boolean = false, trusted: Boolean = false, remote: String? = null, recent: List<GuardRules.Event> = emptyList(), outside: Set<String> = setOf("com.bad")) =
        ChainRules.opened(pkg, pkg == bank, now, inCall, trusted, remote, recent) { it in outside }

    @Test fun everydayUseIsQuiet() {
        assertNull("the bank app with no call", open(bank))
        assertNull("another app during a call", open("com.whatsapp", inCall = true))
        assertNull("AnyDesk with no call: IT people use it", open("com.anydesk.anydeskandroid"))
    }

    @Test fun bankAppDuringACallWarns() {
        val e = open(bank, inCall = true)!!
        assertEquals(GuardRules.Kind.CALL_BANK, e.kind); assertTrue(e.alert); assertEquals(listOf(bank), e.pkgs)
        assertNull("the person knows the caller", open(bank, inCall = true, trusted = true))
    }

    @Test fun remoteControlDuringACallIsTheStrongerWarning() {
        assertEquals(GuardRules.Kind.REMOTE, open("com.anydesk.anydeskandroid", inCall = true)!!.kind)
        assertEquals(GuardRules.Kind.REMOTE, open(bank, inCall = true, remote = "com.anydesk.anydeskandroid")!!.kind)
        assertNull("a son helping his father", open("com.anydesk.anydeskandroid", inCall = true, trusted = true))
        for (p in listOf("com.anydesk.anydeskandroid", "com.teamviewer.quicksupport.market", "com.carriez.flutter_hbb", "com.sand.airdroid")) assertTrue(p, ChainRules.isRemote(p))
        for (p in listOf("com.whatsapp", "us.zoom.videomeetings", "com.anydeskfake", "com.google.android.apps.meetings")) assertFalse(p, ChainRules.isRemote(p))
    }

    @Test fun riskyAccessThenTheBankIsAChain() {
        for (k in listOf(GuardRules.Kind.ACCESSIBILITY, GuardRules.Kind.NOTIF_ACCESS)) {
            val e = open(bank, recent = listOf(ev(k, now - 10 * min, "com.bad")))!!
            assertEquals(GuardRules.Kind.CHAIN, e.kind); assertEquals(listOf("com.bad", bank), e.pkgs)
        }
        val grant = listOf(ev(GuardRules.Kind.ACCESSIBILITY, now - 10 * min, "com.bad"))
        assertEquals("knowing the caller does not clear a bad app", GuardRules.Kind.CHAIN, open(bank, inCall = true, trusted = true, recent = grant)!!.kind)
        assertEquals("the edge of the half hour", GuardRules.Kind.CHAIN, open(bank, recent = listOf(ev(GuardRules.Kind.ACCESSIBILITY, now - 30 * min, "com.bad")))!!.kind)
    }

    @Test fun aChainNeedsEveryLink() {
        assertNull("a password manager from the store", open(bank, recent = listOf(ev(GuardRules.Kind.ACCESSIBILITY, now - 5 * min, "com.good"))))
        assertNull("too long ago", open(bank, recent = listOf(ev(GuardRules.Kind.ACCESSIBILITY, now - 31 * min, "com.bad"))))
        assertNull("installed but given nothing", open(bank, recent = listOf(ev(GuardRules.Kind.SIDELOAD, now - 5 * min, "com.bad"))))
        assertNull("a game, not the bank", open("com.game", recent = listOf(ev(GuardRules.Kind.ACCESSIBILITY, now - 5 * min, "com.bad"))))
        assertNull("already told", open(bank, recent = listOf(ev(GuardRules.Kind.ACCESSIBILITY, now - 9 * min, "com.bad"), ev(GuardRules.Kind.CHAIN, now - 5 * min, "com.bad", bank))))
    }

    @Test fun theseWarningsAreNeverNeutral() {
        val live = GuardRules.Kind.entries.filter { ChainRules.live(it) }
        assertEquals(listOf(GuardRules.Kind.CALL_BANK, GuardRules.Kind.REMOTE, GuardRules.Kind.CHAIN), live)
    }
}
