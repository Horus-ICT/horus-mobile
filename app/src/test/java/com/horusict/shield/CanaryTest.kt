package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bait file's token, link and the server's answer, in the exact shapes horusict.com's functions use. */
class CanaryTest {
    @Test fun tokenIsWhatTheServerAccepts() {
        val seen = HashSet<String>()
        repeat(200) {
            val t = Canary.newToken()
            assertTrue(t, Regex("^[a-z2-7]{26}$").matches(t)) // functions/c/[token].js and api/canary/[token].js
            seen += t
        }
        assertEquals("random each time", 200, seen.size)
    }

    @Test fun fileCarriesOnlyTheLink() {
        val t = "abcdefghijklmnopqrstuvwx23"
        val c = Canary.content(t)
        assertTrue(c.contains("https://horusict.com/c/$t"))
        assertTrue("does not name Horus Shield in the text", !c.contains("Horus Shield") && !c.contains("bait", ignoreCase = true))
    }

    @Test fun readsTheServersAnswer() {
        assertEquals(Triple(false, "", ""), Canary.parse("""{"ok":true,"opened":false}"""))
        assertEquals(Triple(true, "2026-12-11T01:02:03.000Z", "RU"), Canary.parse("""{"ok":true,"opened":true,"first":"2026-12-11T01:02:03.000Z","last":"x","count":2,"country":"RU"}"""))
        assertNull(Canary.parse("""{"ok":false,"error":"invalid"}"""))
        assertNull(Canary.parse("<html>"))
    }
}
