/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * Horus Pause: the moments money is usually lost. One event alone is often innocent; the order they come in is not.
 *  - CALL_BANK: a bank or wallet app is open during a call (normal or internet call). The usual "I am from the bank" scam.
 *  - REMOTE: an app that lets someone else see or control the phone is opened during a call.
 *  - CHAIN: an app from outside a store was given Accessibility or notification access, and within half an hour the bank
 *    app is opened. That is how banking malware works, so the warning comes before the password is typed.
 * Pure: the service feeds it facts, tests feed it cases. Nothing here is sent anywhere, Horus review included.
 */
object ChainRules {
    const val WINDOW = 30 * 60_000L

    /** Apps that let another person see or control this phone. Prefixes, because each has several builds. */
    private val remote = listOf("com.anydesk.", "com.teamviewer.", "com.carriez.flutter_hbb", "com.sand.airdroid", "com.sand.airmirror", "com.rsupport.", "com.logmein.rescue", "com.zoho.assist")
    fun isRemote(pkg: String): Boolean = remote.any { pkg == it.trimEnd('.') || pkg.startsWith(it) }

    /**
     * Something came to the front. [bank]: it is an Egyptian bank or wallet app. [trusted]: the person said they know the
     * caller. [remoteApp]: the remote-control app already opened in this call. [recent]: Guard's own events;
     * [outside]: whether an app came from outside a store.
     */
    fun opened(pkg: String, bank: Boolean, at: Long, inCall: Boolean, trusted: Boolean, remoteApp: String?, recent: List<GuardRules.Event>, outside: (String) -> Boolean): GuardRules.Event? {
        if (bank) {
            // knowing the caller says nothing about the app, so it never silences this one
            chain(at, recent, outside)?.let { return GuardRules.Event(GuardRules.Kind.CHAIN, at, alert = true, pkgs = listOf(it, pkg)) }
            if (!inCall || trusted) return null
            return if (remoteApp != null) GuardRules.Event(GuardRules.Kind.REMOTE, at, alert = true, pkgs = listOf(remoteApp, pkg))
            else GuardRules.Event(GuardRules.Kind.CALL_BANK, at, alert = true, pkgs = listOf(pkg))
        }
        if (isRemote(pkg) && inCall && !trusted) return GuardRules.Event(GuardRules.Kind.REMOTE, at, alert = true, pkgs = listOf(pkg))
        return null
    }

    /** The outside-store app that was given risky access in the last half hour, unless it was already reported. */
    private fun chain(at: Long, recent: List<GuardRules.Event>, outside: (String) -> Boolean): String? {
        val near = recent.filter { it.at in (at - WINDOW)..at }
        val told = near.filter { it.kind == GuardRules.Kind.CHAIN }.mapNotNull { it.pkgs.firstOrNull() }.toSet()
        return near.filter { it.kind == GuardRules.Kind.ACCESSIBILITY || it.kind == GuardRules.Kind.NOTIF_ACCESS }
            .flatMap { it.pkgs }.firstOrNull { it !in told && outside(it) }
    }

    /** Warnings about what is happening right now to the person holding the phone: always worded, never neutral. */
    fun live(k: GuardRules.Kind) = k == GuardRules.Kind.CALL_BANK || k == GuardRules.Kind.REMOTE || k == GuardRules.Kind.CHAIN
}
