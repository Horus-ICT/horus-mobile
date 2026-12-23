/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.os.Build
import android.view.MotionEvent

/**
 * Refuses a touch that went through another app's window, on the screens where a touch sends something off the phone
 * (joining Horus review, sending a scam report). A hostile app can cover those switches with a picture of its own and let
 * the finger through, so the person agrees to something they never saw. Android 12 and later refuse most of this by
 * themselves; Horus Shield runs from Android 8.
 *
 * The other screens stay usable, because blue-light filters and chat bubbles are also windows over the app.
 */
object OverlayGuard {
    private val screens = setOf(Screen.REVIEW, Screen.SCAMREPORT)

    /** [flags] are MotionEvent.getFlags(). The "partially covered" flag exists from Android 10 (API 29). */
    fun refuses(screen: Screen, flags: Int, sdk: Int = Build.VERSION.SDK_INT): Boolean {
        if (screen !in screens) return false
        val covered = MotionEvent.FLAG_WINDOW_IS_OBSCURED or (if (sdk >= 29) MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED else 0)
        return flags and covered != 0
    }
}
