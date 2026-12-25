/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Test

/** The one field of "Send something to Horus": a link is never read as only words, and the words around it are not skipped. */
class SentTest {
    private fun k(t: String) = Sent.kind(t).let { (if (it.link) "link" else "") + (if (it.words) "words" else "") }

    @Test fun aLinkAlone() {
        for (t in listOf("https://nbe-eg.verify-account.top/login", "  cibeg.com ", "\"https://x.top/a\"", "www.instapay-eg.net")) assertEquals(t, "link", k(t))
    }
    @Test fun aMessageAlone() {
        for (t in listOf("ابعتلي الكود اللي وصلك", "Your account will be closed, send the code", "01012345678")) assertEquals(t, "words", k(t))
    }
    @Test fun aMessageWithALink() {
        for (t in listOf("حسابك هيتقفل ادخل على https://nbe-eg.top/x", "Parcel waiting: egyptpost-pay.top/x pay now")) assertEquals(t, "linkwords", k(t))
    }
    @Test fun nothing() = assertEquals("", k("  "))

    /** "No scam signs" is said about a real message only: never about a link, a number or a stray word. */
    @Test fun reassuranceNeedsARealMessage() {
        for (t in listOf("https://nbe-eg.verify-account.top/login", "حسابك هيتقفل ادخل على https://nbe-eg.top/x", "cibeg.com")) assertEquals(t, Sent.Quiet.LINK, Sent.quiet(t))
        for (t in listOf("01012345678", "+20 101 234 5678", "٠١٠١٢٣٤٥٦٧٨")) assertEquals(t, Sent.Quiet.NUMBER, Sent.quiet(t))
        for (t in listOf("asdf", "اهلا", "؟؟", "123")) assertEquals(t, Sent.Quiet.SHORT, Sent.quiet(t))
        for (t in listOf("تم خصم 350.00 جنيه من بطاقتك", "see you at the club tomorrow")) assertEquals(t, Sent.Quiet.CLEAR, Sent.quiet(t))
    }
}
