/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The report shows findings under three questions: none may be lost, and none may be placed twice. */
class QuestionsTest {
    private fun f(key: String, ioc: Boolean = false) = Finding(key = key, sev = Sev.HIGH, title = key, why = "", todo = "", ioc = ioc)

    /** Every finding key written in the code, read from the source itself. */
    private fun keysInCode(): Set<String> {
        val dir = listOf("src/main/java/com/horusict/shield", "app/src/main/java/com/horusict/shield").map(::File).first { it.isDirectory }
        return dir.walk().filter { it.extension == "kt" && it.parentFile.name != "ui" }.flatMap { it.readLines() }
            .filter { Regex("""^\s*(return Finding\(|Finding\()?\s*key = .*"[a-z0-9-]+[:"]""").containsMatchIn(it) }
            .flatMap { l -> Regex(""""([a-z][a-z0-9-]+)(?=[:"])""").findAll(l.substringBefore("sev = ")).map { it.groupValues[1] } }.toSet()
    }

    @Test fun everyFindingHasItsQuestion() {
        val keys = keysInCode()
        assertTrue("the source was read: $keys", keys.size > 45 && "stalkerware" in keys && "nfc-relay" in keys && "app-flaw-used" in keys)
        assertEquals("a new finding needs a place in Questions.places", emptySet<String>(), keys - Questions.places.values.flatten().toSet())
    }

    @Test fun noFindingIsPlacedTwice() = Questions.places.values.flatten().let { assertEquals(it.size, it.toSet().size) }

    @Test fun placesThatMatterMost() {
        assertEquals(Question.SPY, Questions.of(f("stalkerware:com.x"))); assertEquals(Question.SPY, Questions.of(f("known-malware:com.x")))
        assertEquals(Question.MONEY, Questions.of(f("fake-finance:com.x"))); assertEquals(Question.MONEY, Questions.of(f("default-sms:com.x")))
        assertEquals(Question.DOORS, Questions.of(f("app-flaw:com.x"))); assertEquals(Question.DOORS, Questions.of(f("no-lock")))
    }

    @Test fun anUnknownKeyIsStillShown() {
        assertEquals(Question.SPY, Questions.of(f("new-thing", ioc = true))); assertEquals(Question.DOORS, Questions.of(f("new-thing")))
    }

    @Test fun oneSignOfCompromiseIsNeverSoftened() {
        assertEquals(CheckState.FAIL, Questions.state(listOf(f("a"), f("b", ioc = true)))); assertEquals(CheckState.WARN, Questions.state(listOf(f("a")))); assertEquals(CheckState.PASS, Questions.state(emptyList()))
    }

    @Test fun oneCauseIsOneDoor() {
        fun n(vararg k: String) = Questions.causes(k.map { f(it) }).size
        assertEquals(1, n("android-patch", "android-kev")); assertEquals(1, n("app-flaw:com.a", "updates-stalled"))
        assertEquals("two apps to update by hand are two steps", 2, n("app-flaw:com.a", "app-flaw:com.b")); assertEquals(3, n("no-lock", "android-kev", "adb-wifi"))
    }

    @Test fun nothingIsLostByGrouping() {
        val all = listOf(f("android-patch"), f("android-kev"), f("no-lock"), f("android-eol", ioc = true))
        assertEquals(all.toSet(), Questions.causes(all).flatten().toSet())
        assertEquals("a sign of compromise is always its own row", 3, Questions.causes(all).size)
    }
}
