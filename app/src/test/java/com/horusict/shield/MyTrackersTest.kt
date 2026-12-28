package com.horusict.shield

import com.horusict.shield.MyTrackers.Own
import com.horusict.shield.MyTrackers.Pattern
import com.horusict.shield.Trackers.Kind
import com.horusict.shield.Trackers.Seen
import com.horusict.shield.Trackers.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Own trackers against an unfamiliar one. The case that must never break: a tracker that goes everywhere with the
 * person stays a warning until they say that very device is theirs.
 * Frame bytes follow draft-ietf-dult-accessory-protocol (near-owner bit) and Google's Find Hub accessory specification.
 */
class MyTrackersTest {
    private val t0 = 1_700_000_000_000L
    private val min = 60_000L
    private val home = Spot(t0, 30.000, 31.000)
    private val work = Spot(t0 + 60 * min, 30.050, 31.050)
    private fun seen(kind: Kind, apple: Int? = null, sep: Boolean? = null, addr: String = "AA", aka: List<String> = emptyList()) =
        Seen(addr, kind, -60, -58, t0, t0 + 40 * min, 50, apple, 1, -60.0, sep, aka)

    private fun level(s: Seen, owned: Set<Own>?, p: Pattern, mine: Boolean = false): Int {
        val moving = p == Pattern.WITH_YOU
        val base = Trackers.score(s, if (moving) 2 else 1, moving)
        return Trackers.level(MyTrackers.adjust(base, s.sep, MyTrackers.hasKind(s.kind, s.apple, owned), p, mine))
    }

    @Test fun goingEverywhereWithYouIsNeverTrustedByItself() {
        val all = Own.entries.toSet()
        for (k in Kind.entries) for (sep in listOf(true, false, null)) for (o in listOf(null, emptySet(), all))
            assertTrue("$k sep=$sep owned=$o", level(seen(k, if (k == Kind.APPLE) 1 else null, sep), o, Pattern.WITH_YOU) >= 1)
        assertEquals("away from its owner stays the top warning even if you own that kind", 2, level(seen(Kind.APPLE, 1, true), all, Pattern.WITH_YOU))
    }

    @Test fun yourAnswerForOneDeviceQuietsIt() {
        assertEquals(0, level(seen(Kind.APPLE, 1, true), emptySet(), Pattern.WITH_YOU, mine = true))
    }

    @Test fun theAnswerHoldsForThatAddressOnly() {
        val m = mapOf("AA" to t0)
        assertTrue(MyTrackers.isMine(seen(Kind.APPLE, 1), m, t0 + 60 * min))
        assertFalse("another device", MyTrackers.isMine(seen(Kind.APPLE, 1, addr = "BB"), m, t0))
        assertFalse("a guessed link to an old address is not proof", MyTrackers.isMine(seen(Kind.APPLE, 1, addr = "BB", aka = listOf("AA")), m, t0))
        assertFalse("a day later the address belongs to nobody known", MyTrackers.isMine(seen(Kind.APPLE, 1), m, t0 + 25 * 60 * min))
        assertTrue("a Tile keeps its address", MyTrackers.isMine(seen(Kind.TILE), m, t0 + 30 * 24 * 60 * min))
    }

    @Test fun whatYouSaidYouCarry() {
        assertNull("not asked yet", MyTrackers.hasKind(Kind.TILE, null, null))
        assertEquals(true, MyTrackers.hasKind(Kind.APPLE, 1, setOf(Own.APPLE_TAG)))
        assertEquals("AirPods are not an AirTag", false, MyTrackers.hasKind(Kind.APPLE, 1, setOf(Own.AIRPODS)))
        assertNull("Apple device of unknown kind", MyTrackers.hasKind(Kind.APPLE, null, setOf(Own.AIRPODS)))
        assertEquals(false, MyTrackers.hasKind(Kind.APPLE, null, setOf(Own.TILE)))
        assertNull(MyTrackers.hasKind(Kind.DULT, null, emptySet()))
        assertNull(MyTrackers.parseOwned(null))
        assertEquals("answered: none", emptySet<Own>(), MyTrackers.parseOwned(""))
        assertEquals(setOf(Own.TILE, Own.GOOGLE), MyTrackers.parseOwned("TILE,GOOGLE,OLDNAME"))
    }

    @Test fun aListAnswerAloneIsNotAnAlarm() {
        val passing = Seen("AA", Kind.APPLE, -60, -58, t0, t0 + min, 9, 1, 1, -60.0, true)
        val s = MyTrackers.adjust(Trackers.score(passing, 1, false), true, false, Pattern.UNKNOWN, false)
        assertEquals("a stranger's AirTag beside you once", 1, Trackers.level(s))
    }

    @Test fun whereItWasHeard() {
        assertEquals(Pattern.WITH_YOU, MyTrackers.pattern(listOf(home, work), listOf(home, work), emptyList()))
        assertEquals("only ever searched at home: says nothing", Pattern.UNKNOWN, MyTrackers.pattern(listOf(home), listOf(home), emptyList()))
        assertEquals(Pattern.STAYED, MyTrackers.pattern(listOf(home), listOf(home, work), emptyList()))
        assertEquals("one like it at the other place may be the same one with a new address", Pattern.UNKNOWN, MyTrackers.pattern(listOf(home), listOf(home, work), listOf(work)))
        assertEquals(Pattern.UNKNOWN, MyTrackers.pattern(emptyList(), listOf(home, work), emptyList()))
    }

    @Test fun awayFromItsOwner() {
        fun d(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
        assertEquals("near-owner bit set", false, Trackers.openSeparated(Kind.DULT, d(0x01, 0x01, 0x55)))
        assertEquals("near-owner bit clear", true, Trackers.openSeparated(Kind.DULT, d(0x01, 0x00, 0x55)))
        assertEquals("reserved bits do not matter", true, Trackers.openSeparated(Kind.DULT, d(0x02, 0xFE)))
        assertNull(Trackers.openSeparated(Kind.DULT, d(0x01)))
        assertEquals(true, Trackers.openSeparated(Kind.GOOGLE, d(0x41, 0x10)))
        assertNull("0x40 does not say", Trackers.openSeparated(Kind.GOOGLE, d(0x40, 0x10)))
        assertNull(Trackers.openSeparated(Kind.TILE, d(0x01, 0x00)))
    }
}
