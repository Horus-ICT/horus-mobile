/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** No internet is said as no internet: the site is not blamed for it, and the link never becomes "trusted" or "nothing found" by it. */
class OfflineLinkTest {
    private val intel = IntelData("2026-12-17T00:00:00Z", "test", emptyList(), emptyMap(), emptyMap(), emptyList(), emptyList(), emptySet())
    private val dead = "https://no-such-site.invalid/x" // .invalid never resolves (RFC 2606)

    @Test fun offlineIsNotTheSitesFault() {
        assertEquals("offline", UrlCheck.check(dead, intel, connected = { false }).reach)
        assertEquals("unreachable", UrlCheck.check(dead, intel, connected = { true }).reach)
    }
    @Test fun offlineHidesNoDanger() = assertEquals(
        UrlCheck.check("https://nbe-eg.verify-account.invalid/login", intel, connected = { true }).verdict,
        UrlCheck.check("https://nbe-eg.verify-account.invalid/login", intel, connected = { false }).verdict)
    @Test fun offlineIsNotTrusted() = assertNotEquals("trusted", UrlCheck.check(dead, intel, connected = { false }).verdict)
}
