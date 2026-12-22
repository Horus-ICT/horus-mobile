package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Check an app before you install it": a known bad file, stalkerware, a fake of an Egyptian bank or wallet app and a
 * modified WhatsApp must always be "danger"; trojan-style powers "suspicious"; an ordinary app "none" (no signs, never "safe").
 */
class ApkCheckTest {
    private val bad = "a".repeat(64)
    private val intel = IntelData("2026-12-17T00:00:00Z", "test", listOf(Stalker("TheTruthSpy", "stalkerware", listOf("com.spy.tracker"), listOf("ABCD1234"))),
        emptyMap(), emptyMap(), emptyList(), emptyList(), emptySet(), malwareHashes = setOf(bad))

    private fun facts(pkg: String = "com.example.calc", label: String = "Calculator", perms: Set<String> = emptySet(), acc: Boolean = false,
                      notif: Boolean = false, admin: Boolean = false, certs: List<String> = listOf("1111"), sha: String = "b".repeat(64)) =
        ApkCheck.Facts(pkg, label, "1.0", perms, acc, notif, admin, certs, listOf("CN=Example"), sha)

    private fun v(f: ApkCheck.Facts, pins: Map<String, Set<String>> = emptyMap()) = ApkCheck.judge(f, intel, pins).verdict

    @Test fun knownBadFile() = assertEquals("danger", v(facts(sha = bad.uppercase())))
    @Test fun stalkerwareByPackageOrCert() {
        assertEquals("danger", v(facts(pkg = "com.spy.tracker")))
        assertEquals("danger", v(facts(certs = listOf("abcd1234"))))
    }
    @Test fun fakeBankByName() {
        val r = ApkCheck.judge(facts(pkg = "com.example.fakepay", label = "انستاباي"), intel)
        assertEquals("danger", r.verdict); assertEquals("InstaPay", r.brand)
        assertEquals("danger", v(facts(label = "Vodafone Kash")))
    }
    @Test fun officialPackageWrongSigner() {
        val pins = mapOf("com.egyptianbanks.instapay" to setOf("AAAA"))
        assertEquals("danger", v(facts(pkg = "com.egyptianbanks.instapay", label = "InstaPay", certs = listOf("BBBB")), pins))
        assertEquals("none", v(facts(pkg = "com.egyptianbanks.instapay", label = "InstaPay", certs = listOf("aaaa")), pins))
    }
    @Test fun whatsapp() {
        assertEquals("danger", v(facts(pkg = "com.gbwhatsapp", label = "GBWhatsApp")))
        assertEquals("suspicious", v(facts(pkg = "com.example.saver", label = "Status Saver for WhatsApp")))
    }
    @Test fun loanAppAskingForContacts() {
        assertEquals("suspicious", v(facts(label = "سلفة فورية", perms = setOf("android.permission.READ_CONTACTS"))))
        assertEquals("a loan app that asks for nothing private", "none", v(facts(label = "سلفة فورية")))
    }
    @Test fun loanAppStorageDependsOnSdk() {
        val f = facts(label = "سلفة فورية", perms = setOf("android.permission.READ_EXTERNAL_STORAGE"))
        assertEquals("suspicious", ApkCheck.judge(f, intel, sdk = 31).verdict)
        assertEquals("none", ApkCheck.judge(f, intel, sdk = 34).verdict)
    }
    @Test fun trojanPowers() {
        assertEquals("suspicious", v(facts(perms = setOf("android.permission.READ_SMS"), acc = true)))
        assertEquals("suspicious", v(facts(perms = setOf("android.permission.SYSTEM_ALERT_WINDOW"), acc = true)))
        assertEquals("suspicious", v(facts(perms = setOf("android.permission.RECEIVE_SMS"), notif = true)))
        assertEquals("suspicious", v(facts(admin = true)))
    }
    @Test fun ordinaryAppHasNoSigns() {
        val r = ApkCheck.judge(facts(perms = setOf("android.permission.CAMERA", "android.permission.INTERNET")), intel)
        assertEquals("none", r.verdict)
        assertTrue(r.signals.all { it.level == "note" })
        assertEquals("none", v(facts(perms = setOf("android.permission.READ_SMS"))))
    }
}
