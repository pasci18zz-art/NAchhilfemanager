package de.nachhilfemanager.skizze

import de.nachhilfemanager.skizze.sdocx.SdocxStroke
import de.nachhilfemanager.skizze.sdocx.SdocxWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Prüft den .sdocx-Writer gegen die Regeln des Formats (FORMAT.md von drawconvert): Größen, Offsets,
 * Prüfsummenkette und Rundlauf der Strichgeometrie. Zusätzlich wird eine deterministische Datei samt Eingabe
 * nach build/sdocx-golden geschrieben, um sie byte-genau mit dem JavaScript-Original zu vergleichen.
 */
class SdocxWriterTest {

    /** Wie das JavaScript-Original mit Math.random() = 0: gleiche Zeit → gleiche ID (nur für den Byte-Vergleich). */
    private val fixedIds = SdocxWriter.IdSource { micros -> SdocxWriter.uuidV1(micros, 0, 0, byteArrayOf(1, 0, 0, 0, 0, 0)) }

    /** Reproduzierbare, eindeutige IDs für die Strukturtests. */
    private fun uniqueIds(): SdocxWriter.IdSource {
        var counter = 0
        return SdocxWriter.IdSource { micros ->
            counter++
            SdocxWriter.uuidV1(micros, 0, counter, byteArrayOf(1, 0, 0, 0, 0, counter.toByte()))
        }
    }
    private val now = 1_795_000_000_000_000L

    private fun sampleStrokes(): List<SdocxStroke> {
        val wave = DoubleArray(2 * 120) { i ->
            val k = i / 2
            if (i % 2 == 0) 80.0 + k * 3.7 else 200.0 + 25 * sin(k / 9.0)
        }
        val circle = DoubleArray(2 * 90) { i ->
            val a = (i / 2) / 89.0 * 2 * Math.PI
            if (i % 2 == 0) 360.0 + 60 * cos(a) else 520.0 + 60 * sin(a)
        }
        val line = doubleArrayOf(100.0, 800.0, 620.0, 812.5)
        return listOf(
            SdocxStroke(SdocxWriter.densify(wave), 2.5, 0xFF000000.toInt()),
            SdocxStroke(SdocxWriter.densify(circle), 6.0, 0xFF1E5BD8.toInt()),
            SdocxStroke(SdocxWriter.densify(line), 1.2, 0xFFE0352B.toInt()),
        )
    }

    private fun build(ids: SdocxWriter.IdSource = uniqueIds()) = SdocxWriter.build(
        title = "Skizze Test",
        pageWidth = 720,
        pageHeight = 1018,
        background = 0xFFFFFFFF.toInt(),
        strokes = sampleStrokes(),
        nowMicros = now,
        ids = ids,
    )

    private fun le(b: ByteArray) = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)

    @Test
    fun zipContainsExpectedEntriesInSamsungOrder() {
        val built = build()
        val names = mutableListOf<String>()
        val contents = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(built.deflatedBytes())).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                names += e.name
                contents[e.name] = zin.readBytes()
            }
        }
        assertEquals("pageIdInfo.dat", names[0])
        assertTrue(names[1].endsWith(".page") && names[2].endsWith(".page"))
        assertEquals(listOf("media/mediaInfo.dat", "note.note", "end_tag.bin"), names.drop(3))
        // Deflate-Variante enthält dieselben Daten wie die unkomprimierte
        built.entries.forEach { assertArrayEquals(it.name, it.data, contents[it.name]) }
        // Kopie des End-Tags hinter dem ZIP (148 Bytes wie bei Samsung)
        assertEquals(148, built.trailer.size)
        val bytes = built.deflatedBytes()
        assertArrayEquals(built.trailer, bytes.copyOfRange(bytes.size - built.trailer.size, bytes.size))
    }

    @Test
    fun hashChainIsConsistent() {
        val built = build()
        val note = built.entries.first { it.name == "note.note" }.data
        val noteHash = note.copyOfRange(note.size - 32, note.size)
        assertArrayEquals(SdocxWriter.sha256(note.copyOfRange(0, note.size - 32)), noteHash)

        val info = built.entries.first { it.name == "pageIdInfo.dat" }.data
        assertArrayEquals(noteHash, info.copyOfRange(0, 32))
        val b = le(info)
        val pageCount = b.getShort(32).toInt()
        assertEquals(2, pageCount)
        var off = 34
        repeat(pageCount) {
            val len = b.getShort(off).toInt() and 0xFFFF
            val id = String(CharArray(len) { i -> b.getChar(off + 2 + i * 2) })
            off += 2 + len * 2
            val digest = info.copyOfRange(off, off + 32)
            off += 32
            val page = built.entries.first { it.name == "$id.page" }.data
            val footer = "Page for SAMSUNG S-Pen SDK".toByteArray()
            assertArrayEquals(footer, page.copyOfRange(page.size - 26, page.size))
            assertArrayEquals(digest, page.copyOfRange(page.size - 58, page.size - 26))
            verifyPage(id, page, digest)
        }
    }

    /** Liest eine Seite wie der Referenzparser und prüft Offsets, Größen und Prüfsummen. */
    private fun verifyPage(pageId: String, page: ByteArray, digest: ByteArray) {
        val b = le(page)
        val layerOffset = b.getInt(0)
        assertEquals(0x80, b.getInt(4))
        assertEquals(720, b.getInt(0x16))
        val idLen = b.getShort(0x26).toInt()
        assertEquals(36, idLen)
        val pageTime = b.getLong(0x70)
        assertEquals(now, pageTime)
        val mask = b.getInt(0x0E)
        var o = layerOffset
        assertEquals(1, b.getShort(o).toInt())
        o += 4
        val headerSize = b.getInt(o)
        assertEquals(98, headerSize)
        assertEquals(o + 16, b.getInt(o + 4))
        val layerIdLen = b.getShort(o + 16).toInt()
        val layerId = String(CharArray(layerIdLen) { i -> b.getChar(o + 18 + i * 2) })
        val layerTime = b.getLong(o + 90)
        val objectCount = b.getInt(o + 98)
        o += 102
        val objectHashes = ArrayList<ByteArray>()
        repeat(objectCount) {
            assertEquals(1, page[o].toInt())
            val size = b.getInt(o + 3)
            val payload = o + 7
            // Objektbasis
            assertEquals(121, b.getInt(payload))
            val objIdBytes = page.copyOfRange(payload + 24, payload + 60)
            val created = b.getLong(payload + 60)
            val hash = page.copyOfRange(payload + size - 32, payload + size)
            assertArrayEquals(SdocxWriter.identityHash(String(objIdBytes), created), hash)
            objectHashes += hash
            // Strich: Rechteck = Begrenzung der dekodierten Punkte
            val rect = DoubleArray(4) { b.getDouble(payload + 68 + it * 8) }
            val s = payload + 121
            val sSize = b.getInt(s)
            assertEquals(1, b.getShort(s + 4).toInt())
            val n = b.getShort(s + 18).toInt() and 0xFFFF
            assertEquals(12 * n + 42, b.getInt(s + 6))
            assertEquals(size - 32, 121 + sSize)
            var x = b.getDouble(s + 20); var y = b.getDouble(s + 28)
            var minX = x; var maxX = x; var minY = y; var maxY = y
            for (i in 1 until n) {
                fun d(v: Int) = (v and 0x7FFF) / 32.0 * (if (v and 0x8000 != 0) -1 else 1)
                x += d(b.getShort(s + 36 + (i - 1) * 4).toInt() and 0xFFFF)
                y += d(b.getShort(s + 38 + (i - 1) * 4).toInt() and 0xFFFF)
                minX = minOf(minX, x); maxX = maxOf(maxX, x); minY = minOf(minY, y); maxY = maxOf(maxY, y)
            }
            assertEquals(rect[0], minX, 1e-9); assertEquals(rect[1], minY, 1e-9)
            assertEquals(rect[2], maxX, 1e-9); assertEquals(rect[3], maxY, 1e-9)
            // Ende der Geometrie: u16 = 2
            val flexOffset = b.getInt(s + 6)
            assertEquals(2, b.getShort(s + flexOffset - 2).toInt())
            o = payload + size
        }
        val layerHashInput = objectHashes.fold(ByteArray(0)) { acc, h -> acc + h } + SdocxWriter.identityHash(layerId, layerTime)
        val layerHash = SdocxWriter.sha256(layerHashInput)
        assertArrayEquals(layerHash, page.copyOfRange(o, o + 32))
        o += 32
        assertEquals(page.size - 58, o)
        assertArrayEquals(digest, SdocxWriter.sha256(layerHash + SdocxWriter.identityHash(pageId, pageTime)))
        assertEquals(if (objectCount > 0) 0x71 else 0x70, mask)
    }

    @Test
    fun deltasStayWithinRoundingOfOriginal() {
        val stroke = sampleStrokes()[0]
        val built = SdocxWriter.build("t", 720, 1018, -1, listOf(stroke), now, uniqueIds())
        val page = built.entries[1].data
        val b = le(page)
        val s = b.getInt(0) + 4 + 102 + 7 + 121
        val n = b.getShort(s + 18).toInt() and 0xFFFF
        assertEquals(stroke.pointCount, n)
        var x = b.getDouble(s + 20); var y = b.getDouble(s + 28)
        for (i in 1 until n) {
            fun d(v: Int) = (v and 0x7FFF) / 32.0 * (if (v and 0x8000 != 0) -1 else 1)
            x += d(b.getShort(s + 36 + (i - 1) * 4).toInt() and 0xFFFF)
            y += d(b.getShort(s + 38 + (i - 1) * 4).toInt() and 0xFFFF)
            assertTrue(abs(x - stroke.x(i)) <= 1.0 / 64 + 1e-12)
            assertTrue(abs(y - stroke.y(i)) <= 1.0 / 64 + 1e-12)
        }
    }

    @Test
    fun densifyLimitsPointSpacing() {
        val d = SdocxWriter.densify(doubleArrayOf(0.0, 0.0, 10.0, 0.0, 10.0, 7.0))
        for (i in 1 until d.size / 2) {
            assertTrue(Math.hypot(d[i * 2] - d[i * 2 - 2], d[i * 2 + 1] - d[i * 2 - 1]) <= SdocxWriter.MAX_SEGMENT + 1e-9)
        }
        assertEquals(10.0, d[d.size - 2], 0.0); assertEquals(7.0, d[d.size - 1], 0.0)
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    /** Beispiel aus einer echten Samsung-Notes-Datei (FORMAT.md §2): Objektprüfsumme = SHA-256(ID + Zeit). */
    @Test
    fun identityHashMatchesSamsungSample() {
        val h = hex(SdocxWriter.identityHash("4194894c-da2c-11f1-a441-33709395d01c", 1794001910646912L))
        assertTrue(h, h.startsWith("09533149f5ff51b4") && h.endsWith("0dae57"))
    }

    /**
     * Annotiertes Beispiel aus FORMAT.md §3.9 (echter 20-Punkte-InkPen2-Strich): Objektbasis bis zur ID,
     * Erstellzeit, und Strichkopf. Unser Strich hat zusätzlich die Farbe (flexMask 0x258E statt 0x258A).
     */
    @Test
    fun objectLayoutMatchesSamsungSample() {
        val id = "4194894c-da2c-11f1-a441-33709395d01c"
        val created = 1794001910646912L
        var calls = 0
        val ids = SdocxWriter.IdSource { micros -> if (calls++ == 0) id else SdocxWriter.uuidV1(micros, 0, calls, byteArrayOf(1, 0, 0, 0, 0, calls.toByte())) }
        val pts = SdocxWriter.densify(doubleArrayOf(235.738, 174.104, 234.832, 171.666, 230.34, 169.71))
        val stroke = SdocxStroke(pts, java.lang.Float.intBitsToFloat(0x3F8123A2).toDouble(), 0xFF000000.toInt())
        // Erstellzeit des ersten Objekts = now - Anzahl Striche
        val built = SdocxWriter.build("", 720, 1018, -1, listOf(stroke), created + 1, ids)
        val page = built.entries[1].data
        val o = le(page).getInt(0) + 4 + 102
        val obj = hex(page.copyOfRange(o, o + 7 + 121 + 20))
        val n = stroke.pointCount
        val expectedSize = 7 + 121 + 12 * n + 42 + 28 + 32 - 7
        assertEquals("01" + "0000" + "%08x".format(Integer.reverseBytes(expectedSize)), obj.substring(0, 14))
        // Basis: size 121 · type 0 · flexOffset 105 · mask1 0x1BF · flexMask 0x6000 · version 4000 · ID-Länge 36
        assertEquals("79000000" + "0000" + "69000000" + "02bf01" + "0400600000" + "a00f0000" + "2400", obj.substring(14, 14 + 2 * 24))
        assertEquals(hex(id.toByteArray()), obj.substring(14 + 48, 14 + 48 + 72))
        // createdTime 1794001910646912 = 80 48 9c 9e a2 5f 06 00
        assertEquals("80489c9ea25f0600", obj.substring(14 + 120, 14 + 136))
        // Strichkopf: type 1 · flexOffset 12n+42 · mask1 0x425 · flexMask 0x258E · n
        val strokeHead = obj.substring(14 + 242)
        assertEquals("0100" + "%08x".format(Integer.reverseBytes(12 * n + 42)) + "022504" + "048e250000" + "%04x".format(java.lang.Short.reverseBytes(n.toShort())),
            strokeHead.substring(8, 8 + 32))
        // Flexibler Block: Einstellung "9;" (1) · Farbe · Größe 1.0089 (a223813f) · InkPen2 (0) · Kopie · 1 · 0.33 (c3f5a83e)
        val s = o + 7 + 121
        val flex = hex(page.copyOfRange(s + 12 * n + 42, s + 12 * n + 42 + 28))
        assertEquals("01000000" + "000000ff" + "a223813f" + "00000000" + "a223813f" + "01000000" + "c3f5a83e", flex)
    }

    /** Beispiel aus FORMAT.md §3.6: 1d 80 = −29/32. */
    @Test
    fun packedDeltaMatchesSample() {
        val built = SdocxWriter.build("", 720, 1018, -1, listOf(SdocxStroke(doubleArrayOf(10.0, 10.0, 10.0 - 29.0 / 32, 10.0), 1.0, -16777216)), now, uniqueIds())
        val page = built.entries[1].data
        val s = le(page).getInt(0) + 4 + 102 + 7 + 121
        assertEquals("1d800000", hex(page.copyOfRange(s + 36, s + 40)))
    }

    /** Textmarker (Marker3) und als Form markierte Striche: Masken, Feldgrößen, String-Tabelle. */
    @Test
    fun markerAndShapeFlagLayout() {
        val marker = SdocxStroke(SdocxWriter.densify(doubleArrayOf(50.0, 50.0, 200.0, 50.0)), 14.0, 0x66FFE600, de.nachhilfemanager.skizze.sdocx.SdocxPen.MARKER)
        val shape = SdocxStroke(SdocxWriter.densify(doubleArrayOf(50.0, 100.0, 200.0, 100.0, 200.0, 200.0)), 2.0, -16777216, shape = true)
        val built = SdocxWriter.build("t", 720, 1018, -1, listOf(marker, shape), now, uniqueIds(), markShapes = true)
        val page = built.entries[1].data
        val b = le(page)
        var o = b.getInt(0) + 4 + 102
        // 1) Marker3
        val size1 = b.getInt(o + 3)
        val s1 = o + 7 + 121
        assertEquals(121, b.getInt(o + 7))
        assertEquals("026504", hex(page.copyOfRange(s1 + 10, s1 + 13)))
        assertEquals("048e240000", hex(page.copyOfRange(s1 + 13, s1 + 18)))
        val n1 = b.getShort(s1 + 18).toInt()
        val flex1 = b.getInt(s1 + 6)
        assertEquals(12 * n1 + 42, flex1)
        assertEquals(flex1 + 24, b.getInt(s1)) // Einstellung, Farbe, Größe, Name, 1, Parameter
        assertEquals(5, b.getInt(s1 + flex1)); assertEquals(0x66FFE600, b.getInt(s1 + flex1 + 4)); assertEquals(4, b.getInt(s1 + flex1 + 12))
        o += 7 + size1
        // 2) Form-Markierung: Basis mit Drehung + Zusatzdaten „extra_key_stroke_shape = 1“
        val base = o + 7
        assertEquals(157, b.getInt(base))
        assertEquals(105, b.getInt(base + 6))
        assertEquals("0421600000", hex(page.copyOfRange(base + 13, base + 18)))
        assertEquals(0f, b.getFloat(base + 105), 0f)
        assertEquals(2, page[base + 109].toInt()); assertEquals(1, b.getShort(base + 110).toInt()); assertEquals(23, b.getShort(base + 112).toInt())
        assertEquals("extra_key_stroke_shape", String(page.copyOfRange(base + 114, base + 136), Charsets.US_ASCII))
        assertEquals(0, page[base + 136].toInt()); assertEquals(1, b.getInt(base + 137))
        assertEquals(720, b.getInt(base + 149)); assertEquals(1018, b.getInt(base + 153))
        // String-Tabelle enthält Marker3
        val note = built.entries.first { it.name == "note.note" }.data
        val needle = "Marker3".toByteArray(Charsets.UTF_16LE)
        assertTrue((0..note.size - needle.size).any { i -> needle.indices.all { note[i + it] == needle[it] } })
        // Prüfsummen weiterhin stimmig
        hashChainIsConsistentFor(built)
    }

    private fun hashChainIsConsistentFor(built: SdocxWriter.Built) {
        val note = built.entries.first { it.name == "note.note" }.data
        assertArrayEquals(SdocxWriter.sha256(note.copyOfRange(0, note.size - 32)), note.copyOfRange(note.size - 32, note.size))
    }

    /** Schreibt Eingabe und Ergebnis für den Byte-Vergleich mit dem JavaScript-Original. */
    @Test
    fun writeGoldenFiles() {
        val dir = File("build/sdocx-golden").apply { mkdirs() }
        val strokes = sampleStrokes()
        val json = buildString {
            append("{\"now\":").append(now).append(",\"strokes\":[")
            strokes.forEachIndexed { i, s ->
                if (i > 0) append(',')
                append("{\"size\":").append(s.size).append(",\"color\":").append(s.color.toLong() and 0xFFFFFFFFL)
                append(",\"points\":[")
                for (k in 0 until s.pointCount) {
                    if (k > 0) append(',')
                    append('[').append(s.x(k)).append(',').append(s.y(k)).append(']')
                }
                append("]}")
            }
            append("]}")
        }
        File(dir, "input.json").writeText(json)
        File(dir, "kotlin-stored.sdocx").writeBytes(build(fixedIds).storedBytes())
        File(dir, "kotlin.sdocx").writeBytes(build().deflatedBytes())
    }

    @Test
    fun severalPagesBecomeSeparatePagesPlusBlankPage() {
        val strokes = sampleStrokes()
        val built = SdocxWriter.buildPages("Mehrere Seiten", 720, 1018, 0xFFFFF8E7.toInt(), listOf(strokes, emptyList(), strokes), ids = uniqueIds())
        assertEquals(4, built.entries.count { it.name.endsWith(".page") })
        val info = built.entries.first { it.name == "pageIdInfo.dat" }.data
        assertEquals(4, (info[32].toInt() and 0xFF) or ((info[33].toInt() and 0xFF) shl 8))
    }
}
