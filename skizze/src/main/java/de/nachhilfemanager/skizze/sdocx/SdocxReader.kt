package de.nachhilfemanager.skizze.sdocx

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * Liest Samsung-Notes-Dateien (`.sdocx`): Seiten mit ihren Stiftstrichen (Position, Druck, Zeit, Farbe, Breite,
 * Stiftart) und die Papier-Datei (Samsung legt Vorlagen als PDF/Bild in `media/` ab).
 *
 * Gegenstück zu [SdocxWriter], gleiche Feldbedeutungen (§ = FORMAT.md von drawconvert). Der Reader ist bewusst
 * nachsichtig: Unbekannte Objektarten (Text, Bilder, Formen-Zusatzdaten) werden übersprungen, ein Strich mit
 * unbekannten Feldern behält, was davor lesbar war (Farbe fehlt = deckend schwarz, wie bei Samsung).
 */
object SdocxReader {

    enum class Kind { PEN, PENCIL, MARKER, BRUSH, FOUNTAIN, OBLIQUE }

    class Stroke(
        val xy: DoubleArray,
        val pressure: FloatArray?,
        /** Zeitabstand zum vorigen Punkt in ms (Index 0 = 0), null wenn nicht lesbar. */
        val dt: IntArray?,
        val color: Int,
        val size: Double,
        val kind: Kind,
        /** Samsungs Stiftname ohne Paket, z. B. „InkPen2“ (leer, wenn unbekannt). */
        val penName: String = "",
    )

    class Page(val width: Int, val height: Int, val strokes: List<Stroke>)

    /** Notiz mit Seiten und – falls vorhanden – dem Papier (Dateiname, Inhalt). */
    class Note(val pages: List<Page>, val paperName: String?, val paper: ByteArray?)

    /** Alle Seiten in der Reihenfolge der Notiz. */
    fun read(bytes: ByteArray): List<Page> = readNote(bytes).pages

    fun readNote(bytes: ByteArray): Note {
        val entries = HashMap<String, ByteArray>()
        val media = ArrayList<Pair<String, ByteArray>>()
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name
                // Nur, was gebraucht wird, mit Größengrenze gegen Zip-Bomben
                val isPaper = name.startsWith("media/") && PAPER_TYPES.any { name.endsWith(it, ignoreCase = true) }
                val wanted = name == "pageIdInfo.dat" || name == "note.note" || name.endsWith(".page") || isPaper
                if (e.isDirectory || !wanted) continue
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val r = z.read(buf); if (r < 0) break
                    out.write(buf, 0, r)
                    total += r
                    require(total <= MAX_UNPACKED) { "Datei ist zu groß" }
                }
                if (isPaper) media += name.substringAfterLast('/') to out.toByteArray() else entries[name] = out.toByteArray()
            }
        }
        require(entries.isNotEmpty()) { "Keine Samsung-Notes-Datei" }
        val order = entries["pageIdInfo.dat"]?.let { pageOrder(it) }.orEmpty()
        val names = order.map { "$it.page" }.filter { it in entries }
            .ifEmpty { entries.keys.filter { it.endsWith(".page") }.sorted() }
        require(names.isNotEmpty()) { "Keine Seiten gefunden" }
        val pens = entries["note.note"]?.let { penNames(it) }.orEmpty()
        // Papier: bevorzugt eine Datei mit „Papier“/„paper“/„template“ im Namen, sonst die einzige PDF
        val paper = media.firstOrNull { (n, _) -> PAPER_WORDS.any { n.contains(it, ignoreCase = true) } }
            ?: media.singleOrNull { (n, _) -> n.endsWith(".pdf", ignoreCase = true) }
        return Note(names.map { readPage(entries.getValue(it), pens) }, paper?.first, paper?.second)
    }

    private val PAPER_TYPES = listOf(".pdf", ".png", ".jpg", ".jpeg")
    private val PAPER_WORDS = listOf("papier", "paper", "template", "vorlage")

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
            if (b[i] == needle[0] && needle.indices.all { b[i + it] == needle[it] }) {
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

    /** Größe der flexiblen Felder (§3.6) in Bytes, aufsteigend nach Bit. */
    private val FLEX_SIZES = mapOf(
        0x2 to 4, 0x4 to 4, 0x8 to 4, 0x10 to 1, 0x80 to 4, 0x100 to 4, 0x200 to 4, 0x400 to 4, 0x800 to 4,
        0x1000 to 4, 0x2000 to 4, 0x4000 to 2, 0x8000 to 4, 0x10000 to 2, 0x20000 to 4,
    )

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
        val mask1 = r.varmask()
        val flexMask = r.varmask()
        val n = r.u16()
        if (n < 1) return null
        val xy = DoubleArray(n * 2)
        var pressure: FloatArray? = null
        var dt: IntArray? = null
        if (mask1 and 0x1 != 0) {
            // Kompakt: Start als f64, dann gepackte Deltas (1/32 Einheiten, Bit 15 = Vorzeichen)
            var x = r.f64(); var y = r.f64()
            xy[0] = x; xy[1] = y
            for (i in 1 until n) {
                x += unpack(r.u16()) / 32.0
                y += unpack(r.u16()) / 32.0
                xy[2 * i] = x; xy[2 * i + 1] = y
            }
            pressure = runCatching {
                val p = FloatArray(n)
                var q = r.f32().toDouble()
                p[0] = q.toFloat().coerceIn(0f, 1f)
                for (i in 1 until n) { q += unpack(r.u16()) / 4096.0; p[i] = q.toFloat().coerceIn(0f, 1f) }
                p
            }.getOrNull()
            dt = runCatching {
                val t = IntArray(n)
                r.u32() // t0
                for (i in 1 until n) t[i] = r.u16()
                t
            }.getOrNull()
        } else {
            // Rohform: n × (f32 x, f32 y), n × f32 Druck, n × i32 Zeit
            for (i in 0 until n) { xy[2 * i] = r.f32().toDouble(); xy[2 * i + 1] = r.f32().toDouble() }
            pressure = runCatching { FloatArray(n) { r.f32().coerceIn(0f, 1f) } }.getOrNull()
            dt = runCatching {
                val abs = IntArray(n) { r.u32() }
                IntArray(n) { i -> if (i == 0) 0 else (abs[i] - abs[i - 1]).coerceIn(0, 0xFFFF) }
            }.getOrNull()
        }
        // Flexible Felder in aufsteigender Bit-Reihenfolge; ab einem unbekannten Feld ist der Rest nicht sicher lesbar
        var color = 0xFF000000.toInt()
        var size = 2.0
        var nameId = -1
        r.at(own + flexOffset)
        var bit = 1
        while (bit <= 0x20000) {
            if (flexMask and bit != 0) {
                val sz = FLEX_SIZES[bit] ?: break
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
            name.contains("Marker", ignoreCase = true) || (name.isEmpty() && mask1 == 0x465) -> Kind.MARKER
            name.contains("Pencil", ignoreCase = true) -> Kind.PENCIL
            name.contains("Oblique", ignoreCase = true) || name.contains("Calligraphy", ignoreCase = true) -> Kind.OBLIQUE
            name.contains("Fountain", ignoreCase = true) -> Kind.FOUNTAIN
            name.contains("Brush", ignoreCase = true) -> Kind.BRUSH
            else -> Kind.PEN
        }
        return Stroke(xy, pressure, dt, color, size, kind, name)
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
        /** Maske mit vorangestellter Byte-Länge (§3.6 „varmask“), z. B. `02 25 04` = 0x0425. */
        fun varmask(): Int {
            val len = u8()
            var v = 0
            for (i in 0 until len) { val byte = u8(); if (i < 4) v = v or (byte shl (8 * i)) }
            return v
        }
    }
}
