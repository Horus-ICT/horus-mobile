/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * Which services the person opens most, so Home can show those first. Counted on the phone only: the counts live in
 * the app's own preferences ("useCounts"), are never sent anywhere and are not part of any report.
 *
 * A service moves up only after it has been opened [MIN] times, so one curious tap does not shuffle Home; until then,
 * and for ties, the order set in Horus Studio stays.
 */
object Usage {
    internal const val MIN = 3
    private const val CAP = 999
    private const val KEY = "useCounts"

    /** The screens that count as opening a service, and the service id Studio uses for each. */
    internal val byScreen = mapOf(
        Screen.LINK to "link", Screen.BANKAPPS to "bank", Screen.WHATSAPP to "whatsapp", Screen.SCAMREPORT to "report",
        Screen.REPAIR to "repair", Screen.TRACKERS to "trackers", Screen.ASK to "ask", Screen.APK to "apk", Screen.HELP to "help",
    )

    fun counts(): Map<String, Int> = parse(Prefs.str(KEY))

    fun note(s: Screen) {
        val id = byScreen[s] ?: return
        Prefs.put(KEY, encode(bump(counts(), id)))
    }

    internal fun bump(c: Map<String, Int>, id: String): Map<String, Int> = c + (id to minOf(CAP, (c[id] ?: 0) + 1))

    /** "link=4,bank=1". Anything malformed is dropped rather than trusted. */
    internal fun parse(s: String?): Map<String, Int> = s.orEmpty().split(',').mapNotNull { part ->
        val kv = part.split('=')
        val n = kv.getOrNull(1)?.toIntOrNull()
        if (kv.size == 2 && Regex("[a-z]{1,16}").matches(kv[0]) && n != null && n in 0..CAP) kv[0] to n else null
    }.toMap()

    internal fun encode(c: Map<String, Int>): String = c.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }

    /**
     * [base] (Studio's order) re-sorted by use: a service opened at least [MIN] times comes before the rest, most used
     * first; ties and everything below [MIN] keep Studio's order. Services used often but missing from [base] are
     * appended from [extra] in their used order, so a much-used service can reach Home even if Studio did not list it.
     */
    internal fun order(base: List<String>, counts: Map<String, Int>, extra: List<String> = emptyList()): List<String> {
        val all = base + extra.filter { it !in base && (counts[it] ?: 0) >= MIN }
        return all.withIndex()
            .sortedWith(compareBy<IndexedValue<String>>({ -((counts[it.value] ?: 0).takeIf { n -> n >= MIN } ?: 0) }, { it.index }))
            .map { it.value }
    }
}
