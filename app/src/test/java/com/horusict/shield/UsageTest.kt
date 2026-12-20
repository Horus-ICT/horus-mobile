/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageTest {
    private val studio = listOf("link", "bank", "whatsapp", "report", "repair", "trackers")

    @Test fun noUseKeepsStudioOrder() {
        assertEquals(studio, Usage.order(studio, emptyMap()))
    }

    @Test fun oneOrTwoOpensDoNotMoveAService() {
        assertEquals(studio, Usage.order(studio, mapOf("trackers" to Usage.MIN - 1)))
    }

    @Test fun usedServicesComeFirstMostUsedFirst() {
        val got = Usage.order(studio, mapOf("trackers" to 5, "repair" to 9, "bank" to 1))
        assertEquals(listOf("repair", "trackers", "link", "bank", "whatsapp", "report"), got)
    }

    @Test fun tiesKeepStudioOrder() {
        val got = Usage.order(studio, mapOf("report" to 4, "whatsapp" to 4))
        assertEquals(listOf("whatsapp", "report", "link", "bank", "repair", "trackers"), got)
    }

    @Test fun aMuchUsedServiceOutsideStudioListReachesHome() {
        val got = Usage.order(studio, mapOf("ask" to 6), listOf("ask", "apk"))
        assertEquals("ask", got.first())
        assertTrue("apk" !in got)
    }

    @Test fun countsRoundTripAndBadInputIsDropped() {
        val c = Usage.bump(Usage.bump(emptyMap(), "link"), "link")
        assertEquals(mapOf("link" to 2), Usage.parse(Usage.encode(c)))
        assertEquals(mapOf("bank" to 3), Usage.parse("bank=3,LINK=2,x=-1,y=abc,=4,zz=99999,bad"))
        assertEquals(emptyMap<String, Int>(), Usage.parse(null))
    }

    @Test fun countsStopAtTheCap() {
        var c = mapOf("link" to 999)
        c = Usage.bump(c, "link")
        assertEquals(999, c["link"])
    }

    @Test fun onlyServiceScreensCount() {
        assertTrue(Screen.HOME !in Usage.byScreen && Screen.SETTINGS !in Usage.byScreen && Screen.RESULT !in Usage.byScreen)
        assertEquals("link", Usage.byScreen[Screen.LINK])
    }
}
