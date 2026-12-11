package com.horusict.shield

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64

/**
 * Key attestation, checked on real certificate chains from real phones (Pixel 1 to Pixel 9a/10, Sony Xperia 10 III),
 * with the results Google's own verifier expects (src/test/resources/attest, from github.com/android/keyattestation,
 * Apache 2.0). The test fails if the chain, root, revocation, challenge or record checks are weakened.
 */
class AttestTest {
    private val base = File(javaClass.classLoader!!.getResource("attest")!!.toURI())
    private fun chain(f: File): List<X509Certificate> =
        CertificateFactory.getInstance("X.509").generateCertificates(f.inputStream()).map { it as X509Certificate }
    /** Some sample files start with a // comment line. */
    private fun json(f: File) = JSONObject(f.readLines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n"))
    // sorted: walkTopDown's order follows the file system, so "the first sample" differed between machines
    private fun samples() = base.walkTopDown().filter { it.extension == "pem" && it.parentFile.name != "invalid" && File(it.path.removeSuffix(".pem") + ".json").exists() }.sortedBy { it.path }.toList()

    /** A real chain that ends at Google's hardware root (marlin/sdk29 ends at the software root and is UNTRUSTED). */
    private fun googleChain() = samples().map { chain(it) }.first { Attest.evaluate(it, emptySet()).status == Attest.Status.HARDWARE }

    @Test fun readsEveryRealChainLikeGooglesVerifier() {
        val files = samples()
        assertTrue("expected the real samples, found ${files.size}", files.size >= 20)
        for (f in files) {
            val want = json(File(f.path.removeSuffix(".pem") + ".json"))
            val r = Attest.evaluate(chain(f), emptySet())
            val name = f.relativeTo(base).path
            // a software-attested key (Google's software root) must never count as the chip's word
            if (want.getString("attestationSecurityLevel") == "SOFTWARE") { assertTrue(name, r.status in setOf(Attest.Status.SOFTWARE, Attest.Status.UNTRUSTED)); continue }
            assertEquals("$name: ${r.reason}", Attest.Status.HARDWARE, r.status)
            assertEquals(name, want.getString("attestationSecurityLevel") == "STRONG_BOX", r.strongBox)
            val hw = want.getJSONObject("hardwareEnforced")
            val rot = hw.optJSONObject("rootOfTrust")
            if (rot != null) {
                assertEquals(name, rot.getBoolean("deviceLocked"), r.locked)
                assertEquals(name, rot.getString("verifiedBootState"), r.boot.name)
            }
            fun n(k: String) = hw.optString(k, "").takeIf { it.isNotEmpty() }?.toInt()
            assertEquals("$name osPatchLevel", n("osPatchLevel"), r.osPatch)
            assertEquals("$name vendorPatchLevel", n("vendorPatchLevel"), r.vendorPatch)
            assertEquals("$name bootPatchLevel", n("bootPatchLevel"), r.bootPatch)
            assertEquals("$name osVersion", n("osVersion"), r.osVersion)
        }
    }

    @Test fun refusesMalformedRecords() {
        for (f in File(base, "invalid").listFiles()!!.filter { it.extension == "pem" }) {
            val r = runCatching { Attest.evaluate(chain(f), emptySet()) }.getOrNull()
            assertNotEquals(f.name, Attest.Status.HARDWARE, r?.status)
        }
    }

    @Test fun revokedCertificateWins() {
        val c = googleChain()
        for (cert in c) assertEquals(Attest.Status.REVOKED, Attest.evaluate(c, setOf(Attest.serialOf(cert))).status)
    }

    @Test fun aValidChainFromAnotherRootIsNotGoogle() {
        // Pixel XL software attestation: every signature is valid, but it ends at Google's *software* root
        assertEquals(Attest.Status.UNTRUSTED, Attest.evaluate(chain(File(base, "marlin/sdk29/TEE_EC_NONE.pem")), emptySet()).status)
    }

    @Test fun refusesAChainNotEndingAtGoogle() {
        val c = googleChain()
        assertEquals(Attest.Status.UNTRUSTED, Attest.evaluate(c.dropLast(1), emptySet()).status)    // root missing
        assertEquals(Attest.Status.UNTRUSTED, Attest.evaluate(listOf(c.first()), emptySet()).status) // leaf alone
        assertEquals(Attest.Status.UNTRUSTED, Attest.evaluate(listOf(c.first()) + c.drop(2), emptySet()).status) // a link removed
    }

    @Test fun refusesAChangedLeaf() {
        val f = samples().first()
        val c = chain(f)
        val der = c.first().encoded.clone()
        der[der.size / 2] = (der[der.size / 2].toInt() xor 1).toByte()
        val bad = runCatching { CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate }.getOrNull() ?: return
        assertEquals(Attest.Status.UNTRUSTED, Attest.evaluate(listOf(bad) + c.drop(1), emptySet()).status)
    }

    @Test fun challengeAndKeyMustBeOurs() {
        val f = samples().first { json(File(it.path.removeSuffix(".pem") + ".json")).getString("attestationSecurityLevel") != "SOFTWARE" && Attest.evaluate(chain(it), emptySet()).status == Attest.Status.HARDWARE }
        val c = chain(f)
        val want = Base64.getDecoder().decode(json(File(f.path.removeSuffix(".pem") + ".json")).getString("attestationChallenge"))
        assertEquals(Attest.Status.HARDWARE, Attest.evaluate(c, emptySet(), want, c.first().publicKey).status)
        assertEquals(Attest.Status.UNTRUSTED, Attest.evaluate(c, emptySet(), want + 1, c.first().publicKey).status)
        assertEquals(Attest.Status.UNTRUSTED, Attest.evaluate(c, emptySet(), want, c[1].publicKey).status)
    }

    @Test fun patchHelpers() {
        assertEquals(202608, Attest.claimedPatch("2026-08-05"))
        assertEquals(null, Attest.claimedPatch("garbage"))
        assertEquals(3, Attest.monthsBetween(202602, 202511))
        assertEquals(0, Attest.monthsBetween(202608, 202608))
    }
}
