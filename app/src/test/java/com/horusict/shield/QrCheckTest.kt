package com.horusict.shield

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The QR check reads codes on the phone and never treats anything but a web address as a link to check.
 * Payloads below are in the formats real codes use (Wi-Fi, tel:, SMSTO:, app links, Egyptian scam links).
 */
class QrCheckTest {
    /** Draws a QR code as phone-photo-like ARGB pixels: [scale] pixels per module, white margin, optionally inverted. */
    private fun render(text: String, scale: Int = 4, inverted: Boolean = false): Triple<IntArray, Int, Int> {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 4))
        val w = m.width * scale; val h = m.height * scale
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val dark = m.get(x / scale, y / scale) != inverted
            px[y * w + x] = if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        return Triple(px, w, h)
    }

    @Test fun readsCodesBackExactly() {
        for (s in listOf("https://www.cibeg.com/", "http://nbe-eg.verify-account.top/login?id=1", "WIFI:T:WPA;S:Home;P:p@ss;;", "مبروك! كسبت جايزة، كلمنا على 01012345678")) {
            val (px, w, h) = render(s)
            assertEquals(s, QrCheck.decode(px, w, h))
        }
    }

    @Test fun readsInvertedCodes() {
        val (px, w, h) = render("https://instapay.eg", inverted = true)
        assertEquals("https://instapay.eg", QrCheck.decode(px, w, h))
    }

    @Test fun noCodeIsNull() {
        val w = 120; val h = 120
        assertNull(QrCheck.decode(IntArray(w * h) { 0xFFFFFFFF.toInt() }, w, h))
        assertNull(QrCheck.decode(IntArray(10), 0, 0))
    }

    @Test fun webAddressesAreLinks() {
        for (s in listOf("https://instapay.eg", "HTTPS://WWW.CIBEG.COM", "nbe-eg.verify-account.top/login", "http://192.0.2.7/pay")) {
            val p = QrCheck.classify(s)
            assertEquals(s, QrCheck.Kind.LINK, p.kind)
            assertTrue(s, p.link != null)
        }
    }

    /** Security: these must never reach the link check or the browser as if they were web pages. */
    @Test fun otherSchemesAreNeverLinks() {
        for (s in listOf("javascript:alert(1)", "intent://scan/#Intent;scheme=zxing;end", "market://details?id=com.example.fakepay",
                "upi://pay?pa=x@bank", "file:///sdcard/a.apk", "data:text/html,<script>x</script>", "content://media/1")) {
            val p = QrCheck.classify(s)
            assertEquals(s, QrCheck.Kind.APP, p.kind)
            assertNull(s, p.link)
        }
    }

    @Test fun wifi() {
        val a = QrCheck.classify("WIFI:T:WPA;S:Cafe Net;P:secret123;;")
        assertEquals(QrCheck.Kind.WIFI, a.kind); assertEquals("Cafe Net", a.wifiName); assertFalse(a.wifiOpen)
        val b = QrCheck.classify("WIFI:S:Free_WiFi;T:nopass;;")
        assertEquals("Free_WiFi", b.wifiName); assertTrue(b.wifiOpen)
        assertTrue(QrCheck.classify("WIFI:S:NoType;;").wifiOpen)
        assertEquals("a;b", QrCheck.classify("WIFI:T:WPA;S:a\\;b;P:x;;").wifiName)
    }

    @Test fun phoneSmsMailText() {
        assertEquals(QrCheck.Kind.PHONE, QrCheck.classify("tel:+201012345678").kind)
        assertEquals(QrCheck.Kind.SMS, QrCheck.classify("SMSTO:9999:STOP").kind)
        assertEquals(QrCheck.Kind.EMAIL, QrCheck.classify("mailto:support@horusict.com").kind)
        assertEquals(QrCheck.Kind.TEXT, QrCheck.classify("مبروك كسبت جايزة كلمنا").kind)
        assertEquals(QrCheck.Kind.TEXT, QrCheck.classify("localhost:8080").kind)
    }
}
