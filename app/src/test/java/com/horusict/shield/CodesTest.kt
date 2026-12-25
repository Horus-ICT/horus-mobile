/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import com.horusict.shield.ui.codes
import com.horusict.shield.ui.hoursAr
import org.junit.Assert.assertEquals
import org.junit.Test

/** Dial codes keep their order inside Arabic text, and hours are counted the Arabic way. */
class CodesTest {
    @Test fun codesAreIsolated() = assertEquals("اطلب \u2066*#21#\u2069 ثم \u2066##002#\u2069.", codes("اطلب *#21# ثم ##002#."))
    @Test fun otherTextIsUntouched() = assertEquals("اتصل 108 #مصر", codes("اتصل 108 #مصر"))
    @Test fun hours() = assertEquals(listOf("6 ساعات", "12 ساعة", "24 ساعة"), listOf(6, 12, 24).map { hoursAr(it) })
}
