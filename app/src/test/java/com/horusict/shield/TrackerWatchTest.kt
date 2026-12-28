package com.horusict.shield

import com.horusict.shield.Trackers.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the automatic watch warns. Outside reference: AirGuard's 3 hearings, 30 minutes, 400 m (arXiv 2202.11813). */
class TrackerWatchTest {
    private val t0 = 1_700_000_000_000L
    private val min = 60_000L
    private fun at(m: Int, km: Double) = Spot(t0 + m * min, 30.0 + km / 111.2, 31.0)
    private val trip = listOf(at(0, 0.0), at(15, 1.0), at(35, 3.0))
    private val now = t0 + 35 * min
    private fun due(s: List<Spot> = trip, type: String = "APPLE:1", sep: Boolean? = true, mine: Boolean = false, warned: Long? = null) = TrackerWatch.due(s, type, sep, mine, warned, now)

    @Test fun warnsAboutATrackerThatTravelsAlong() {
        assertTrue(due())
        for (t in listOf("SAMSUNG:", "TILE:", "GOOGLE:", "DULT:", "APPLE:2", "APPLE:")) assertTrue(t, due(type = t, sep = null))
    }

    @Test fun belowTheThresholds() {
        assertFalse("two hearings", due(trip.take(2)))
        assertFalse("under half an hour", due(listOf(at(0, 0.0), at(8, 1.0), at(20, 3.0))))
        assertFalse("a neighbour's: never far apart", due(listOf(at(0, 0.0), at(60, 0.1), at(300, 0.0))))
    }

    @Test fun staysQuiet() {
        assertFalse("its owner is beside it", due(sep = false))
        assertFalse("the person confirmed it", due(mine = true))
        assertFalse("AirPods", due(type = "APPLE:3"))
        assertFalse("warned an hour ago", due(warned = now - 60 * min))
        assertTrue("warned yesterday", due(warned = now - 25 * 60 * min))
    }

    @Test fun aLongStayDoesNotPushOutTheJourney() {
        var l = listOf(at(0, 0.0), at(10, 5.0))
        for (i in 1..60) l = Trackers.addSpot(l, at(10 + i * 20, 5.0))
        assertEquals("first place, arrival and latest", 3, l.size)
        assertEquals(0.0, Trackers.metersBetween(l[0], at(0, 0.0)), 1.0)
        assertEquals(t0 + 1210 * min, l.last().t)
    }

    @Test fun learnedDaysAreForgottenAfterTwoWeeks() {
        var d = Trackers.addDays(emptyMap(), setOf("TILE:"), 100)
        d = Trackers.addDays(d, setOf("TILE:", "APPLE:1"), 101)
        d = Trackers.addDays(d, setOf("TILE:"), 101)
        assertEquals(2, d["TILE:"]!!.size)
        d = Trackers.addDays(d, setOf("APPLE:1"), 115)
        assertEquals(mapOf("APPLE:1" to setOf(115L)), d)
    }
}
