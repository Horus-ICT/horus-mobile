package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The four-step verdict is decided only by evidence; weaker findings never raise it, stronger ones always win. */
class VerdictTest {
    private fun f(key: String, sev: Sev, ioc: Boolean = false) = Finding(key, sev, key, "", "", ioc = ioc)

    @Test fun evidenceOfAnAttackIsCompromised() {
        assertEquals("compromised", Verdict.of(listOf(f("stalkerware:x", Sev.CRIT, ioc = true), f("android-kev", Sev.HIGH))))
        assertEquals("compromised", Verdict.of(listOf(f("boot-failed", Sev.CRIT))))
    }

    @Test fun strongSignsNeedAReview() {
        assertEquals("suspicious", Verdict.of(listOf(f("uploads:x", Sev.HIGH, ioc = true))))
        for (k in Verdict.TAMPER) assertEquals(k, "suspicious", Verdict.of(listOf(f(k, Sev.HIGH), f("android-kev", Sev.HIGH))))
    }

    @Test fun exploitedFlawsAloneAreExposureNotCompromise() {
        assertEquals("exposed", Verdict.of(listOf(f("android-kev", Sev.HIGH), f("screen-lock", Sev.HIGH))))
        assertEquals("exposed", Verdict.of(listOf(f("android-patch", Sev.HIGH))))
        assertEquals("a slightly late update is not exposure", "clean", Verdict.of(listOf(f("android-patch", Sev.LOW))))
    }

    @Test fun settingsProblemsAloneStayClean() {
        assertEquals("clean", Verdict.of(listOf(f("screen-lock", Sev.HIGH), f("dev-options", Sev.MED), f("user-ca", Sev.MED))))
        assertEquals("clean", Verdict.of(emptyList()))
    }

    @Test fun basisNamesWhatDecidedIt() {
        val list = listOf(f("screen-lock", Sev.HIGH), f("android-kev", Sev.MED), f("uploads:a", Sev.MED, ioc = true), f("patch-mismatch", Sev.HIGH))
        assertEquals(listOf("patch-mismatch", "uploads:a"), Verdict.basis(list).map { it.key })
        assertTrue(Verdict.basis(listOf(f("screen-lock", Sev.HIGH))).isEmpty())
        assertEquals(3, Verdict.basis((1..5).map { f("known-malware:$it", Sev.CRIT, ioc = true) }).size)
    }
}
