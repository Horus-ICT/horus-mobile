/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * "Is it really mine?": ties a Bluetooth signal to a thing the person can hold, which no list or pattern can do.
 * They hold one thing against the phone (the signal must be strong), put it down and walk away with only the phone.
 * If the signal weakens or stops, the tracker is in that thing. If it stays strong, the tracker is still with them.
 */
object OwnCheck {
    data class Sample(val t: Long, val rssi: Int)
    /** THIS_THING: the tracker is in what was put down. WITH_YOU: it came along. UNSURE: the readings do not settle it. */
    enum class Result { THIS_THING, WITH_YOU, UNSURE }

    /** Against the phone a tracker reads far above this; in a bag a metre away it does not. */
    const val TOUCHING = -55
    /** 20 dB is about a tenfold change in distance in the open. */
    private const val DROP = 20
    private const val SAME = 12
    private const val SETTLE = 15_000L
    private const val GIVE_UP = 40_000L

    private fun median(l: List<Int>) = l.sorted()[l.size / 2]

    /** The signal while held against the phone, once it is steady and strong enough; null: keep holding. */
    fun near(samples: List<Sample>): Int? = samples.takeLast(5).takeIf { it.size == 5 }?.let { median(it.map { s -> s.rssi }) }?.takeIf { it >= TOUCHING }

    /** null: keep walking. [samples] are the readings since [walked], the moment the person said they put it down. */
    fun away(near: Int, samples: List<Sample>, walked: Long, now: Long): Result? {
        val gone = now - walked
        if (gone < SETTLE) return null
        val late = samples.filter { it.t >= walked && now - it.t <= 8_000L }
        if (late.isEmpty()) return Result.THIS_THING
        val m = median(late.map { it.rssi })
        if (m <= near - DROP) return Result.THIS_THING
        if (gone < GIVE_UP) return null
        return if (m > near - SAME) Result.WITH_YOU else Result.UNSURE
    }
}
