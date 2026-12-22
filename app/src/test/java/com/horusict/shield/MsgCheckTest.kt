package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shared-message check against labelled messages it was not written from line by line:
 * ASLC-448 (outside, CC BY 4.0, Egyptian + MSA rows) and real-format Egyptian SMS (bank codes, wallet receipts).
 * A legitimate message must never be flagged; scams must be caught at the rates below.
 */
class MsgCheckTest {
    private fun rows(name: String) = javaClass.classLoader!!.getResourceAsStream("msgcheck/$name")!!.bufferedReader(Charsets.UTF_8)
        .readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }

    @Test fun outsideSet() {
        val r = rows("aslc_eg_msa.tsv")
        val scam = r.filter { it[1] == "1" }; val legit = r.filter { it[1] == "0" }
        val missed = scam.filter { MsgCheck.check(it[4]).verdict == "none" }
        val falseAlarms = legit.filter { MsgCheck.check(it[4]).verdict != "none" }
        val caught = 100.0 * (scam.size - missed.size) / scam.size
        println("ASLC-448 Egyptian+MSA: ${scam.size} scam, ${legit.size} legitimate; caught %.1f%%, false alarms ${falseAlarms.size}".format(caught))
        missed.forEach { println("  missed ${it[0]} ${it[2]}") }
        falseAlarms.forEach { println("  FALSE ALARM ${it[0]} ${it[2]} ${MsgCheck.check(it[4]).kinds}") }
        assertEquals("legitimate calls flagged: " + falseAlarms.map { it[0] }, 0, falseAlarms.size)
        assertTrue("caught only %.1f%% of scams".format(caught), caught >= 90.0)
    }

    @Test fun realSmsFormats() {
        for (it in rows("sms_formats.tsv")) {
            val v = MsgCheck.check(it[2]).verdict
            if (it[0] == "1") assertTrue("missed: ${it[1]}", v != "none") else assertEquals("flagged a real ${it[1]} SMS: ${MsgCheck.check(it[2]).kinds}", "none", v)
        }
    }

    /** GhostPairing (Gen Digital, 2025-12): the victim types the scammer's pairing code into WhatsApp. */
    @Test fun whatsappPairing() {
        for (m in listOf("افتح واتساب واكتب الكود ABCD-1234 في الأجهزة المرتبطة علشان تشوف الصورة", "ادخل الكود ده في واتساب علشان تأكد حسابك: 7KQ2-M9XA",
            "Open WhatsApp, go to Linked devices and enter the code 7KQ2M9XA to view the photo", "Enter this code in WhatsApp to confirm: 1234-5678", "امسح كود QR من الأجهزة المرتبطة علشان تستلم الجايزة"))
            assertTrue("missed: $m", "pairing" in MsgCheck.check(m).kinds && MsgCheck.check(m).verdict == "danger")
        for (m in listOf("كود واتساب الخاص بك: 123-456 لا تطلع أحدًا عليه", "WhatsApp code 123-456. Don't share this code with others", "اكتب الكود اللي وصلك على واتساب في التطبيق",
            "اكتب الكود اللي جالك في واتساب في التطبيق التاني", "اكتب الرسالة اللي جاتلك في واتساب وفيها الكود",
            "Enter the code you received in WhatsApp to log in", "امسح الكود QR وكلمنا على واتساب", "راجع الأجهزة المرتبطة في واتساب كل شهر", "متكتبش أي كود في واتساب حد بعتهولك", "ابعتلي على الواتس لما توصل"))
            assertFalse("flagged a normal message: $m", "pairing" in MsgCheck.check(m).kinds)
    }

    @Test fun foundYourPhoto() {
        assertEquals("suspicious", MsgCheck.check("بص لقيت صورتك هنا https://photo-view.click/login").verdict)
        assertEquals("a friend sharing a real album", "none", MsgCheck.check("لقيت صورتك من الفرح https://photos.google.com/share/abc").verdict)
        assertEquals("none", MsgCheck.check("لقيت صورتك من أيام المدرسة هبعتهالك").verdict)
    }

    @Test fun reportedNumber() {
        val r = MsgCheck.check("كلمني على 0100 123 4567 ضروري", setOf("+201001234567"))
        assertTrue(r.kinds.contains("reported"))
        assertEquals("none", MsgCheck.check("كلمني على 01001234567 ضروري", setOf("01009999999")).verdict)
    }

    @Test fun linkIsPassedOn() {
        assertEquals("http://nbe-eg.verify-account.top/login", MsgCheck.check("عرض خاص http://nbe-eg.verify-account.top/login").link)
    }
}
