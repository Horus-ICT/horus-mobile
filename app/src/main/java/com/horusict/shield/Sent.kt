/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/** One field for anything a person received: tells a link from a message, so he does not have to. */
object Sent {
    /** [link]: there is an address to check. [words]: there is more than the address, so the words are read too. */
    data class Kind(val link: Boolean, val words: Boolean)

    fun kind(text: String): Kind {
        val t = text.trim()
        val link = UrlCheck.extract(t) ?: return Kind(link = false, words = t.isNotEmpty())
        // a stray word or a quote mark around a link is not a message
        return Kind(link = true, words = t.replace(link, " ").count { it.isLetterOrDigit() } >= 4)
    }
}
