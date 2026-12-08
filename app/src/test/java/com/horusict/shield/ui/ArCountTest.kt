package com.horusict.shield.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Arabic counted nouns on Home ("آخر فحص من ساعتين", "تقدر تظبط 3 حاجات"). */
class ArCountTest {
    private fun h(n: Long) = arCount(n, "ساعة", "ساعتين", "ساعات", "ساعة")

    @Test fun oneAndTwoHaveTheirOwnWords() {
        assertEquals("ساعة", h(1))
        assertEquals("ساعتين", h(2))
    }

    @Test fun threeToTenTakeThePlural() {
        assertEquals("3 ساعات", h(3))
        assertEquals("10 ساعات", h(10))
    }

    @Test fun elevenAndUpTakeTheSingular() {
        assertEquals("11 ساعة", h(11))
        assertEquals("23 ساعة", h(23))
    }
}
