package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64

/**
 * The control file from Horus Studio can switch features off and steer updates, so it is trusted only with a good
 * signature over "horus-control-v1\n" + its bytes, valid fields, and a seq not older than the last one accepted.
 * Keys are made here, never the real signing key. Files are in the exact format sign_control.py (horus-intel) writes.
 */
class ControlTest {
    private val kp: KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val pub = kp.public as RSAPublicKey
    private val good = """{"issued":"2027-01-15T08:00:00Z","minVersion":170,"note":"x","off":["ask","link"],"rollout":{"above":175,"percent":10},"seq":1800000000}""".toByteArray()

    private fun sign(data: ByteArray, key: KeyPair = kp): String =
        Base64.getEncoder().encodeToString(Signature.getInstance("SHA256withRSA").run { initSign(key.private); update(data); sign() })
    private fun signed(data: ByteArray, key: KeyPair = kp) = sign("horus-control-v1\n".toByteArray() + data, key)
    private fun parse(data: ByteArray, sig: String, last: Long = 0) = Control.parse(data, sig, pub.modulus, pub.publicExponent, last)

    @Test fun acceptsAGoodFile() {
        val s = parse(good, signed(good))
        assertNotNull(s); s!!
        assertEquals(setOf("ask", "link"), s.off)
        assertEquals(170, s.minVersion); assertEquals(175, s.rolloutAbove); assertEquals(10, s.rolloutPercent); assertEquals(1800000000L, s.seq)
    }

    @Test fun refusesWithoutTheDomainPrefix() {
        // signed like a threat pack (bare bytes): must not pass as a control file
        assertNull(parse(good, sign(good)))
    }

    @Test fun refusesAChangedFileOrAnotherKey() {
        val sig = signed(good)
        assertNull(parse(String(good).replace("\"percent\":10", "\"percent\":99").toByteArray(), sig))
        assertNull(parse(good, signed(good, KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair())))
        assertNull(parse(good, ""))
        assertNull(parse(good, "not base64 !!"))
    }

    @Test fun refusesAnOlderFile() {
        assertNull("a replayed older file must be ignored", parse(good, signed(good), last = 1800000001L))
        assertNotNull("the same file again is fine", parse(good, signed(good), last = 1800000000L))
    }

    @Test fun refusesUnknownFeaturesAndBadNumbers() {
        for (bad in listOf(
            """{"seq":1,"off":["scan"]}""", """{"seq":1,"minVersion":-1}""", """{"seq":1,"rollout":{"above":5,"percent":101}}""",
            """{"seq":1,"rollout":{"above":5}}""", """{"off":[]}""", "not json",
        )) assertNull(bad, parse(bad.toByteArray(), signed(bad.toByteArray())))
    }

    @Test fun refusesOversizedFiles() {
        val big = ("""{"seq":1,"note":"""" + "x".repeat(9000) + """"}""").toByteArray()
        assertNull(parse(big, signed(big)))
    }

    @Test fun stagedRolloutOffersByBucket() {
        val s = Control.State(1, emptySet(), 0, 175, 10)
        assertTrue("updates up to rollout.above reach everyone", Control.offers(175, 170, s, bucket = 99))
        assertTrue("a phone in the first 10% gets the new one", Control.offers(176, 175, s, bucket = 9))
        assertFalse("the rest wait", Control.offers(176, 175, s, bucket = 10))
        assertTrue("no control file: offered to everyone", Control.offers(176, 175, null, bucket = 99))
        assertTrue("a phone asked to update always gets it", Control.offers(176, 160, s.copy(minVersion = 170), bucket = 99))
    }
}
