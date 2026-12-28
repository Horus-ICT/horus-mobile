/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Tells the person's own trackers from an unfamiliar one, from what they say they carry and from where each was heard.
 *
 * The rule that must not be weakened: being with the person all the time never makes a tracker trusted by itself.
 * A planted tracker goes everywhere with its victim, exactly like their own keys. The pattern may only ask
 * "is this yours?"; only the person's answer, for that one device, quiets the warning.
 */
object MyTrackers {
    enum class Own { APPLE_TAG, APPLE_DEVICE, AIRPODS, SAMSUNG, TILE, GOOGLE }
    /** WITH_YOU: heard at places far apart. STAYED: heard at one place only, although a search far from it was done. */
    enum class Pattern { UNKNOWN, STAYED, WITH_YOU }

    private const val OWNED = "myTrackers"
    private const val MARKS = "myTrackerMarks"
    private const val DAY = 24 * 3600_000L

    /** What the person said they carry; null until they answer, empty when they said none. */
    var owned by mutableStateOf<Set<Own>?>(null)
        private set
    /** Bluetooth address to the time the person said "this is mine". */
    var marks by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    fun load() {
        owned = parseOwned(Prefs.str(OWNED))
        marks = try {
            val o = org.json.JSONObject(Prefs.str(MARKS) ?: "{}")
            o.keys().asSequence().associateWith { o.getLong(it) }
        } catch (e: Exception) { emptyMap() }
    }

    fun parseOwned(s: String?): Set<Own>? = s?.split(',')?.mapNotNull { n -> Own.entries.firstOrNull { it.name == n } }?.toSet()

    fun answer(what: Set<Own>) { owned = what; Prefs.put(OWNED, what.joinToString(",") { it.name }) }

    fun mark(s: Trackers.Seen, mine: Boolean, now: Long = System.currentTimeMillis()) {
        val kept = marks.filterValues { now - it in 0..(400 * DAY) }
        marks = if (mine) kept + (s.addr to now) else kept - s.addr
        Prefs.put(MARKS, if (marks.isEmpty()) null else org.json.JSONObject(marks).toString())
    }

    /**
     * The person said this very device is theirs. Only its present address counts: joining an old address to a new one
     * is a guess (see [Trackers.pickStitch]), and a guess must not make somebody else's tracker trusted. Trackers change
     * their address at least once a day, so the answer lasts a day; a Tile keeps the same address, so there it stays.
     */
    fun isMine(s: Trackers.Seen, marks: Map<String, Long>, now: Long): Boolean = isMine(s.addr, s.kind, marks, now)
    fun isMine(addr: String, kind: Trackers.Kind, marks: Map<String, Long>, now: Long): Boolean {
        val at = marks[addr] ?: return false
        return kind == Trackers.Kind.TILE || now - at in 0..DAY
    }

    /** Which answer on the list a device belongs to; null when its signal does not say. */
    fun ownOf(kind: Trackers.Kind, apple: Int?): Own? = when (kind) {
        Trackers.Kind.APPLE -> when (apple) { 0 -> Own.APPLE_DEVICE; 1, 2 -> Own.APPLE_TAG; 3 -> Own.AIRPODS; else -> null }
        Trackers.Kind.SAMSUNG -> Own.SAMSUNG
        Trackers.Kind.TILE -> Own.TILE
        Trackers.Kind.GOOGLE -> Own.GOOGLE
        Trackers.Kind.DULT -> null
    }

    /** true: the person has one of this kind; false: they said they do not; null: not answered, or the kind is unclear. */
    fun hasKind(kind: Trackers.Kind, apple: Int?, owned: Set<Own>?): Boolean? {
        if (owned == null) return null
        val o = ownOf(kind, apple)
        if (o != null) return o in owned
        val anyApple = owned.any { it == Own.APPLE_TAG || it == Own.APPLE_DEVICE || it == Own.AIRPODS }
        return if (kind == Trackers.Kind.APPLE && !anyApple) false else null
    }

    /**
     * [spots]: where this device was heard. [searches]: where searches were made, whether or not it was heard.
     * [sameType]: where others of its type were heard. Because trackers change address, one of the same type heard
     * far away may be this one again, so then nothing is said about it staying in one place.
     */
    fun pattern(spots: List<Trackers.Spot>, searches: List<Trackers.Spot>, sameType: List<Trackers.Spot>): Pattern {
        if (Trackers.movesWith(spots)) return Pattern.WITH_YOU
        val home = spots.firstOrNull() ?: return Pattern.UNKNOWN
        fun far(x: Trackers.Spot) = Trackers.metersBetween(x, home) >= Trackers.FAR
        if (spots.any { far(it) } || sameType.any { far(it) }) return Pattern.UNKNOWN
        return if (searches.any { far(it) }) Pattern.STAYED else Pattern.UNKNOWN
    }

    /**
     * Moves the score of [Trackers.score] by what is known about the person. What they own never clears a device that
     * moves with them: it stays at "keep an eye on it" or above until they say this one is theirs.
     */
    fun adjust(score: Int, sep: Boolean?, has: Boolean?, pattern: Pattern, mine: Boolean): Int {
        if (mine) return minOf(score, 10)
        var x = score
        if (has == false) x += 15
        // their kind of tracker, with its owner beside it: most likely their own, but still worth asking about
        if (has == true && sep == false) x = if (pattern == Pattern.WITH_YOU) x.coerceIn(30, 59) else x - 10
        if (pattern == Pattern.STAYED) x -= 10
        // one place is never enough for the highest level because of an answer on a list
        if (has == false && pattern != Pattern.WITH_YOU) x = minOf(x, maxOf(score, 59))
        return x.coerceIn(0, 100)
    }

    fun name(o: Own): String = when (o) {
        Own.APPLE_TAG -> L.t("AirTag أو ملحق Find My", "AirTag أو أي حاجة من Find My", "AirTag or another Find My tag")
        Own.APPLE_DEVICE -> L.t("آيفون أو آيباد أو ماك", "آيفون أو آيباد أو ماك", "iPhone, iPad or Mac")
        Own.AIRPODS -> L.t("سماعات AirPods", "سماعات AirPods", "AirPods")
        Own.SAMSUNG -> "Samsung SmartTag"
        Own.TILE -> "Tile"
        Own.GOOGLE -> L.t("جهاز تتبع من شبكة Google", "تاج من شبكة Google", "A tag on Google's network")
    }
}
