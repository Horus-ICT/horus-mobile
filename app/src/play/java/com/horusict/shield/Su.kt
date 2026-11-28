/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/** Google Play build: no root tools. su is never started, so root mode can never turn on. */
object Su {
    fun run(script: String, timeoutMs: Long = 45_000): String? = null
    fun granted(): Boolean = false
}
