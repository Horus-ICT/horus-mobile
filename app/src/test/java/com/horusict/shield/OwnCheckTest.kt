package com.horusict.shield

import com.horusict.shield.OwnCheck.Result
import com.horusict.shield.OwnCheck.Sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Hold one thing to the phone, leave it, walk away: where is the tracker? */
class OwnCheckTest {
    private val t0 = 1_700_000_000_000L
    private fun run(from: Int, to: Int, vararg r: Int) = (from..to).map { Sample(t0 + it * 1000L, r[(it - from) % r.size]) }

    @Test fun holdingIt() {
        assertEquals(-41, OwnCheck.near(run(0, 6, -40, -42, -41, -43, -39)))
        assertNull("too few readings", OwnCheck.near(run(0, 3, -40)))
        assertNull("in a bag a metre away is not against the phone", OwnCheck.near(run(0, 9, -62, -65)))
        assertEquals("one bad reading does not matter", -41, OwnCheck.near(run(0, 4, -40, -41, -90, -41, -40)))
    }

    @Test fun walkingAway() {
        val near = -40
        assertNull("too early to say", OwnCheck.away(near, run(0, 10, -80), t0, t0 + 10_000))
        assertEquals(Result.THIS_THING, OwnCheck.away(near, run(0, 16, -70), t0, t0 + 16_000))
        assertEquals("out of range", Result.THIS_THING, OwnCheck.away(near, run(0, 5, -60), t0, t0 + 20_000))
        assertNull("still strong: give it time", OwnCheck.away(near, run(0, 20, -45), t0, t0 + 20_000))
        assertEquals("it came along", Result.WITH_YOU, OwnCheck.away(near, run(0, 41, -45, -50, -43), t0, t0 + 41_000))
        assertEquals(Result.UNSURE, OwnCheck.away(near, run(0, 41, -55), t0, t0 + 41_000))
    }
}
