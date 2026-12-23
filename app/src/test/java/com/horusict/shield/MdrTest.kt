package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Horus review (Mdr.kt): what may be sent, and only when the person allowed it. The field names and values are the
 * ones horusict.com's functions/api/mdr accepts (cleanSummary, cleanGuard, cleanNetwork); the server refuses others.
 */
class MdrTest {
    private fun result(verdict: String, findings: List<Finding>) = ScanResult(
        atMillis = 0L, score = 64, grade = "", verdict = verdict, headline = "", findings = findings, checks = emptyList(),
        changes = emptyList(), verified = emptyList(), exposure = emptyList(), appCount = 4321, userAppCount = 87,
        intelDate = "2026-12-12", deep = true, iocCount = 0,
    )
    private val spy = Finding("sideload-notif", Sev.HIGH, "App from outside the store reads notifications", "", "", pkg = "com.example.fakepay")
    private val patch = Finding("android-patch", Sev.MED, "Security update is old", "", "")
    private val badPkg = Finding("Weird Key!", Sev.LOW, "x", "", "", pkg = "not a package; rm -rf /")

    @Test fun nothingIsSentWithoutJoiningAndTheSwitchOn() {
        val all = Mdr.Consent(summary = true, guard = true, network = true)
        val none = Mdr.Consent(summary = false, guard = false, network = false)
        for (k in Mdr.Kind.values()) {
            assertFalse("not joined: $k", Mdr.maysend(k, joined = false, c = all))
            assertFalse("switch off: $k", Mdr.maysend(k, joined = true, c = none))
            assertTrue("joined and on: $k", Mdr.maysend(k, joined = true, c = all))
        }
        val onlyNet = Mdr.Consent(summary = false, guard = false, network = true)
        assertFalse(Mdr.maysend(Mdr.Kind.SUMMARY, joined = true, c = onlyNet))
        assertFalse(Mdr.maysend(Mdr.Kind.GUARD, joined = true, c = onlyNet))
        assertTrue(Mdr.maysend(Mdr.Kind.NETWORK, joined = true, c = onlyNet))
    }

    /** The published privacy policy says every switch is off until the person turns it on. */
    @Test fun theConsentScreenOpensWithEverythingOff() {
        assertFalse(Mdr.START.any)
        val screen = java.io.File("src/main/java/com/horusict/shield/ui/Review.kt").readText()
        for (k in listOf("summary", "guard", "network"))
            assertTrue("the $k switch must open as Mdr.START says", screen.contains("var $k by rememberSaveable { mutableStateOf(Mdr.START.$k) }"))
    }

    @Test fun switchesStartOffAndAGarbledSettingMeansOff() {
        assertEquals(Mdr.Consent(false, false, false), Mdr.parseConsent(null))
        assertEquals(Mdr.Consent(false, false, false), Mdr.parseConsent("not json"))
        assertEquals(Mdr.Consent(false, false, false), Mdr.parseConsent("""{"summary":"yes","guard":1}"""))
        assertEquals(Mdr.Consent(true, false, true), Mdr.parseConsent("""{"summary":true,"network":true}"""))
    }

    @Test fun summaryHoldsOnlyTheNamedFields() {
        val o = Mdr.summary(result("clean", listOf(patch, spy, badPkg)), "2026-11-01", "14", 34, "Samsung A54", null)
        assertEquals(setOf("kind", "verdict", "score", "patch", "android", "model", "app", "integrity", "findings"), o.keys().asSequence().toSet())
        assertEquals("clear", o.getString("verdict"))
        assertEquals(14, o.getInt("android"))
        assertEquals("unknown", o.getString("integrity"))
        val f = o.getJSONArray("findings")
        assertEquals(3, f.length())
        // most serious first; only a flagged app carries a package name
        assertEquals("sideload-notif", f.getJSONObject(0).getString("id"))
        assertEquals("com.example.fakepay", f.getJSONObject(0).getString("pkg"))
        for (i in 0 until f.length()) assertEquals(setOf("id", "sev", "title", "pkg").containsAll(f.getJSONObject(i).keys().asSequence().toSet()), true)
        assertFalse("no package for a finding about the system", f.getJSONObject(1).has("pkg"))
        assertFalse("a package name that is not one is dropped", f.getJSONObject(2).has("pkg"))
        assertTrue(Regex("^[a-z0-9_.-]{1,40}$").matches(f.getJSONObject(2).getString("id")))
        assertFalse("the app count is never sent", o.toString().contains("4321"))
    }

    @Test fun valuesAreTheOnesTheServerAccepts() {
        for (v in listOf("compromised", "suspicious", "exposed", "clean", "anything")) assertTrue(Mdr.wireVerdict(v) in setOf("compromised", "suspicious", "exposed", "clear"))
        assertEquals("", Mdr.summary(result("clean", emptyList()), "last week", "14", 34, "", null).getString("patch"))
        assertEquals(10, Mdr.androidMajor("", 29)); assertEquals(15, Mdr.androidMajor("15", 35)); assertEquals(8, Mdr.androidMajor("x", 26))
        assertEquals("ok", Mdr.integrityOf(Attest.Result(Attest.Status.HARDWARE, Attest.Boot.VERIFIED, locked = true)))
        assertEquals("unlocked", Mdr.integrityOf(Attest.Result(Attest.Status.HARDWARE, Attest.Boot.UNVERIFIED, locked = false)))
        assertEquals("untrusted", Mdr.integrityOf(Attest.Result(Attest.Status.REVOKED)))
        assertEquals("unknown", Mdr.integrityOf(Attest.Result(Attest.Status.UNSUPPORTED)))
    }

    @Test fun onlyAlertsAreSentAndOnlyTheirNames() {
        assertNull("written down, not an alert", Mdr.event(GuardRules.Event(GuardRules.Kind.CAMERA, 1L, alert = false, pkgs = listOf("com.a.b"))))
        assertNull("not a type the consent screen names", Mdr.event(GuardRules.Event(GuardRules.Kind.UPLOAD, 1L, alert = true, pkgs = listOf("com.a.b"), detail = "40 MB")))
        for (kind in listOf(GuardRules.Kind.CALL_BANK, GuardRules.Kind.REMOTE, GuardRules.Kind.CHAIN))
            assertNull("Horus Pause says which bank app was open during a call: never sent", Mdr.event(GuardRules.Event(kind, 1L, alert = true, pkgs = listOf("com.egyptianbanks.instapay"))))
        val (k, cam) = Mdr.event(GuardRules.Event(GuardRules.Kind.CAMERA, 1L, alert = true, pkgs = listOf("uid 10123", "com.spy.cam")))!!
        assertEquals(Mdr.Kind.GUARD, k)
        assertEquals(setOf("kind", "what", "pkg", "screenOff"), cam.keys().asSequence().toSet())
        assertEquals("camera", cam.getString("what")); assertEquals("com.spy.cam", cam.getString("pkg")); assertTrue(cam.getBoolean("screenOff"))
        val (nk, net) = Mdr.event(GuardRules.Event(GuardRules.Kind.NET, 1L, alert = true, pkgs = listOf("com.example.fakepay"), detail = "C2.Spy-Example.net (stalkerware)"))!!
        assertEquals(Mdr.Kind.NETWORK, nk)
        assertEquals("c2.spy-example.net", net.getString("host")); assertEquals("stalkerware", net.getString("list"))
        assertNull("not a host name", Mdr.event(GuardRules.Event(GuardRules.Kind.NET, 1L, alert = true, detail = "http://x (y)")))
    }

    @Test fun joiningSendsTheChoicesAndAnInviteOnlyIfTyped() {
        val c = Mdr.Consent(summary = true, guard = false, network = false)
        val plain = Mdr.joinBody(c, null, "eg")
        assertEquals(setOf("consent", "text", "app", "lang"), plain.keys().asSequence().toSet())
        assertFalse(plain.getJSONObject("consent").getBoolean("guard"))
        assertFalse("blank", Mdr.joinBody(c, "  ", "eg").has("invite"))
        assertFalse("not a code", Mdr.joinBody(c, "hello world", "eg").has("invite"))
        assertEquals("ABCD2345", Mdr.joinBody(c, " abcd2345 ", "eg").getString("invite"))
    }

    @Test fun joiningAddsTheChipCertificateOnlyForAValidChallengeAndChain() {
        val c = Mdr.Consent(summary = true, guard = false, network = false)
        val ch = "ab".repeat(32)
        val j = Mdr.joinBody(c, null, "eg", ch, listOf("MIIB", "MIIC")).getJSONObject("attest")
        assertEquals(ch, j.getString("challenge")); assertEquals(2, j.getJSONArray("chain").length())
        assertFalse("no chain", Mdr.joinBody(c, null, "eg", ch, null).has("attest"))
        assertFalse("one certificate is not a chain", Mdr.joinBody(c, null, "eg", ch, listOf("MIIB")).has("attest"))
        assertFalse("not a challenge from the server", Mdr.joinBody(c, null, "eg", "x\"}", listOf("MIIB", "MIIC")).has("attest"))
        assertFalse("upper case or short", Mdr.joinBody(c, null, "eg", "AB".repeat(32), listOf("MIIB", "MIIC")).has("attest"))
        assertEquals(listOf(0xab.toByte(), 0x01.toByte()), Mdr.hexBytes("ab01").toList())
        // nothing else rides along with the certificate
        assertEquals(setOf("consent", "text", "app", "lang", "attest"), Mdr.joinBody(c, null, "eg", ch, listOf("MIIB", "MIIC")).keys().asSequence().toSet())
    }

    @Test fun onlyEverTalksToHorusOverHttps() {
        assertEquals("https://horusict.com/api/mdr/", Mdr.BASE)
        assertEquals("v2", Mdr.TEXT)
    }
}
