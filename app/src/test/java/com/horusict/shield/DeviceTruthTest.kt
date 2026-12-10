package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The report's use of the security chip and Google's bulletins. Facts used as fixtures: CVE-2024-53104 (Linux UVC,
 * CISA KEV 2025-02-05) is fixed at patch level 2025-02-05 in Google's February 2025 Android bulletin.
 */
class DeviceTruthTest {
    private fun hw(boot: Attest.Boot = Attest.Boot.VERIFIED, locked: Boolean? = true, os: Int? = 202602, serials: List<String> = listOf("a1", "b2")) =
        Attest.Result(Attest.Status.HARDWARE, boot, locked, os, serials = serials)
    private fun keys(a: Attest.Result?, claimed: String = "2026-02-05", revoked: Set<String> = emptySet()) =
        DeviceTruth.attestation(a, claimed, revoked).findings.map { it.key }

    @Test fun genuineLockedPhoneHasNoFindingAndOneConfirmation() {
        val t = DeviceTruth.attestation(hw(), "2026-02-05", emptySet())
        assertTrue(t.findings.isEmpty()); assertEquals(1, t.verified.size)
    }

    @Test fun unlockedOrUnverifiedBootIsHigh() {
        assertEquals(listOf("bootloader-unlocked"), keys(hw(locked = false)))
        assertEquals(listOf("bootloader-unlocked"), keys(hw(boot = Attest.Boot.UNVERIFIED, locked = false)))
        assertEquals(Sev.HIGH, DeviceTruth.attestation(hw(locked = false), "2026-02-05", emptySet()).findings[0].sev)
    }

    @Test fun failedBootIsCritical() {
        val f = DeviceTruth.attestation(hw(boot = Attest.Boot.FAILED), "2026-02-05", emptySet()).findings
        assertEquals("boot-failed", f.single().key); assertEquals(Sev.CRIT, f.single().sev)
    }

    @Test fun customSignedLockedSystemIsNotFlagged() {
        val t = DeviceTruth.attestation(hw(boot = Attest.Boot.SELF_SIGNED), "2026-02-05", emptySet())
        assertTrue(t.findings.isEmpty()); assertEquals(1, t.verified.size)
    }

    @Test fun settingsClaimingANewerPatchThanTheChipIsCaught() {
        assertEquals(listOf("patch-mismatch"), keys(hw(os = 202511), claimed = "2026-02-05"))
        assertTrue("one month apart is normal (vendor vs platform)", keys(hw(os = 202601), claimed = "2026-02-05").isEmpty())
        assertTrue("the chip newer than Settings is not a lie", keys(hw(os = 202605), claimed = "2026-02-05").isEmpty())
    }

    @Test fun revokedChainIsReportedWhateverTheBootState() {
        assertEquals(listOf("attest-revoked"), keys(hw(), revoked = setOf("b2")))
        assertEquals(listOf("attest-revoked"), keys(Attest.Result(Attest.Status.REVOKED)))
    }

    @Test fun unconfirmedChipSaysNothing() {
        for (s in listOf(Attest.Status.SOFTWARE, Attest.Status.UNTRUSTED, Attest.Status.UNSUPPORTED)) {
            val t = DeviceTruth.attestation(Attest.Result(s, Attest.Boot.UNVERIFIED, false, 201801), "2026-02-05", emptySet())
            assertTrue(s.name, t.findings.isEmpty() && t.verified.isEmpty())
        }
        assertTrue(DeviceTruth.attestation(null, "2026-02-05", emptySet()).findings.isEmpty())
    }

    @Test fun effectivePatchTrustsTheChipWhenItIsOlder() {
        val claimed = LocalDate.parse("2026-02-05")
        assertEquals(LocalDate.parse("2025-11-01"), DeviceTruth.effectivePatch(claimed, hw(os = 202511)))
        assertEquals(claimed, DeviceTruth.effectivePatch(claimed, hw(os = 202602)))
        assertEquals(claimed, DeviceTruth.effectivePatch(claimed, Attest.Result(Attest.Status.SOFTWARE, osPatch = 201801)))
        assertEquals(claimed, DeviceTruth.effectivePatch(claimed, null))
    }

    private fun k(cve: String, vendor: String, added: String, spl: String?, pixel: Boolean = false) =
        Kev(cve, LocalDate.parse(added), vendor, "x", spl?.let { LocalDate.parse(it) }, pixel)

    @Test fun exactPatchLevelDecides() {
        val list = listOf(k("CVE-A", "Android", "2025-03-01", "2025-02-05"), k("CVE-B", "Android", "2024-01-01", "2025-06-01"))
        // CVE-B was added to KEV long ago, but its fix is newer than the phone: the old date rule would have missed it
        val m = DeviceTruth.missingKev(list, LocalDate.parse("2025-04-05"), "qcom", "Xiaomi", "x")
        assertEquals(listOf("CVE-B"), m.map { it.kev.cve }); assertTrue(m.single().exact)
        assertTrue("fixed exactly at the phone's level", DeviceTruth.missingKev(list.take(1), LocalDate.parse("2025-02-05"), "", "Xiaomi", "x").isEmpty())
        assertEquals("one day short", 1, DeviceTruth.missingKev(list.take(1), LocalDate.parse("2025-02-01"), "", "Xiaomi", "x").size)
    }

    @Test fun pixelOnlyFixesApplyOnlyToPixels() {
        val list = listOf(k("CVE-P", "Android", "2025-03-01", "2025-05-01", pixel = true))
        assertEquals(1, DeviceTruth.missingKev(list, LocalDate.parse("2025-03-05"), "tensor", "Google", "Pixel 8").size)
        assertTrue(DeviceTruth.missingKev(list, LocalDate.parse("2025-03-05"), "qcom", "Samsung", "SM-A546").isEmpty())
    }

    @Test fun withoutAPatchLevelTheDateRuleStays() {
        val list = listOf(k("CVE-S", "Samsung", "2025-06-10", null))
        assertEquals(1, DeviceTruth.missingKev(list, LocalDate.parse("2025-05-01"), "exynos", "samsung", "SM-S911").single().let { if (!it.exact) 1 else 0 })
        assertTrue("added within a month of the phone's patch: not counted", DeviceTruth.missingKev(list, LocalDate.parse("2025-05-20"), "exynos", "samsung", "x").isEmpty())
        assertTrue("another maker's flaw", DeviceTruth.missingKev(list, LocalDate.parse("2025-01-01"), "qcom", "xiaomi", "x").isEmpty())
    }

    @Test fun missingFixesCountsOnlyNewerPatchLevels() {
        val c = mapOf(LocalDate.parse("2025-01-01") to 10, LocalDate.parse("2025-01-05") to 7, LocalDate.parse("2025-02-01") to 5)
        assertEquals(12, DeviceTruth.missingFixes(c, LocalDate.parse("2025-01-01")))
        assertEquals(0, DeviceTruth.missingFixes(c, LocalDate.parse("2025-02-05")))
    }
}
