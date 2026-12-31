package com.horusict.shield

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** An app signed with a key used for malware is pointed out although its file is on no list; keys honest apps share never count. */
class SignerIdTest {
    // Android's public "testkey" (AOSP build/target/product/security/testkey.x509.pem): a real certificate with a known serial and dates
    private val testkey = CertificateFactory.getInstance("X.509").generateCertificate(
        ByteArrayInputStream(javaClass.getResourceAsStream("/aosp-testkey.x509.pem")!!.readBytes())) as X509Certificate

    @Test fun writtenLikeTheThreatPack() = assertEquals("936eacbe07f201df|20080229013346|20350717013346", SignerId.of(testkey))

    @Test fun debugAndOddKeysHaveNoName() {
        val a = testkey.notBefore; val b = testkey.notAfter
        assertEquals("", SignerId.of(java.math.BigInteger.ONE, a, b, "CN=Android Debug,O=Android,C=US"))
        assertEquals("", SignerId.of(java.math.BigInteger.ZERO, a, b, "CN=X"))
        assertEquals("1|20080229013346|20350717013346", SignerId.of(java.math.BigInteger.ONE, a, b, "CN=X"))
    }

    private val maker = "4c1a9b77|20240301101112|20510718101112"
    private val listed = SignerId.parse(JSONArray("""[{"k":"$maker","f":"Hydra","n":7},{"k":"","f":"x","n":9},{"k":"zz","n":9},{"k":"1|20240301101112|20510718101112","n":1}]"""))
    @Test fun brokenLinesAreDropped() = assertEquals(mapOf(maker to BadSigner("Hydra", 7)), listed)

    private val intel = IntelData("2026-12-29T00:00:00Z", "test", emptyList(), emptyMap(), emptyMap(), emptyList(), emptyList(), emptySet(), badSigners = listed)
    private fun file(vararg ids: String) = ApkCheck.judge(ApkCheck.Facts("com.example.calc", "Calculator", "1.0", emptySet(), false, false, false, listOf("1111"), listOf("CN=Dev"), "b".repeat(64), signerIds = ids.toList()), intel)
    @Test fun aNewFileWithAKeyUsedForMalwareIsSuspicious() {
        val r = file(maker)
        assertEquals("suspicious", r.verdict); assertTrue(r.signals.first().text.contains("Hydra"))
        assertEquals("none", file("5d1a9b77|20240301101112|20510718101112").verdict)
        assertEquals("none", file().verdict)
    }

    private fun scan(installer: String?, initiator: String? = installer, id: String = maker): List<String> {
        val a = AppInfo("com.example.calc", "Calculator", "1", installer, 0L, false, true, emptySet(), emptySet(), listOf("1111"), listOf("CN=Dev"), false, null, initiator = initiator, signerIds = listOf(id))
        val d = DeviceData(1_798_000_000_000L, "self", listOf(a), emptySet(), emptySet(), emptySet(), true, 0, false, false, false, 34, "14", "", "", emptyList(), "", "", "", null, null, false, null, emptyList(), null, null)
        return Analyzer.analyze(d, intel).findings.map { it.key }.filter { it.startsWith("malware-signer") }
    }
    @Test fun installedFromOutsideAStore() {
        assertEquals(listOf("malware-signer:com.example.calc"), scan(null))
        assertEquals("over USB, claiming the store", listOf("malware-signer:com.example.calc"), scan("com.android.vending", "com.android.shell"))
        assertEquals("another key", emptyList<String>(), scan(null, id = "5d1a9b77|20240301101112|20510718101112"))
        assertEquals("from the store", emptyList<String>(), scan("com.android.vending"))
    }
}
