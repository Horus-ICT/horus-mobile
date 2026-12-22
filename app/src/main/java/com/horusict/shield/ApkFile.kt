/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

/**
 * How an app file is built, read from its bytes: nothing in it is run. Own rules, from primary sources:
 *  - HIDDEN CODE: the manifest names screens and services whose code is not in the file. That is what a packer leaves
 *    behind, whichever packer it is (MITRE ATT&CK T1406.002), so no list of packers is needed.
 *  - CARRIED APP: another complete app inside, the shape of a dropper.
 *  - BROKEN ON PURPOSE: archive headers that disagree with each other. Android opens the file anyway, analysis tools do
 *    not (Palo Alto Unit 42, "BadPack"). Build tools do not write this.
 *
 * The archive is read here and not with java.util.zip.ZipFile, which refuses exactly the files that matter.
 * The file is hostile input: every offset is checked, sizes are capped, and anything unreadable is "unknown", never a sign.
 */
object ApkFile {
    /**
     * [missing] of [declared] components have no code in the file; [declared] is 0 when that could not be judged.
     * [carried]: names of complete apps inside. [tampered]: archive entries whose headers were altered.
     */
    data class Shape(val declared: Int = 0, val missing: Int = 0, val carried: List<String> = emptyList(), val tampered: List<String> = emptyList()) {
        /** Half or more: one or two leftovers from a library, or the screens of an optional module, are ordinary. */
        val hidden: Boolean get() = declared > 0 && missing * 2 >= declared
    }

    class Entry(val name: String, val flags: Int, val method: Int, val packed: Long, val size: Long, val offset: Long)

    private const val MAX_DEX = 64L * 1024 * 1024
    private const val MAX_ENTRIES = 200_000
    private const val MAX_APPS_TRIED = 40

    /** [components]: class names the manifest declares. Empty for an app that says it has no code. */
    fun read(file: File, components: Collection<String>): Shape = try {
        RandomAccessFile(file, "r").use { f ->
            val list = entries(f)
            val (declared, missing) = code(f, list, components.toSet())
            Shape(declared, missing, carried(f, list), tampered(f, list))
        }
    } catch (e: Exception) { Shape() } catch (e: OutOfMemoryError) { Shape() }

    private fun RandomAccessFile.bytes(at: Long, n: Int): ByteBuffer? {
        if (at < 0 || n < 0 || at + n > length()) return null
        val b = ByteArray(n); seek(at); readFully(b)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
    }
    private fun ByteBuffer.u2(i: Int) = getShort(i).toInt() and 0xFFFF
    private fun ByteBuffer.u4(i: Int) = getInt(i).toLong() and 0xFFFFFFFFL

    /** The central directory, which is what Android itself reads. */
    fun entries(f: RandomAccessFile): List<Entry> {
        val tail = minOf(f.length(), 65_557L).toInt()
        val t = f.bytes(f.length() - tail, tail) ?: return emptyList()
        val end = (tail - 22 downTo 0).firstOrNull { t.getInt(it) == 0x06054b50 } ?: return emptyList()
        val size = t.u4(end + 12); val start = t.u4(end + 16)
        if (size > MAX_DEX) return emptyList()
        val d = f.bytes(start, size.toInt()) ?: return emptyList()
        val out = ArrayList<Entry>()
        var p = 0
        while (p + 46 <= d.capacity() && d.getInt(p) == 0x02014b50 && out.size < MAX_ENTRIES) {
            val n = d.u2(p + 28)
            if (p + 46 + n > d.capacity()) break
            out.add(Entry(String(d.array(), p + 46, n, Charsets.UTF_8), d.u2(p + 8), d.u2(p + 10), d.u4(p + 20), d.u4(p + 24), d.u4(p + 42)))
            p += 46 + n + d.u2(p + 30) + d.u2(p + 32)
        }
        return out
    }

    /** An entry's content the way Android reads it: sizes from the directory, and anything not DEFLATE taken as stored. */
    private fun open(f: RandomAccessFile, e: Entry): InputStream? {
        val h = f.bytes(e.offset, 30) ?: return null
        if (h.getInt(0) != 0x04034b50) return null
        val from = e.offset + 30 + h.u2(26) + h.u2(28)
        if (from + e.packed > f.length()) return null
        val raw = object : InputStream() {
            var at = from; val stop = from + e.packed
            override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 1) -1 else b[0].toInt() and 0xFF }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (at >= stop) return -1
                f.seek(at)
                val n = f.read(b, off, minOf(len.toLong(), stop - at).toInt())
                if (n > 0) at += n
                return n
            }
        }
        return if (e.method != 8) raw else object : InflaterInputStream(raw, Inflater(true), 16 * 1024) {
            override fun close() { super.close(); inf.end() }
        }
    }

    private fun InputStream.upTo(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val b = ByteArray(64 * 1024)
        while (out.size() < max) { val n = read(b, 0, minOf(b.size, max - out.size())); if (n <= 0) break; out.write(b, 0, n) }
        return out.toByteArray()
    }

    private val dexName = Regex("classes\\d*\\.dex")

    /** How many of the declared classes there are, and how many no code file defines. (0, 0) = could not be judged. */
    private fun code(f: RandomAccessFile, list: List<Entry>, wanted: Set<String>): Pair<Int, Int> {
        if (wanted.isEmpty()) return 0 to 0
        val left = wanted.mapTo(HashSet()) { "L" + it.replace('.', '/') + ";" }
        val dex = list.filter { dexName.matches(it.name) }
        if (dex.isEmpty()) return 0 to 0
        for (e in dex) {
            if (e.size > MAX_DEX) return 0 to 0
            val b = open(f, e)?.use { it.upTo(MAX_DEX.toInt()) } ?: return 0 to 0
            if (!strike(b, left)) return 0 to 0
            if (left.isEmpty()) break
        }
        return wanted.size to left.size
    }

    /** Removes from [left] every class this DEX file defines. False when the file is not a DEX we can read. */
    private fun strike(b: ByteArray, left: MutableSet<String>): Boolean {
        if (b.size < 0x70 || String(b, 0, 4, Charsets.ISO_8859_1) != "dex\n") return false
        val version = String(b, 4, 3, Charsets.ISO_8859_1).toIntOrNull() ?: return false
        if (version > 40) return false   // 041 joins several files in one container: not read here
        val d = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        val strings = d.getInt(0x3C); val types = d.getInt(0x44); val classes = d.getInt(0x64); val n = d.getInt(0x60)
        return try {
            for (i in 0 until n) {
                val type = d.getInt(classes + i * 32)
                var p = d.getInt(strings + d.getInt(types + type * 4) * 4)
                while (b[p].toInt() and 0x80 != 0) p++
                val from = ++p
                while (b[p].toInt() != 0) p++
                left.remove(String(b, from, p - from, Charsets.UTF_8))
                if (left.isEmpty()) break
            }
            true
        } catch (e: IndexOutOfBoundsException) { false }
    }

    /** Files inside that are themselves complete apps, wherever they are and whatever they are called. */
    private fun carried(f: RandomAccessFile, list: List<Entry>): List<String> {
        val out = ArrayList<String>(); var tried = 0
        for (e in list) {
            if (e.size < 1024 || e.name.endsWith(".so") || dexName.matches(e.name)) continue
            val zip = try { open(f, e)?.use { s -> s.upTo(4).let { it.size == 4 && it[0] == 'P'.code.toByte() && it[1] == 'K'.code.toByte() && it[2].toInt() == 3 && it[3].toInt() == 4 } } } catch (x: java.io.IOException) { null }
            if (zip != true) continue
            if (++tried > MAX_APPS_TRIED) break
            try {
                var app = false; var code = false; var seen = 0
                java.util.zip.ZipInputStream(open(f, e) ?: continue).use { z ->
                    while (!(app && code) && seen++ < 5000) {
                        val name = z.nextEntry?.name ?: break
                        if (name == "AndroidManifest.xml") app = true
                        if (dexName.matches(name)) code = true
                    }
                }
                if (app && code) out.add(e.name)
            } catch (x: Exception) { }
        }
        return out
    }

    private val vital = Regex("AndroidManifest\\.xml|resources\\.arsc|classes\\d*\\.dex")

    /** Entries every app needs, whose headers were altered so that tools fail where Android does not. */
    private fun tampered(f: RandomAccessFile, list: List<Entry>): List<String> = list.filter { e ->
        val base = e.name.trimEnd('/')
        if (!vital.matches(base)) return@filter false
        if (base != e.name) return@filter true            // a folder with the name of a vital file
        if (e.flags and 1 != 0 || e.method != 0 && e.method != 8) return@filter true   // "encrypted", or a method Android does not have
        val h = f.bytes(e.offset, 30) ?: return@filter false
        if (h.getInt(0) != 0x04034b50) return@filter false
        val flags = h.u2(6)
        flags and 1 != 0 || h.u2(8) != e.method ||
            // with bit 3 the sizes come after the data, and zero here is normal
            flags and 8 == 0 && (h.u4(18) != e.packed || h.u4(22) != e.size)
    }.map { it.name }.distinct()
}
