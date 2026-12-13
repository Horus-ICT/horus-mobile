/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PublicKey
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * What the phone's security chip (TEE or StrongBox) says about the phone, not what the system says about itself.
 *
 * Android key attestation: a key made in the chip comes with a certificate chain that ends at Google's attestation
 * root and carries the chip's own record of the boot state (is the bootloader locked, is the system the maker's),
 * and the real security patch level. A modified system can claim anything in Settings; it cannot change this record
 * without the chip's key. So:
 *  - the chain must verify certificate by certificate and end at one of Google's roots (below)
 *  - no certificate may be on Google's revocation list (carried in the signed threat pack)
 *  - the leaf must be the key we just made, with the random challenge we just gave
 *  - only the chip's own list (hardwareEnforced) is trusted, and only if the chip attested (not software)
 * Anything else gives Status.UNTRUSTED: we say we could not confirm, never that something is wrong.
 * Limits, said plainly: a leaked and not yet revoked factory key can sign a false "locked" record on a rooted phone,
 * so "verified" is strong evidence, not proof. A mismatch, on the other hand, is something the chip itself reports.
 * Nothing is sent anywhere: the key is made, read and deleted on the phone.
 */
object Attest {
    enum class Status { HARDWARE, SOFTWARE, UNTRUSTED, REVOKED, UNSUPPORTED }
    enum class Boot { VERIFIED, SELF_SIGNED, UNVERIFIED, FAILED, UNKNOWN }

    data class Result(
        val status: Status,
        val boot: Boot = Boot.UNKNOWN,
        val locked: Boolean? = null,
        /** YYYYMM, from the chip */
        val osPatch: Int? = null,
        /** YYYYMMDD */
        val vendorPatch: Int? = null,
        val bootPatch: Int? = null,
        val strongBox: Boolean = false,
        val osVersion: Int? = null,
        val reason: String = "",
        /** Serial of every certificate in the chain, so the report can check them against the pack's revocation list. */
        val serials: List<String> = emptyList(),
    )

    /** Google's attestation roots (android/keyattestation roots.json, December 2026): the RSA root used since 2016
     *  (all its certificates share one key) and the EC "Key Attestation CA1" root that signs chains from February 2026. */
    internal val ROOTS: List<String> = listOf(
        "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",
    )

    private val rootKeys: List<ByteArray> by lazy { ROOTS.mapNotNull { runCatching { cert(Base64.getDecoder().decode(it)).publicKey.encoded }.getOrNull() } }

    private fun cert(der: ByteArray): X509Certificate =
        CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate

    /** Serial numbers as Google's revocation list writes them: lowercase hex, no leading zeros. */
    internal fun serialOf(c: X509Certificate): String = c.serialNumber.toString(16)

    /**
     * Checks a chain (leaf first). [revoked] are serials from Google's list; [challenge] and [leafKey], when given,
     * must match what was asked for. No Android calls: unit tests run it on real chains from real phones.
     */
    internal fun evaluate(chain: List<X509Certificate>, revoked: Set<String>, challenge: ByteArray? = null, leafKey: PublicKey? = null): Result {
        if (chain.size < 2) return Result(Status.UNTRUSTED, reason = "short chain")
        try {
            for (i in 0 until chain.size - 1) {
                if (chain[i].issuerX500Principal != chain[i + 1].subjectX500Principal) return Result(Status.UNTRUSTED, reason = "names do not chain at $i")
                chain[i].verify(chain[i + 1].publicKey)
            }
            val root = chain.last()
            root.verify(root.publicKey)
            if (rootKeys.none { it.contentEquals(root.publicKey.encoded) }) return Result(Status.UNTRUSTED, reason = "not a Google root")
        } catch (e: Exception) {
            return Result(Status.UNTRUSTED, reason = "signature: ${e.javaClass.simpleName}")
        }
        if (chain.any { serialOf(it) in revoked }) return Result(Status.REVOKED, reason = "revoked certificate in chain")
        val leaf = chain.first()
        if (leafKey != null && !leafKey.encoded.contentEquals(leaf.publicKey.encoded)) return Result(Status.UNTRUSTED, reason = "not our key")
        val ext = leaf.getExtensionValue(OID) ?: return Result(Status.UNTRUSTED, reason = "no attestation record")
        val kd = try { parse(Der.octets(ext)) } catch (e: Exception) { return Result(Status.UNTRUSTED, reason = "unreadable record") }
        if (challenge != null && !challenge.contentEquals(kd.challenge)) return Result(Status.UNTRUSTED, reason = "challenge differs")
        if (kd.securityLevel == 0) return Result(Status.SOFTWARE, reason = "software attestation")
        val hw = kd.hardware
        val rot = hw.rootOfTrust
        return Result(
            Status.HARDWARE,
            boot = rot?.boot ?: Boot.UNKNOWN, locked = rot?.locked,
            osPatch = hw.osPatch, vendorPatch = hw.vendorPatch, bootPatch = hw.bootPatch,
            strongBox = kd.securityLevel == 2, osVersion = hw.osVersion,
            serials = chain.map { serialOf(it) },
        )
    }

    internal const val OID = "1.3.6.1.4.1.11129.2.1.17"

    internal class RootOfTrust(val locked: Boolean, val boot: Boot)
    internal class AuthList(val rootOfTrust: RootOfTrust?, val osVersion: Int?, val osPatch: Int?, val vendorPatch: Int?, val bootPatch: Int?)
    internal class KeyDescription(val version: Int, val securityLevel: Int, val challenge: ByteArray, val software: AuthList, val hardware: AuthList)

    /** KeyDescription ::= SEQUENCE { attestationVersion, attestationSecurityLevel, keyMintVersion, keyMintSecurityLevel,
     *  attestationChallenge, uniqueId, softwareEnforced, hardwareEnforced, ... } (AOSP keystore attestation schema) */
    internal fun parse(der: ByteArray): KeyDescription {
        val top = Der.read(der, 0)
        require(top.tag == 0x10 && top.constructed)
        val f = Der.children(der, top)
        require(f.size >= 8 && f[6].tag == 0x10 && f[7].tag == 0x10)
        return KeyDescription(
            version = Der.int(der, f[0]).toInt(), securityLevel = Der.int(der, f[1]).toInt(),
            challenge = Der.bytes(der, f[4]),
            software = authList(der, f[6]), hardware = authList(der, f[7]),
        )
    }

    private fun authList(der: ByteArray, seq: Der.El): AuthList {
        var rot: RootOfTrust? = null; var osv: Int? = null; var osp: Int? = null; var vp: Int? = null; var bp: Int? = null
        var last = -1
        for (c in Der.children(der, seq)) {
            require(c.cls == 2 && c.constructed) // every entry is context-specific [n] EXPLICIT
            // DER: each tag once, in ascending order; a record that repeats one could show one value to us and another to others
            require(c.tag > last); last = c.tag
            val inner = Der.read(der, c.start)
            when (c.tag) {
                704 -> {
                    val r = Der.children(der, inner)
                    require(r.size >= 3 && r[1].tag == 1 && r[1].len == 1)
                    val lb = der[r[1].start].toInt() and 0xff
                    require(lb == 0 || lb == 0xff) // DER BOOLEAN is exactly 00 or FF
                    val locked = lb == 0xff
                    val state = Der.int(der, r[2]).toInt()
                    rot = RootOfTrust(locked, when (state) { 0 -> Boot.VERIFIED; 1 -> Boot.SELF_SIGNED; 2 -> Boot.UNVERIFIED; 3 -> Boot.FAILED; else -> Boot.UNKNOWN })
                }
                705 -> osv = Der.int(der, inner).toInt()
                706 -> osp = Der.int(der, inner).toInt()
                718 -> vp = Der.int(der, inner).toInt()
                719 -> bp = Der.int(der, inner).toInt()
            }
        }
        return AuthList(rot, osv, osp, vp, bp)
    }

    /** Minimal DER reader: enough for the attestation record (high tag numbers, long lengths). */
    internal object Der {
        class El(val cls: Int, val constructed: Boolean, val tag: Int, val start: Int, val len: Int) { val end get() = start + len }

        fun read(b: ByteArray, at: Int): El {
            var p = at
            val t0 = b[p++].toInt() and 0xff
            val cls = t0 ushr 6
            val cons = t0 and 0x20 != 0
            var tag = t0 and 0x1f
            if (tag == 0x1f) {
                tag = 0
                var n = 0
                do { val x = b[p++].toInt() and 0xff; tag = (tag shl 7) or (x and 0x7f); require(++n <= 4) } while (x and 0x80 != 0)
            }
            var len = b[p++].toInt() and 0xff
            if (len and 0x80 != 0) {
                val n = len and 0x7f
                require(n in 1..4)
                len = 0
                repeat(n) { len = (len shl 8) or (b[p++].toInt() and 0xff) }
            }
            require(len >= 0 && p + len <= b.size)
            return El(cls, cons, tag, p, len)
        }

        fun children(b: ByteArray, e: El): List<El> {
            val out = ArrayList<El>()
            var p = e.start
            while (p < e.end) { val c = read(b, p); out += c; p = c.end }
            require(p == e.end)
            return out
        }

        fun int(b: ByteArray, e: El): BigInteger = BigInteger(b.copyOfRange(e.start, e.end))
        fun bytes(b: ByteArray, e: El): ByteArray = b.copyOfRange(e.start, e.end)
        /** X509Certificate.getExtensionValue wraps the value in one more OCTET STRING. */
        fun octets(b: ByteArray): ByteArray { val e = read(b, 0); require(e.tag == 4); return bytes(b, e) }
    }

    /**
     * Makes a fresh key in the chip with a random challenge, reads its chain, deletes the key. Background thread only.
     * [revoked] comes from the signed threat pack. Returns UNSUPPORTED when the phone cannot attest at all.
     */
    fun check(revoked: Set<String>): Result {
        val alias = "horus_attest"
        return try {
            val challenge = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val kpg = KeyPairGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            kpg.initialize(
                android.security.keystore.KeyGenParameterSpec.Builder(alias, android.security.keystore.KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(android.security.keystore.KeyProperties.DIGEST_SHA256)
                    .setAttestationChallenge(challenge)
                    .build()
            )
            val kp = kpg.generateKeyPair()
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val chain = ks.getCertificateChain(alias)?.map { it as X509Certificate }.orEmpty()
            evaluate(chain, revoked, challenge, kp.public)
        } catch (e: Exception) {
            Result(Status.UNSUPPORTED, reason = e.javaClass.simpleName)
        } finally {
            try { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias) } catch (e: Exception) { }
        }
    }

    /**
     * For joining Horus review: makes a fresh key in the chip with the server's [challenge], returns its certificate
     * chain (leaf first, base64 DER) and deletes the key. The server checks it the same way [evaluate] does
     * (decision 0002). The chain holds no phone number, IMEI or serial: ID attestation is never asked for.
     * Null when the phone cannot attest. Background thread only.
     */
    fun chainFor(challenge: ByteArray): List<String>? {
        val alias = "horus_join"
        return try {
            val kpg = KeyPairGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            kpg.initialize(
                android.security.keystore.KeyGenParameterSpec.Builder(alias, android.security.keystore.KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(android.security.keystore.KeyProperties.DIGEST_SHA256)
                    .setAttestationChallenge(challenge)
                    .build()
            )
            kpg.generateKeyPair()
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            ks.getCertificateChain(alias)?.map { Base64.getEncoder().encodeToString(it.encoded) }?.takeIf { it.size >= 2 }
        } catch (e: Exception) {
            null
        } finally {
            try { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias) } catch (e: Exception) { }
        }
    }

    /** "2026-08-05" -> 202608; null if unreadable. */
    fun claimedPatch(s: String): Int? = Regex("""^(\d{4})-(\d{2})""").find(s)?.let { (it.groupValues[1] + it.groupValues[2]).toIntOrNull() }

    /** Months between two YYYYMM values (a - b). */
    fun monthsBetween(a: Int, b: Int): Int = (a / 100 - b / 100) * 12 + (a % 100 - b % 100)
}
