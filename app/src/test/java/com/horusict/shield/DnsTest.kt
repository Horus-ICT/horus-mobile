package com.horusict.shield

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * Network watch's packet code against packets built by dnspython, an independent DNS implementation
 * (src/test/resources/dns/cases.json, from tools/make_dns_fixtures.py).
 */
class DnsTest {
    private val cases = JSONObject(File(javaClass.classLoader!!.getResource("dns/cases.json")!!.toURI()).readText()).getJSONArray("cases")
    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    @Test fun readsQuestionsAndIgnoresEverythingElse() {
        var q = 0; var ignored = 0
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val r = Dns.parse(hex(c.getString("packet")))
            if (c.isNull("name")) { assertNull(c.getString("packet"), r); ignored++; continue }
            r!!
            assertEquals(c.getString("name"), r.name)
            assertEquals(c.getInt("id"), r.id)
            assertEquals(c.getInt("sport"), r.srcPort)
            assertArrayEquals(hex(c.getString("query")), r.payload)
            q++
        }
        assertEquals(4, q); assertEquals(3, ignored)
    }

    @Test fun replyIsAValidPacketBackToTheAsker() {
        val c = cases.getJSONObject(0)
        val q = Dns.parse(hex(c.getString("packet")))!!
        val ans = hex(c.getString("reply"))
        val p = Dns.reply(q, ans)
        assertEquals(0, Dns.checksum(p, 0, 20)) // a correct IPv4 header sums to zero
        assertArrayEquals(q.dst, p.copyOfRange(12, 16)); assertArrayEquals(q.src, p.copyOfRange(16, 20))
        assertEquals(53, ((p[20].toInt() and 0xff) shl 8) or (p[21].toInt() and 0xff))
        assertEquals(q.srcPort, ((p[22].toInt() and 0xff) shl 8) or (p[23].toInt() and 0xff))
        assertArrayEquals(ans, p.copyOfRange(28, p.size))
        assertNull("our own reply is not mistaken for a question", Dns.parse(p))
    }

    @Test fun truncatedOrMalformedPacketsAreIgnored() {
        val good = hex(cases.getJSONObject(0).getString("packet"))
        for (cut in listOf(0, 10, 27, 30, good.size - 1)) assertNull("cut at $cut", Dns.parse(good.copyOf(cut), cut))
        val loop = good.clone(); loop[40] = 0xc0.toByte() // a compression pointer inside a question
        assertNull(Dns.parse(loop))
    }

    /** Blocking: "no such name", same id and question, and never an address or any other record. */
    @Test fun blockedAnswerIsNxdomainWithNoRecords() {
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            if (c.isNull("name")) continue
            val q = Dns.parse(hex(c.getString("packet")))!!
            val r = Dns.blocked(q)
            assertEquals(q.payload[0], r[0]); assertEquals(q.payload[1], r[1])                // same id
            assertEquals(0x80, r[2].toInt() and 0x80)                                         // an answer
            assertEquals(3, r[3].toInt() and 0x0f)                                            // NXDOMAIN
            assertEquals(q.payload[2].toInt() and 0x01, r[2].toInt() and 0x01)                // RD kept
            assertEquals(1, ((r[4].toInt() and 0xff) shl 8) or (r[5].toInt() and 0xff))
            for (k in 6..11) assertEquals("count byte $k", 0, r[k].toInt())                   // no records at all
            assertEquals(q.name, Dns.qname(r, 12))
            assertEquals(12 + q.name.length + 2 + 4, r.size)                                 // header + question only
            val p = Dns.reply(q, r)
            assertEquals(0, Dns.checksum(p, 0, 20))
            assertNull(Dns.parse(p))
        }
    }

    @Test fun matchesTheDomainOrAParent() {
        val bad = mapOf("example-spy.com" to "stalkerware", "evil.org" to "c2")
        assertEquals("example-spy.com" to "stalkerware", Dns.match("c2.example-spy.com", bad))
        assertEquals("evil.org" to "c2", Dns.match("EVIL.ORG.", bad))
        assertNull(Dns.match("notexample-spy.com", bad))
        assertNull(Dns.match("com", bad))
    }
}
