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
}
