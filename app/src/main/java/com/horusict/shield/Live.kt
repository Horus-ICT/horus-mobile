/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/** What live protection can honestly claim right now: a watch that cannot reach the person is not counted as working. */
object Live {
    data class State(val guard: Boolean, val pause: Boolean, val net: Boolean, val notify: Boolean, val usage: Boolean)

    /** Watches that are on and able to warn. Every one of them warns by a notification; the pause also needs Usage access. */
    fun working(s: State): Int = if (!s.notify) 0 else listOf(s.guard, s.guard && s.pause && s.usage, s.net).count { it }

    /** Something is on but its warnings are blocked. */
    fun muted(s: State): Boolean = !s.notify && (s.guard || s.net)
}
