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

    /** What "nothing found in the words" is worth. */
    enum class Quiet {
        /** the words were a real message and asked for nothing dangerous */ CLEAR,
        /** there is a link: the words prove nothing, the link's own check decides */ LINK,
        /** only a phone number: there is nothing to read */ NUMBER,
        /** a word or two, or no words at all */ SHORT,
    }

    /** Only [Quiet.CLEAR] may be shown as "no scam signs". A link, a bare number or a stray word never is. */
    fun quiet(text: String): Quiet {
        if (UrlCheck.extract(text.trim()) != null) return Quiet.LINK
        val words = text.split(Regex("\\s+")).count { w -> w.count { it.isLetter() } >= 2 }
        return when {
            words >= 3 -> Quiet.CLEAR
            words == 0 && text.count { it.isDigit() } >= 5 -> Quiet.NUMBER
            else -> Quiet.SHORT
        }
    }
}
