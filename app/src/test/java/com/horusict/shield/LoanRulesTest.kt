package com.horusict.shield

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The yardstick is Google Play's Financial Services policy list. A loan app that keeps to it must never be flagged. */
class LoanRulesTest {
    private val p = "android.permission."
    private fun app(label: String, granted: Set<String> = emptySet(), asked: Set<String> = granted, pkg: String = "com.x", system: Boolean = false) =
        AppInfo(pkg, label, "1", null, 0L, system, true, granted, asked, emptyList(), emptyList(), false, null)
    private fun judge(a: AppInfo, outside: Boolean = false, sdk: Int = 34) = LoanRules.judge(a, outside, sdk)

    @After fun back() { L.lang = "en" }

    @Test fun knowsALoanAppByItsName() {
        for (n in listOf("قرض حسن سريع", "القروض الفورية", "قرضى", "سلفة", "سلفتى", "سلفني كاش", "تمويلك", "Fast Loan", "EasyCash Loans", "Cash Advance", "EasyLoan", "FastLoan", "QuickLoan", "LoanApp")) assertTrue(n, LoanRules.isLoan(n, "com.x"))
        assertTrue(LoanRules.isLoan("Kash", "com.fast.loan.eg"))
        for (n in listOf("Download Manager", "كائنات مهددة بالانقراض", "سير السلف الصالح", "Sloane", "Calculator", "انستاباي", "Balloon Pop")) assertFalse(n, LoanRules.isLoan(n, "com.download.app"))
    }

    @Test fun everythingThePolicyBansIsSeen() {
        for (x in listOf("READ_CONTACTS", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "ACCESS_FINE_LOCATION", "READ_PHONE_NUMBERS"))
            assertTrue(x, LoanRules.reach(setOf(p + x), 34).isNotEmpty())
        for (x in listOf("READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE")) {
            assertTrue(x, LoanRules.reach(setOf(p + x), 31).isNotEmpty())
            assertTrue("$x reaches no photos from Android 13", LoanRules.reach(setOf(p + x), 33).isEmpty())
        }
    }

    @Test fun howSerious() {
        val c = setOf(p + "READ_CONTACTS")
        assertEquals(Sev.HIGH, judge(app("سلفة", c), outside = true))
        assertEquals(Sev.MED, judge(app("سلفة", c)))
        assertEquals("asked, not allowed yet", Sev.LOW, judge(app("سلفة", emptySet(), c), outside = true))
        assertEquals("location alone", Sev.LOW, judge(app("سلفة", setOf(p + "ACCESS_FINE_LOCATION"))))
    }

    @Test fun honestAppsAreQuiet() {
        assertNull("a lender that keeps to the policy", judge(app("سلفة", setOf(p + "CAMERA", p + "INTERNET", p + "ACCESS_COARSE_LOCATION"))))
        assertNull("a chat app with contacts", judge(app("WhatsApp", setOf(p + "READ_CONTACTS"))))
        assertNull(judge(app("سلفة", setOf(p + "READ_CONTACTS"), system = true)))
    }

    @Test fun neverCallsALenderAFraudOrUnlicensed() {
        val a = app("سلفة", setOf(p + "READ_CONTACTS"))
        for (l in listOf("ar", "eg", "en")) for (s in listOf(Sev.HIGH, Sev.MED, Sev.LOW)) {
            L.lang = l
            val f = LoanRules.finding(a, s, 34, "سلفة", "?")
            for (w in listOf("fraud", "scam", "نصاب", "نصب", "احتيال")) assertFalse("$l $s $w", (f.title + f.why + f.todo).contains(w, ignoreCase = true))
            assertEquals("only an outside-store app that already reaches them is a sign", s == Sev.HIGH, f.ioc)
        }
    }

    @Test fun lowGrantedLocationSaysTurnOff() {
        L.lang = "en"
        val a = app("EasyLoan", setOf(p + "ACCESS_FINE_LOCATION"))
        assertEquals(Sev.LOW, judge(a))
        val f = LoanRules.finding(a, Sev.LOW, 34, "EasyLoan", "Play")
        assertTrue(f.why.contains("It can now reach:"))
        assertTrue(f.todo.contains("turn them off"))
        assertFalse(f.todo.contains("Do not allow them"))
    }
}
