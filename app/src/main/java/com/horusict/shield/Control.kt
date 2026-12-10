/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.math.BigInteger
import java.security.SecureRandom
import java.util.Base64

/**
 * What the app owner can change on phones from Horus Studio without a new version (horus-intel control.json):
 *  - off         switch a feature off: its entry points are hidden (for example while a false alarm is fixed)
 *  - minVersion  phones older than this are asked to update; nothing is ever blocked
 *  - rollout     a new update is offered to only part of the phones first
 * The file is trusted only if it carries an RSA-SHA256 signature by the intel key over "horus-control-v1\n" + its
 * bytes (so it can never pass as a threat pack or the other way round), and only if it is not older than the last
 * one accepted. Anything else leaves the app as it was. The phone only downloads; nothing about it is sent.
 */
object Control {
    data class State(val seq: Long, val off: Set<String>, val minVersion: Int, val rolloutAbove: Int?, val rolloutPercent: Int)

    private val DOMAIN = "horus-control-v1\n".toByteArray(Charsets.UTF_8)
    /** The keys of assets/studio/features.json. A file naming anything else is refused whole. */
    internal val FEATURES = setOf("link", "bank", "whatsapp", "report", "repair", "trackers", "help", "ask", "root")

    var state by mutableStateOf<State?>(null); private set

    fun off(feature: String): Boolean = state?.off?.contains(feature) == true

    /** True when Horus Studio asks this version to update. */
    fun updateNeeded(currentCode: Int = BuildConfig.VERSION_CODE): Boolean = currentCode < (state?.minVersion ?: 0)

    /**
     * Whether an update to [code] is offered to this phone now. During a staged rollout, an update newer than
     * rollout.above reaches a phone only if its own random number (0-99, made once on the phone and never sent)
     * is below the percentage. A phone asked to update (minVersion) always gets it.
     */
    fun offers(code: Int, currentCode: Int = BuildConfig.VERSION_CODE, s: State? = state, bucket: Int = bucket()): Boolean {
        if (s == null || s.rolloutAbove == null || code <= s.rolloutAbove) return true
        if (currentCode < s.minVersion) return true
        return bucket < s.rolloutPercent
    }

    /**
     * Checks one control file. Returns null (the file is ignored) unless the signature is good, every field is
     * valid, and seq is not older than [lastSeq]. No Android calls, so unit tests run it with their own keys.
     */
    internal fun parse(data: ByteArray, sigB64: String, modulus: BigInteger, exponent: BigInteger, lastSeq: Long): State? {
        if (data.size > 8192) return null
        val sig = try { Base64.getMimeDecoder().decode(sigB64.trim()) } catch (e: Exception) { return null }
        if (!Intel.verifyWith(modulus, exponent, DOMAIN + data, sig)) return null
        return try {
            val o = JSONObject(String(data, Charsets.UTF_8))
            val seq = o.getLong("seq")
            if (seq < lastSeq) return null
            val a = o.optJSONArray("off")
            val off = if (a == null) emptySet() else (0 until a.length()).map { a.getString(it) }.toSet()
            if (!FEATURES.containsAll(off)) return null
            val mv = o.optInt("minVersion", 0)
            if (mv < 0) return null
            val ro = o.optJSONObject("rollout")
            val above = ro?.getInt("above")
            val pct = ro?.getInt("percent") ?: 100
            if (pct !in 0..100 || (above != null && above < 0)) return null
            State(seq, off, mv, above, pct)
        } catch (e: Exception) { null }
    }

    private fun mine(data: ByteArray, sig: String, lastSeq: Long): State? =
        parse(data, sig, BigInteger(1, Base64.getDecoder().decode(Intel.MODULUS)), BigInteger(1, Base64.getDecoder().decode(Intel.EXPONENT)), lastSeq)

    /** This phone's own number for staged rollouts, 0-99. Made once with SecureRandom; it never leaves the phone. */
    fun bucket(): Int {
        Prefs.str("rolloutBucket")?.toIntOrNull()?.takeIf { it in 0..99 }?.let { return it }
        val b = SecureRandom().nextInt(100)
        Prefs.put("rolloutBucket", b.toString())
        return b
    }

    /** The last accepted file, checked again from storage. */
    fun load() {
        val d = Prefs.str("controlJson") ?: return
        val s = Prefs.str("controlSig") ?: return
        state = mine(d.toByteArray(Charsets.UTF_8), s, 0L)
    }

    /** Downloads the control file at most every 30 minutes. Background thread only; failures keep what the phone has. */
    fun fetch(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - Prefs.long("controlChecked") < 30 * 60_000L) return
        Prefs.putLong("controlChecked", System.currentTimeMillis())
        for (base in Intel.BASES) {
            try {
                val data = Intel.download(base + "control.json", 8192)
                val sig = String(Intel.download(base + "control.sig", 4096), Charsets.UTF_8)
                val s = mine(data, sig, state?.seq ?: 0L) ?: return
                Prefs.put("controlJson", String(data, Charsets.UTF_8)); Prefs.put("controlSig", sig)
                state = s
                return
            } catch (e: Exception) { }
        }
    }
}
