package com.horusict.shield

import com.horusict.shield.Accounts.Item
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One reminder a month, only after the person has done a review once, and never a claim that Horus read the accounts. */
class AccountsTest {
    private val d = Accounts.DAY
    private val now = 1_800_000_000_000L

    @After fun back() { L.lang = "en" }

    @Test fun remindsOnceAMonth() {
        val old = mapOf(Item.WHATSAPP to now - 31 * d)
        assertTrue(Accounts.due(old, 0L, now, true))
        assertFalse("already reminded this month", Accounts.due(old, now - 10 * d, now, true))
        assertFalse("reviewed recently", Accounts.due(old + (Item.GOOGLE to now - 5 * d), 0L, now, true))
        assertFalse("never reviewed: the first time is their choice", Accounts.due(emptyMap(), 0L, now, true))
        assertFalse("switched off", Accounts.due(old, 0L, now, false))
    }

    @Test fun datesSurviveAndJunkIsDropped() {
        val m = mapOf(Item.WHATSAPP to 5L, Item.FACEBOOK to 9L)
        assertEquals(m, Accounts.parse(Accounts.encode(m)))
        assertEquals(mapOf(Item.GOOGLE to 7L), Accounts.parse("GOOGLE=7,NOPE=3,WHATSAPP,TELEGRAM=x,=,FORWARDING=-1"))
        assertTrue(Accounts.fresh(now - 29 * d, now)); assertFalse(Accounts.fresh(now - 30 * d, now)); assertFalse(Accounts.fresh(null, now))
    }

    @Test fun everyItemIsWordedInEachLanguage() {
        for (l in listOf("ar", "eg", "en")) { L.lang = l; for (i in Item.entries) for (s in listOf(Accounts.title(i), Accounts.look(i), Accounts.fix(i))) assertTrue("$l $i", s.length > 8) }
    }
}
