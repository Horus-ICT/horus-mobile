package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlCheckTest {
    /**
     * The local-target guard (CLAUDE.md hard rule 3): a link must never make the phone connect to itself,
     * the router or other devices at home. Only address literals and reserved names here, so no DNS is needed.
     */
    @Test fun localTargetsAreRefused() {
        listOf(
            "localhost", "app.localhost", "printer.local", "router.lan", "nas.home.arpa", "db.internal",
            "127.0.0.1", "127.8.8.8", "0.0.0.0", "10.0.0.1", "172.16.5.4", "172.31.255.255", "192.168.1.1",
            "169.254.10.20", "100.64.0.1", "100.127.255.254", "224.0.0.1",
            "::1", "[::1]", "fe80::1", "fc00::1", "fd12:3456::1", "::",
        ).forEach { assertTrue("$it must count as local", UrlCheck.isLocalTarget(it)) }
    }

    @Test fun anUnresolvedNameIsNeverPublic() {
        // ".invalid" never resolves (RFC 2606). If this came back "public", a DNS server that fails the check's
        // lookup and then answers the real request with a home address would get past the guard.
        assertEquals("unresolved", UrlCheck.targetKind("no-such-host.invalid"))
        assertEquals("local", UrlCheck.targetKind("192.168.1.1"))
        assertEquals("public", UrlCheck.targetKind("8.8.8.8"))
    }

    @Test fun publicAddressesAreAllowed() {
        listOf("8.8.8.8", "1.1.1.1", "41.65.200.10", "172.32.0.1", "100.128.0.1", "2001:4860:4860::8888")
            .forEach { assertFalse("$it is public", UrlCheck.isLocalTarget(it)) }
    }

    @Test fun lookAlikeLettersAreUndone() {
        assertEquals("kucoin", UrlCheck.skeleton("kuc0in"))
        assertEquals(1, UrlCheck.distance("instagarm", "instagram"))
        assertEquals(0, UrlCheck.distance("binance", "binance"))
    }

    /** #29: brand names on free hosting. Examples from the phishing pages in the signed pack (2026-12-02). */
    @Test fun freeHostingBrandNames() {
        assertEquals("instagram", UrlCheck.namedBrand("instagram-change-password"))
        assertEquals("xfinity", UrlCheck.namedBrand("xfinityloggingin"))
        assertEquals("kucoin", UrlCheck.namedBrand("kuc0inlgin2"))
        assertEquals("att", UrlCheck.namedBrand("att-mail-com-110087"))
        listOf("john-portfolio", "cairo-guide", "react-docs", "attic-photos", "trevor-portfolio", "pineapple-recipes")
            .forEach { assertNull("$it names no brand", UrlCheck.namedBrand(it)) }
    }

    @Test fun machineMadeNames() {
        listOf("norqumi-nqx-felxora-r2x9dw83", "sp5ct12-ravzari-biz", "866081679388-m9yy99ly5a", "ashy-moss-0bc074f03")
            .forEach { assertTrue("$it looks generated", UrlCheck.generatedName(it)) }
        listOf("john1990", "ahmed-dev2024", "todo-app-v2", "class-of-2026", "project123", "web3-dapp-2")
            .forEach { assertFalse("$it is an ordinary name", UrlCheck.generatedName(it)) }
    }

    /** #32: a big brand at the start of an unrelated address (accounts.binance.login-auth.com). */
    @Test fun brandInSubdomain() {
        assertEquals("binance", UrlCheck.brandInSubdomain("accounts.binance"))
        assertEquals("ledger", UrlCheck.brandInSubdomain("ledger-wn65n34.app"))
        listOf("www", "mail", "shop", "docs.api", "amazonas-tours", "applesauce")
            .forEach { assertNull("$it has no whole-word brand", UrlCheck.brandInSubdomain(it)) }
    }

    @Test fun pageProtectionHintListsWhatIsMissing() {
        assertEquals(listOf("HSTS", "X-Frame-Options", "Content-Security-Policy"), UrlCheck.missingProtections(null, null, null))
        // a bank-like page: HSTS for a year, framing denied, a CSP
        assertEquals(emptyList<String>(), UrlCheck.missingProtections("max-age=31536000; includeSubDomains", "DENY", "default-src 'self'"))
        // CSP frame-ancestors covers framing on its own
        assertEquals(listOf("HSTS"), UrlCheck.missingProtections(null, null, "frame-ancestors 'none'"))
        // max-age=0 turns HSTS off, so it counts as missing; a quoted value still counts
        assertTrue("HSTS" in UrlCheck.missingProtections("max-age=0", "DENY", "default-src 'self'"))
        assertFalse("HSTS" in UrlCheck.missingProtections("max-age=\"600\"", "DENY", "default-src 'self'"))
        assertTrue("HSTS" in UrlCheck.missingProtections("includeSubDomains", "DENY", "x"))
    }
}
