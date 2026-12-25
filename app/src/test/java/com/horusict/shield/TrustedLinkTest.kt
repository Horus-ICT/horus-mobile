/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** "A well-known site" is the strongest good word the link check has: what it must never be said about. Cases from OpenPhish, 2026-12-25. */
class TrustedLinkTest {
    private val all = Bloom(64, 1, ByteArray(8) { -1 }) // holds every name
    private fun v(u: String, listed: Boolean) = UrlCheck.check(u, IntelData("2026-12-25T00:00:00Z", "test", emptyList(), emptyMap(), emptyMap(), emptyList(), emptyList(), emptySet(),
        phishing = if (listed) all else null, popular = all), online = false).verdict

    @Test fun popularIsTrustedOnlyWhenNoPhishingListHasIt() {
        assertEquals("trusted", v("https://some-famous-site.com/", listed = false))
        assertEquals("unknown", v("https://some-famous-site.com/", listed = true))
    }
    @Test fun copiedRobloxIsNeverTrusted() {
        for (u in listOf("https://www.roblox.ly/users/1/profile", "https://roblox.com.et/users/1/profile", "https://www.roblox.ss/x")) assertEquals(u, "suspicious", v(u, listed = false))
        for (u in listOf("https://www.roblox.com/home", "https://robloxden.com/")) assertEquals(u, "trusted", v(u, listed = false))
    }
    @Test fun pagesAnyoneCanPublishInheritNoFame() {
        for (u in listOf("https://f005.backblazeb2.com/file/a/b.html", "https://x.zapier.app/", "https://74-1-1-1.cprapid.com/a.php", "https://a.b.cpanel.site/x")) assertNotEquals(u, "trusted", v(u, listed = false))
    }
}
