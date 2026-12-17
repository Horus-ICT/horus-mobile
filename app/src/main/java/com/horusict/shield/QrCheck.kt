/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer

/**
 * QR check: reads a QR code from a picture the person chose or shared, on the phone, and says what is inside
 * before anything is opened. A web link goes to the link check; words go to the message check; Wi-Fi, phone,
 * SMS and other app links are shown, never opened. Decoding uses ZXing core (Apache-2.0); no camera permission.
 */
object QrCheck {
    enum class Kind { LINK, WIFI, PHONE, SMS, EMAIL, APP, TEXT }

    /** What the code holds. [link] only for LINK; [wifiName] / [wifiOpen] only for WIFI; [scheme] for APP. */
    data class Payload(val kind: Kind, val text: String, val link: String? = null, val wifiName: String? = null, val wifiOpen: Boolean = false, val scheme: String? = null)

    private val hints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8",
    )

    /** Reads a QR code from ARGB pixels. Tries the usual binarizer, then a global one (flat or low-contrast photos). */
    fun decode(pixels: IntArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        val src = RGBLuminanceSource(width, height, pixels)
        for (bin in listOf(HybridBinarizer(src), GlobalHistogramBinarizer(src), HybridBinarizer(src.invert()))) {
            try { return MultiFormatReader().decode(BinaryBitmap(bin), hints).text } catch (e: Exception) { }
        }
        return null
    }

    /** Sorts what a code holds. Only http(s) and plain web addresses count as links; any other scheme is never opened. */
    fun classify(raw: String): Payload {
        val t = raw.trim().take(4000)
        val lower = t.lowercase()
        if (lower.startsWith("wifi:")) {
            fun field(k: String) = Regex("(?:^|;|:)$k:((?:\\\\.|[^;])*)", RegexOption.IGNORE_CASE).find(t.substring(5))?.groupValues?.get(1)?.replace(Regex("\\\\(.)"), "$1")
            val type = field("T")?.uppercase() ?: ""
            return Payload(Kind.WIFI, t, wifiName = field("S") ?: "", wifiOpen = type.isEmpty() || type == "NOPASS")
        }
        if (lower.startsWith("tel:")) return Payload(Kind.PHONE, t.substring(4).trim())
        if (lower.startsWith("smsto:") || lower.startsWith("sms:")) return Payload(Kind.SMS, t.substringAfter(':').trim())
        if (lower.startsWith("mailto:") || lower.startsWith("matmsg:")) return Payload(Kind.EMAIL, t.substringAfter(':').trim())
        val scheme = Regex("^([a-zA-Z][a-zA-Z0-9+.\\-]*):").find(t)?.groupValues?.get(1)?.lowercase()
        if (scheme != null && scheme !in listOf("http", "https") && !t.contains(' ') && !Regex("^[a-zA-Z0-9.\\-]+:\\d").containsMatchIn(t))
            return Payload(Kind.APP, t, scheme = scheme)
        val link = UrlCheck.extract(t)
        // a code that is only an address (what most QR codes are) is a link; an address inside words is still a link,
        // and the words are read by the message check as well
        if (link != null) return Payload(Kind.LINK, t, link = link)
        return Payload(Kind.TEXT, t)
    }
}
