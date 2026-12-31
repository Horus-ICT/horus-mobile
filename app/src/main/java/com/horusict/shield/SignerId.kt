/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** A key known malware is signed with, from the signed pack: how many different files, and of which family. */
data class BadSigner(val family: String, val files: Int)

/**
 * Names the key an app is signed with the way horus-intel does (build_intel.py cert_id): "serial|valid from|valid to". The source of
 * the list publishes these and not the key's fingerprint. The three together are unique for keys people make themselves; the public
 * keys that come with Android's source, and debug keys, are left out on both sides because honest apps use them too.
 */
object SignerId {
    fun of(c: X509Certificate): String =
        of(c.serialNumber, c.notBefore, c.notAfter, c.subjectX500Principal.name + " " + c.issuerX500Principal.name)

    internal fun of(serial: java.math.BigInteger, from: Date, to: Date, who: String): String {
        if (serial.signum() <= 0 || who.contains("Android Debug", ignoreCase = true)) return ""
        val f = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return "${serial.toString(16)}|${f.format(from)}|${f.format(to)}"
    }

    private val SHAPE = Regex("[0-9a-f]{1,40}\\|\\d{14}\\|\\d{14}")

    /** The pack's list; an entry that makes no sense is dropped, so a broken line can never match an app. */
    fun parse(a: org.json.JSONArray?): Map<String, BadSigner> = buildMap {
        for (i in 0 until (a?.length() ?: 0)) {
            val x = a?.optJSONObject(i) ?: continue
            val k = x.optString("k"); val n = x.optInt("n")
            if (SHAPE.matches(k) && n >= 2) put(k, BadSigner(x.optString("f").take(30), n))
        }
    }
}
