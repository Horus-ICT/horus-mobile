package com.horusict.shield

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * network_security_config.xml has to allow plain http in general, because the link check must be able to
 * look at http links people receive. This test makes sure that allowance is used for nothing else: no
 * address in the app's own code may start with "http://". Horus Shield's servers are https only.
 */
class CleartextGuardTest {
    @Test fun noPlainHttpAddressInTheAppsOwnCode() {
        val roots = listOf("src/main/java", "src/direct/java", "src/play/java").map { File(it) }.filter { it.isDirectory }
        assertTrue("source folders not found from ${File(".").absolutePath}", roots.isNotEmpty())
        val hits = roots.flatMap { r -> r.walk().filter { it.isFile && it.extension == "kt" }.toList() }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, line -> if (line.contains("\"http://")) "${f.path}:${i + 1}" else null } }
        assertTrue("plain http address in app code (use https): $hits", hits.isEmpty())
    }
}
