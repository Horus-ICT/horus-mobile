/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * The few bytes of IPv4, UDP and DNS that network watch needs: read a DNS question out of a packet from the VPN
 * interface, and wrap the real answer back into a packet for the app that asked. Pure, so unit tests check it against
 * packets made by an independent DNS library (dnspython, tools/make_dns_fixtures.py).
 */
object Dns {
    class Query(val src: ByteArray, val dst: ByteArray, val srcPort: Int, val dstPort: Int, val id: Int, val name: String, val payload: ByteArray)

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xff) shl 8) or (b[i + 1].toInt() and 0xff)

    /** A DNS question in an IPv4/UDP packet to port 53, or null for anything else (other protocols, answers, junk). */
    fun parse(p: ByteArray, len: Int = p.size): Query? {
        if (len < 28 || (p[0].toInt() ushr 4) != 4) return null
        val ihl = (p[0].toInt() and 0x0f) * 4
        if (ihl < 20 || len < ihl + 8 || p[9].toInt() != 17) return null
        val total = u16(p, 2)
        if (total > len || total < ihl + 8) return null
        if (u16(p, 6) and 0x3fff != 0) return null // fragments: not for us
        val sport = u16(p, ihl); val dport = u16(p, ihl + 2)
        if (dport != 53) return null
        val ulen = u16(p, ihl + 4)
        if (ulen < 8 + 12 || ihl + ulen > total) return null
        val d = p.copyOfRange(ihl + 8, ihl + ulen)
        if (d[2].toInt() and 0x80 != 0) return null // QR set: an answer, not a question
        if (u16(d, 4) < 1) return null
        val name = qname(d, 12) ?: return null
        return Query(p.copyOfRange(12, 16), p.copyOfRange(16, 20), sport, dport, u16(d, 0), name, d)
    }

    /** The first question's name, lower case, without the final dot. Labels only (questions are never compressed). */
    internal fun qname(d: ByteArray, start: Int): String? {
        val sb = StringBuilder(); var i = start; var n = 0
        while (i < d.size) {
            val l = d[i].toInt() and 0xff
            if (l == 0) return if (sb.isEmpty()) null else sb.toString().lowercase()
            if (l and 0xc0 != 0 || l > 63 || i + 1 + l > d.size || ++n > 127) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 1..l) {
                val c = d[i + k].toInt() and 0xff
                if (c < 0x21 || c > 0x7e) return null
                sb.append(c.toChar())
            }
            i += 1 + l
            if (sb.length > 253) return null
        }
        return null
    }

    /** An IPv4/UDP packet carrying [answer] back to whoever sent [q] (addresses and ports swapped). */
    fun reply(q: Query, answer: ByteArray): ByteArray {
        val total = 20 + 8 + answer.size
        val p = ByteArray(total)
        p[0] = 0x45; p[2] = (total ushr 8).toByte(); p[3] = total.toByte()
        p[6] = 0x40 // don't fragment
        p[8] = 64; p[9] = 17
        q.dst.copyInto(p, 12); q.src.copyInto(p, 16)
        val c = checksum(p, 0, 20); p[10] = (c ushr 8).toByte(); p[11] = c.toByte()
        p[20] = (q.dstPort ushr 8).toByte(); p[21] = q.dstPort.toByte()
        p[22] = (q.srcPort ushr 8).toByte(); p[23] = q.srcPort.toByte()
        val ul = 8 + answer.size; p[24] = (ul ushr 8).toByte(); p[25] = ul.toByte()
        // UDP checksum 0: allowed for IPv4 (RFC 768)
        answer.copyInto(p, 28)
        return p
    }

    /**
     * The answer "no such name" (NXDOMAIN) to [q], made on the phone: same id and question, no records, nothing extra.
     * Used only when the person switched blocking on, and only for names in the threat pack's control-server list.
     */
    fun blocked(q: Query): ByteArray {
        val d = q.payload
        var i = 12
        while (i < d.size && d[i].toInt() != 0) i += 1 + (d[i].toInt() and 0xff)
        val end = minOf(i + 5, d.size) // the closing zero, then type and class
        val r = d.copyOfRange(0, end)
        r[2] = ((d[2].toInt() and 0x79) or 0x80).toByte()  // QR on, opcode and RD kept, AA and TC off
        r[3] = (0x80 or 3).toByte()                           // RA on, RCODE 3 = no such name
        r[4] = 0; r[5] = 1                                    // one question
        for (k in 6..11) r[k] = 0                             // no answers, authority or additional records
        return r
    }

    internal fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var s = 0L; var i = off
        while (i + 1 < off + len) { s += u16(b, i); i += 2 }
        if (i < off + len) s += (b[i].toInt() and 0xff) shl 8
        while (s ushr 16 != 0L) s = (s and 0xffff) + (s ushr 16)
        return (s.inv() and 0xffff).toInt()
    }

    /** The known-bad entry a name falls under (itself or a parent domain), from the threat pack's C2 list. */
    fun match(name: String, bad: Map<String, String>): Pair<String, String>? {
        var n = name.trimEnd('.').lowercase()
        while (n.contains('.')) {
            bad[n]?.let { return n to it }
            n = n.substringAfter('.')
        }
        return null
    }
}
