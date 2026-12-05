package com.horusict.shield

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * popular.bin is downloaded outside the signed pack, so the phone may use it only when it is exactly the file the
 * signed pack describes (SHA-256 and size). The sample below was written by horus-intel's own bloom() in Python
 * (200 domains, p = 1e-4), so this also proves the phone reads the builder's layout the same way.
 */
class PopularFileTest {
    private val bits = java.util.Base64.getDecoder().decode("SyUu2OY3NUYaip65BdK6vCvX8i5MGkDHNHLSmMQOcvHZMD/EkESt/847DUoUJOWJhAavQ3df95JWzSpzRjQpKQQhSeUesHfwHSxGGyJzhdbhrlYEWV5s8+ZkBsWjvUJ749UlGAiQ6O7L4F5UrO2wgZKYHMDFNfiHUys79OCABBAhVbQi3bKWGwCFRjL1peyNPerzNsGiK0opMhQEGBzFqUeeLhdEc2//PJ31bR2JnZ4PYJojv30wA0+pPV2nAVlkWDiUCpSaq5u+tD3865T2RGbA3LGLogR8Qn0cXv0jXxlQ6WVyigpAL7C+Pz7Aq1yoMjOVJ39l1iGVy1jjds1NdsYszVB6lV5wlgEFrwBPwbsfn18CT+X//ykd5AJPkddmrtU0P+QEhtGwboScO8V9DpvYNexpu8OSZyxu7ErgdP0E2c5xCtwF14NSABZMDps917xsHHSzXXAX8DSspAvia3YBJFBB3SY9Z6ytBrTI3T5/EagmgCHBmf91VfMGoZ0PwH6IBwsBeEXkJA8PSBnipZrsZZ7QXqjdEZLJ75EyjECkUZiBvzUJ+wEJsyzcR44bjRXAnuDkd1okeY8D3XXSxyw2IK+XqKlP/0xMoZBo4wJ/FmdfG+ft1Y4J9GCuTuPo")
    private val sha = "0476ed66e8fa45b1623622e6363dd9a4b6bfe65ff01b9938806006a102d58b62"
    private val m = 3840L
    private val k = 13

    @Test fun readsTheBuildersFile() {
        val b = Intel.popularFrom(sha, m, k, bits)
        assertNotNull(b)
        listOf("horusict.com", "ahram.org.eg", "google.com", "filler0.example", "filler196.example").forEach { assertTrue("$it is in the list", b!!.has(it)) }
        listOf("evil-phish.top", "nbe-eg.verify.top", "example.com", "horusict.co").forEach { assertFalse("$it is not in the list", b!!.has(it)) }
    }

    @Test fun refusesAnyOtherFile() {
        val changed = bits.copyOf().also { it[100] = (it[100].toInt() xor 1).toByte() }
        assertNull("one flipped bit is refused", Intel.popularFrom(sha, m, k, changed))
        assertNull("a cut file is refused", Intel.popularFrom(sha, m, k, bits.copyOf(bits.size - 1)))
        assertNull("a longer file is refused", Intel.popularFrom(sha, m, k, bits.copyOf(bits.size + 8)))
        assertNull("another hash is refused", Intel.popularFrom(sha.replace('0', '1'), m, k, bits))
        assertNull("no hash is refused", Intel.popularFrom("", m, k, bits))
        assertNull("a non-hex hash is refused", Intel.popularFrom("z".repeat(64), m, k, bits))
        assertNull("a wrong size in the pack is refused", Intel.popularFrom(sha, m + 8, k, bits))
        assertNull("k = 0 is refused", Intel.popularFrom(sha, m, 0, bits))
        assertNull("an absurd k is refused", Intel.popularFrom(sha, m, 99, bits))
    }
}
