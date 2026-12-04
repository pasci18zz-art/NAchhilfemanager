package de.nachhilfemanager.skizze.sdocx

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * Liest Samsung-Notes-Dateien (`.sdocx`): Seiten mit ihren Stiftstrichen (Position, Druck, Farbe, Breite).
 *
 * Gegenstück zu [SdocxWriter], gleiche Feldbedeutungen (§ = FORMAT.md von drawconvert). Der Reader ist bewusst
 * nachsichtig: Unbekannte Objektarten (Text, Bilder, Formen-Zusatzdaten) werden übersprungen, ein Strich mit
 * unbekannten Feldern behält Standardfarbe/-breite. Text der Notiz wird nicht übernommen.
 */
object SdocxReader {

    enum class Kind { PEN, PENCIL, MARKER, BRUSH }

    class Stroke(val xy: DoubleArray, val pressure: FloatArray?, val color: Int, val size: Double, val kind: Kind)
    class Page(val width: Int, val height: Int, val strokes: List<Stroke>)

    /** Alle Seiten in der Reihenfolge der Notiz. */
    fun read(bytes: ByteArray): List<Page> {
        val entries = HashMap<String, ByteArray>()
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                // Nur, was gebraucht wird (Bilder, PDFs usw. bleiben liegen), mit Größengrenze gegen Zip-Bomben
                val wanted = e.name == "pageIdInfo.dat" || e.name == "note.note" || e.name.endsWith(".page")
                if (!e.isDirectory && wanted) {
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = z.read(buf); if (r < 0) break
                        out.write(buf, 0, r)
                        total += r
                        require(total <= MAX_UNPACKED) { "Datei ist zu groß" }
                    }
                    entries[e.name] = out.toByteArray()
                }
            }
        }
        require(entries.isNotEmpty()) { "Keine Samsung-Notes-Datei" }
        val order = entries["pageIdInfo.dat"]?.let { pageOrder(it) }.orEmpty()
        val names = order.map { "$it.page" }.filter { it in entries }
            .ifEmpty { entries.keys.filter { it.endsWith(".page") }.sorted() }
        require(names.isNotEmpty()) { "Keine Seiten gefunden" }
        val pens = entries["note.note"]?.let { penNames(it) }.orEmpty()
        return names.map { readPage(entries.getValue(it), pens) }
    }

    private const val MAX_UNPACKED = 256L * 1024 * 1024

    private const val PEN_PREFIX = "com.samsung.android.sdk.pen.pen.preload."

    /**
     * Stiftnamen aus der String-Tabelle in note.note: Einträge `i32 id, u16 Länge, UTF-16-Text`. Statt die ganze
     * Datei zu verstehen, werden die Stiftnamen gesucht und die ID davor gelesen.
     */
    private fun penNames(b: ByteArray): Map<Int, String> {
        val needle = PEN_PREFIX.toByteArray(Charsets.UTF_16LE)
        val out = HashMap<Int, String>()
        var i = 6
        while (i <= b.size - needle.size) {
            if (b[i] == needle[0] && (needle.indices).all { b[i + it] == needle[it] }) {
                val r = Reader(b).at(i - 6)
                val id = r.u32()
                val len = r.u16()
                if (len in needle.size / 2..200 && i + len * 2 <= b.size) {
                    out[id] = String(CharArray(len) { r.u16().toChar() }).removePrefix(PEN_PREFIX)
                }
                i += needle.size
            } else i++
        }
        return out
    }

    /** pageIdInfo.dat: 32 Byte Prüfsumme, u16 Anzahl, je Seite UTF-16-ID (u16 Länge) + 32 Byte Prüfsumme. */
    private fun pageOrder(b: ByteArray): List<String> = runCatching {
        val r = Reader(b)
        r.skip(32)
        val n = r.u16()
        List(n) { r.utf16u16().also { r.skip(32) } }
    }.getOrDefault(emptyList())

    private fun readPage(b: ByteArray, pens: Map<Int, String>): Page {
        val r = Reader(b)
        val layerOffset = r.at(0).u32()
        val width = r.at(22).u32()
        val height = r.at(26).u32()
        val strokes = ArrayList<Stroke>()
        runCatching {
            r.at(layerOffset)
            val layers = r.u16()
            r.u16()
            repeat(layers) {
                val start = r.pos
                val headerLen = r.u32()
                r.at(start + headerLen)
                val count = r.u32()
                repeat(count) {
                    val type = r.u8()
                    r.u16()
                    val len = r.u32()
                    val payloadStart = r.pos
                    if (type == 1) runCatching { readStroke(b, payloadStart, len - 32, pens) }.getOrNull()?.let { strokes += it }
                    r.at(payloadStart + len)
                }
                r.skip(32) // Prüfsumme der Ebene
            }
        }
        return Page(width, height, strokes)
    }

    /** Strichobjekt: Objektbasis (§3.5), dann eigener Teil mit Geometrie und flexiblen Feldern (§3.6). */
    private fun readStroke(b: ByteArray, start: Int, payloadLen: Int, pens: Map<Int, String>): Stroke? {
        val r = Reader(b).at(start)
        val baseLen = r.u32()
        val own = start + baseLen
        if (baseLen <= 0 || baseLen >= payloadLen) return null
        r.at(own)
        r.u32() // Länge des eigenen Teils
        r.u16()
        val flexOffset = r.u32()
        r.u8()
        val mask1 = r.u16()
        r.u8()
        val flexMask = r.u32()
        val n = r.u16()
        if (n < 1) return null
        // Geometrie: Start als f64, dann gepackte Deltas (1/32 Einheiten, Bit 15 = Vorzeichen)
        val xy = DoubleArray(n * 2)
        var x = r.f64(); var y = r.f64()
        xy[0] = x; xy[1] = y
        for (i in 1 until n) {
            x += unpack(r.u16()) / 32.0
            y += unpack(r.u16()) / 32.0
            xy[2 * i] = x; xy[2 * i + 1] = y
        }
        // Druck: f32 Start, dann Deltas in 1/4096
        val pressure = runCatching {
            val p = FloatArray(n)
            var q = r.f32().toDouble()
            p[0] = q.toFloat()
            for (i in 1 until n) { q += unpack(r.u16()) / 4096.0; p[i] = q.toFloat().coerceIn(0f, 1f) }
            p
        }.getOrNull()
        // Flexible Felder in aufsteigender Bit-Reihenfolge; nur sicher lesen, solange alle Felder davor bekannt sind
        var color = 0xFF000000.toInt()
        var size = 2.0
        var nameId = -1
        val known = mapOf(0x2 to 4, 0x4 to 4, 0x8 to 4, 0x80 to 4, 0x100 to 4, 0x400 to 4, 0x2000 to 4)
        r.at(own + flexOffset)
        var bit = 1
        while (bit <= 0x2000) {
            if (flexMask and bit != 0) {
                val sz = known[bit] ?: break // unbekanntes Feld: Rest nicht sicher lesbar
                when (bit) {
                    0x4 -> color = r.u32()
                    0x8 -> size = r.f32().toDouble()
                    0x80 -> nameId = r.u32()
                    else -> r.skip(sz)
                }
            }
            bit = bit shl 1
        }
        if (size.isNaN() || size <= 0 || size > 500) size = 2.0
        val name = pens[nameId].orEmpty()
        val kind = when {
            name.startsWith("Marker") || (name.isEmpty() && mask1 == 0x465) -> Kind.MARKER
            name.startsWith("Pencil") -> Kind.PENCIL
            name.startsWith("Brush") || name.startsWith("Fountain") || name.startsWith("Calligraphy") -> Kind.BRUSH
            else -> Kind.PEN
        }
        return Stroke(xy, pressure, color, size, kind)
    }

    private fun unpack(code: Int): Int = if (code and 0x8000 != 0) -(code and 0x7FFF) else (code and 0x7FFF)

    private class Reader(val b: ByteArray) {
        var pos = 0
        fun at(p: Int) = apply { pos = p }
        fun skip(n: Int) { pos += n }
        fun u8(): Int = (b[pos++].toInt() and 0xFF)
        fun u16(): Int = u8() or (u8() shl 8)
        fun u32(): Int = u16() or (u16() shl 16)
        fun u64(): Long = (u32().toLong() and 0xFFFFFFFFL) or (u32().toLong() shl 32)
        fun f32(): Float = java.lang.Float.intBitsToFloat(u32())
        fun f64(): Double = java.lang.Double.longBitsToDouble(u64())
        fun utf16u16(): String { val n = u16(); return String(CharArray(n) { u16().toChar() }) }
    }
}
