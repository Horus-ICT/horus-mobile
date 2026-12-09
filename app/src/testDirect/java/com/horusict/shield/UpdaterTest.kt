package com.horusict.shield

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The self-update checks of the direct build (CLAUDE.md hard rule 3: HTTPS + GitHub host + SHA-256 + same signer).
 * The download itself and Android's signature reading need a phone; these are the decisions around them.
 */
class UpdaterTest {
    private val sha = "3f67b5bf649625fc2df684bdcdb349dee07f332af814c7cc1e4fdfe2dc44b042"
    private val url = "https://github.com/Horus-ICT/horus-mobile-releases/releases/download/apk/HorusShield.apk"
    private fun info(code: Int = 200, u: String = url, s: String = sha) = UpdateInfo(code, "1.0.$code", u, s, "")

    @Test fun onlyHttpsOnGithub() {
        listOf(
            url,
            "https://objects.githubusercontent.com/github-production-release-asset/1/x",
            "https://release-assets.githubusercontent.com/github-production-release-asset/1/x",
            "https://GitHub.com/Horus-ICT/x",
            "https://github.com/medhatsaif010/horus-mobile-releases/releases/download/apk/version.json", // old account, redirects
            "https://raw.githubusercontent.com/Horus-ICT/horus-mobile-releases/main/version.json",
        ).forEach { assertTrue("$it is an allowed update source", Updater.allowedUrl(it)) }
        listOf(
            "http://github.com/Horus-ICT/x",                 // not encrypted
            "https://evilgithub.com/x",                      // only ends with the name
            "https://github.com.evil.example/x",             // github.com as a sub-domain of another site
            "https://github.com@evil.example/x",             // user-info trick: the host is evil.example
            "https://githubusercontent.com.evil.example/x",
            "ftp://github.com/x", "file:///sdcard/HorusShield.apk", "javascript:alert(1)", "", "not a url",
            "https://github.com/someone-else/horus-mobile-releases/releases/download/apk/HorusShield.apk", // another account
            "https://github.com/horus-ict-fake/x",                                                            // look-alike account
            "https://raw.githubusercontent.com/someone-else/x/main/HorusShield.apk",
            "https://github.com/", "https://gist.github.com/Horus-ICT/x",                                     // no owner / other github.com sites
        ).forEach { assertFalse("$it must be refused", Updater.allowedUrl(it)) }
    }

    @Test fun versionJsonRules() {
        assertTrue("a newer build from GitHub with a SHA-256 is offered", Updater.accept(info(), 117))
        assertFalse("the same version is not offered", Updater.accept(info(117), 117))
        assertFalse("an older version is never offered", Updater.accept(info(100), 117))
        assertFalse("http is refused", Updater.accept(info(u = url.replace("https", "http")), 117))
        assertFalse("another host is refused", Updater.accept(info(u = "https://example.com/HorusShield.apk"), 117))
        assertFalse("a short hash is refused", Updater.accept(info(s = sha.drop(1)), 117))
        assertFalse("a 64-character hash that is not hex is refused", Updater.accept(info(s = "z".repeat(64)), 117))
        assertFalse("an empty hash is refused", Updater.accept(info(s = ""), 117))
    }

    @Test fun sameSignerRules() {
        val ours = setOf("aa11"); val rotated = setOf("bb22", "aa11")
        assertTrue(Updater.signersMatch(ours, ours, "com.horusict.shield", "com.horusict.shield"))
        assertTrue("a key history that includes ours is accepted", Updater.signersMatch(ours, rotated, "com.horusict.shield", "com.horusict.shield"))
        assertFalse("another key is refused", Updater.signersMatch(ours, setOf("cc33"), "com.horusict.shield", "com.horusict.shield"))
        assertFalse("an unreadable new APK is refused", Updater.signersMatch(ours, emptySet(), "com.horusict.shield", "com.horusict.shield"))
        assertFalse("unknown own signer is refused", Updater.signersMatch(emptySet(), ours, "com.horusict.shield", "com.horusict.shield"))
        assertFalse("another app is refused", Updater.signersMatch(ours, ours, "com.evil.app", "com.horusict.shield"))
        assertFalse("an APK with no package name is refused", Updater.signersMatch(ours, ours, null, "com.horusict.shield"))
    }
}
