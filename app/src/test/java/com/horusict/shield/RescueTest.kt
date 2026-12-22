package com.horusict.shield

import com.horusict.shield.Rescue.Step
import com.horusict.shield.Rescue.What
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The first hour after a scam: the order matters, nothing is promised, and no unchecked phone number is given. */
class RescueTest {
    @After fun back() { L.lang = "en" }

    @Test fun theOrderSavesTheMost() {
        assertEquals(Step.BANK, Rescue.steps(setOf(What.SENT_MONEY)).first())
        assertEquals("whoever is inside the phone must be cut off before the call to the bank", listOf(Step.DISCONNECT, Step.BANK), Rescue.steps(setOf(What.REMOTE)).take(2))
        assertEquals("a threatened person hears this first", Step.NO_PAY, Rescue.steps(setOf(What.THREAT, What.SENT_MONEY)).first())
        val s = Rescue.steps(What.entries.toSet())
        assertTrue("save the scan as evidence before reporting", s.indexOf(Step.EVIDENCE) < s.indexOf(Step.REPORT))
        assertEquals("each step once", s.size, s.toSet().size)
    }

    @Test fun onlyWhatApplies() {
        assertTrue(Rescue.steps(emptySet()).isEmpty())
        assertEquals(listOf(Step.WHATSAPP, Step.EVIDENCE, Step.REPORT), Rescue.steps(setOf(What.WHATSAPP)))
        assertFalse(Step.CARD in Rescue.steps(setOf(What.SENT_MONEY)))
        for (w in What.entries) assertTrue("$w: evidence and report always", Rescue.steps(setOf(w)).containsAll(listOf(Step.EVIDENCE, Step.REPORT)))
    }

    @Test fun promisesNothingAndGivesOnlyTheCheckedNumber() {
        for (l in listOf("ar", "eg", "en")) { L.lang = l
            for (s in Step.entries) for (n in Regex("\\d{3,}").findAll(Rescue.title(s) + Rescue.text(s))) assertEquals("$l $s", "108", n.value)
            assertTrue(Rescue.text(Step.BANK).let { "غير مضمون" in it || "مش مضمون" in it || "not guaranteed" in it })
        }
    }

    @Test fun theNoteHoldsOnlyWhatWasWritten() {
        L.lang = "en"
        val n = Rescue.note(setOf(What.SENT_MONEY), "today 5pm", "3000", "", " called me ")
        assertTrue("Amount: 3000" in n && "Details: called me" in n)
        assertFalse("an empty field leaves no line", "number or account" in n)
    }
}
