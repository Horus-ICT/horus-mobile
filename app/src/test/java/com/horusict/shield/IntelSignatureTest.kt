package com.horusict.shield

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey

/**
 * The threat-intel pack is trusted only if its RSA-SHA256 signature checks out (CLAUDE.md hard rule 3).
 * These tests use keys made here, never the real signing key.
 */
class IntelSignatureTest {
    private val pack = """{"v":1,"phishing":"bloom","stalkerware":["com.example.spy"]}""".toByteArray()

    private fun keys(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    private fun sign(kp: KeyPair, data: ByteArray, alg: String = "SHA256withRSA"): ByteArray =
        Signature.getInstance(alg).run { initSign(kp.private); update(data); sign() }

    private fun check(kp: KeyPair, data: ByteArray, sig: ByteArray): Boolean {
        val pub = kp.public as RSAPublicKey
        return Intel.verifyWith(pub.modulus, pub.publicExponent, data, sig)
    }

    @Test fun acceptsAGoodSignature() {
        val kp = keys()
        assertTrue("a pack signed with the matching key must be accepted", check(kp, pack, sign(kp, pack)))
    }

    @Test fun rejectsAChangedPack() {
        val kp = keys()
        val sig = sign(kp, pack)
        val changed = pack.copyOf().also { it[10] = (it[10] + 1).toByte() }
        assertFalse("one changed byte must fail the check", check(kp, changed, sig))
        assertFalse("an added byte must fail the check", check(kp, pack + byteArrayOf(0x20), sig))
    }

    @Test fun rejectsAnotherKey() {
        val ours = keys(); val theirs = keys()
        assertFalse("a pack signed with someone else's key must be refused", check(ours, pack, sign(theirs, pack)))
    }

    @Test fun rejectsAWeakerAlgorithm() {
        val kp = keys()
        assertFalse("SHA-1 signatures must not pass as SHA-256", check(kp, pack, sign(kp, pack, "SHA1withRSA")))
    }

    @Test fun rejectsBrokenSignaturesWithoutThrowing() {
        val kp = keys()
        assertFalse(check(kp, pack, ByteArray(0)))
        assertFalse(check(kp, pack, ByteArray(256) { 7 }))
        assertFalse(check(kp, pack, "not a signature".toByteArray()))
        assertFalse("a broken key must fail closed", Intel.verifyWith(BigInteger.ONE, BigInteger.ONE, pack, sign(kp, pack)))
    }
}
