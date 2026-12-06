package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey

/**
 * The phone pack is gzipped and signed over the gzipped bytes, so the signature is checked before anything is
 * unzipped, and unzipping stops at a size limit. These tests use keys made here, never the real signing key.
 */
class PhonePackTest {
    private val json = """{"generatedAt":"2026-12-06T03:17:00Z","stalkerware":[{"name":"Spy","packages":["com.example.spy"]}]}""".toByteArray()

    private fun gzip(b: ByteArray): ByteArray = java.io.ByteArrayOutputStream().also { o -> java.util.zip.GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun keys(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private fun sign(kp: KeyPair, data: ByteArray): ByteArray = Signature.getInstance("SHA256withRSA").run { initSign(kp.private); update(data); sign() }
    private fun check(kp: KeyPair, data: ByteArray, sig: ByteArray): Boolean =
        (kp.public as RSAPublicKey).let { Intel.verifyWith(it.modulus, it.publicExponent, data, sig) }

    @Test fun signatureCoversTheZippedBytes() {
        val kp = keys(); val gz = gzip(json); val sig = sign(kp, gz)
        assertTrue("the signed .gz is accepted", check(kp, gz, sig))
        assertFalse("the same signature does not pass for the unzipped text", check(kp, json, sig))
        val changed = gz.copyOf().also { it[gz.size - 6] = (it[gz.size - 6].toInt() xor 1).toByte() }
        assertFalse("one changed byte in the .gz fails", check(kp, changed, sig))
        assertFalse("another key fails", check(keys(), gz, sig))
    }

    @Test fun unzipsToTheSameText() {
        assertEquals(String(json), String(Intel.gunzip(gzip(json), 40_000_000)))
    }

    @Test fun stopsAtTheSizeLimit() {
        val bomb = gzip(ByteArray(50_000_000))   // 50 MB of zeros, about 50 KB zipped
        assertTrue("the test file is small when zipped", bomb.size < 200_000)
        assertTrue("unzipping past the limit is refused", runCatching { Intel.gunzip(bomb, 40_000_000) }.isFailure)
        assertTrue("a file that is not gzip is refused", runCatching { Intel.gunzip(json, 40_000_000) }.isFailure)
    }
}
