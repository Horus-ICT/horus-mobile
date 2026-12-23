package com.horusict.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** How an app file is built: hidden code, an app inside an app, and headers altered to break tools. */
class ApkFileTest {
    /** The smallest DEX layout the reader needs: header, string, type and class tables. */
    private fun dex(vararg classes: String, version: String = "035"): ByteArray {
        val n = classes.size
        val strings = 0x70; val types = strings + n * 4; val defs = types + n * 4; var data = defs + n * 32
        val text = classes.map { "L" + it.replace('.', '/') + ";" }
        val b = ByteBuffer.allocate(data + text.sumOf { it.length + 2 }).order(ByteOrder.LITTLE_ENDIAN)
        b.put("dex\n$version\u0000".toByteArray(Charsets.ISO_8859_1))
        b.putInt(0x38, n).putInt(0x3C, strings).putInt(0x40, n).putInt(0x44, types).putInt(0x60, n).putInt(0x64, defs)
        text.forEachIndexed { i, s ->
            b.putInt(strings + i * 4, data).putInt(types + i * 4, i).putInt(defs + i * 32, i)
            b.put(data, s.length.toByte()); s.forEachIndexed { k, c -> b.put(data + 1 + k, c.code.toByte()) }
            data += s.length + 2
        }
        return b.array()
    }
    private fun zip(vararg e: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { z -> e.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }.toByteArray()
    private fun read(b: ByteArray, vararg classes: String): ApkFile.Shape {
        val f = File.createTempFile("shape", ".apk")
        try { f.writeBytes(b); return ApkFile.read(f, classes.toList()) } finally { f.delete() }
    }
    private val manifest = "AndroidManifest.xml" to ByteArray(2000).also { java.util.Random(1).nextBytes(it) }

    @Test fun ordinaryApp() {
        val s = read(zip(manifest, "classes.dex" to dex("a.Main", "a.Other"), "classes2.dex" to dex("a.Work")), "a.Main", "a.Work")
        assertEquals(ApkFile.Shape(2, 0), s)
        assertFalse(s.hidden)
    }
    @Test fun aFewLeftoversAreOrdinary() {
        val s = read(zip(manifest, "classes.dex" to dex("a.Main", "a.B", "a.C")), "a.Main", "a.B", "a.C", "lib.Gone")
        assertEquals(1, s.missing); assertFalse(s.hidden)
    }
    @Test fun packedApp() {
        val s = read(zip(manifest, "classes.dex" to dex("stub.Loader"), "assets/x.bin" to ByteArray(5000) { (it * 7).toByte() }), "stub.Loader", "a.Main", "a.Spy", "a.Boot")
        assertEquals(3, s.missing); assertTrue(s.hidden)
    }
    @Test fun whatCannotBeReadIsNeverASign() {
        assertEquals(ApkFile.Shape(), read(ByteArray(500), "a.Main"))
        assertEquals(ApkFile.Shape(), read(ByteArray(0), "a.Main"))
        assertFalse("no code file", read(zip(manifest), "a.Main").hidden)
        assertFalse("a DEX format not read here", read(zip(manifest, "classes.dex" to dex("a.X", version = "041")), "a.Main").hidden)
        assertFalse("not a DEX", read(zip(manifest, "classes.dex" to ByteArray(300)), "a.Main").hidden)
        assertFalse("says it has no code", read(zip(manifest, "classes.dex" to dex("a.X"))).hidden)
        val d = dex("a.Main"); ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN).putInt(0x64, Int.MAX_VALUE - 40)
        assertFalse("offsets that point outside", read(zip(manifest, "classes.dex" to d), "a.Gone").hidden)
    }
    @Test fun hugeAndNegativeOffsetsDoNotCrash() {
        val z = zip(manifest, "classes.dex" to dex("a.Main"))
        for (at in z.size - 22 until z.size) for (v in listOf(0, 0x7F, 0xFF)) read(z.clone().also { it[at] = v.toByte() }, "a.Main")
    }
    @Test fun appInsideApp() {
        val inner = zip(manifest, "classes.dex" to dex("evil.Main"))
        assertEquals(listOf("assets/logo.png"), read(zip(manifest, "classes.dex" to dex("a.Main"), "assets/logo.png" to inner), "a.Main").carried)
        assertTrue("an ordinary archive", read(zip(manifest, "assets/fonts.zip" to zip("a.ttf" to ByteArray(4000) { it.toByte() }))).carried.isEmpty())
    }
    @Test fun headersAlteredOnPurpose() {
        val z = zip(manifest, "classes.dex" to dex("a.Main"))
        assertTrue(read(z, "a.Main").tampered.isEmpty())
        assertEquals("another method in the local header", listOf("AndroidManifest.xml"), read(z.clone().also { it[8] = 0x25; it[9] = 0x6D }, "a.Main").tampered)
        assertEquals("marked as encrypted", listOf("AndroidManifest.xml"), read(z.clone().also { it[6] = (it[6].toInt() or 1).toByte() }, "a.Main").tampered)
        val folder = zip(manifest, "AndroidManifest.xml/" to ByteArray(0), "classes.dex" to dex("a.Main"))
        assertEquals("a folder with the same name", listOf("AndroidManifest.xml/"), read(folder, "a.Main").tampered)
        val central = z.clone(); val c = (0..z.size - 4).last { z[it] == 'P'.code.toByte() && z[it + 1] == 'K'.code.toByte() && z[it + 2].toInt() == 1 && z[it + 3].toInt() == 2 }
        central[c + 10] = 99
        assertEquals("a method Android does not have", listOf("classes.dex"), read(central, "a.Main").tampered)
    }
}
