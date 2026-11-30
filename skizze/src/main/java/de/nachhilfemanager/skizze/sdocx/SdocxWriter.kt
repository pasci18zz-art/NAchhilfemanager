package de.nachhilfemanager.skizze.sdocx

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Ein Strich in Samsung-Notes-Seiteneinheiten (eine Standardseite ist 720 × 1018 Einheiten).
 *
 * [xy] enthält Paare (x, y). [color] ist ARGB, [size] die Stiftbreite in Seiteneinheiten.
 * Samsung Notes zeichnet den Strich als normalen „Stift“ (InkPen2) – in Samsung Notes ist er also ein
 * echtes Stiftobjekt: auswählbar, verschiebbar, radierbar.
 */
class SdocxStroke(
    val xy: DoubleArray,
    val size: Double,
    val color: Int,
    val pen: SdocxPen = SdocxPen.PEN,
    /** Als Form markieren (wie Samsungs eigene „Auto-Formen“) – experimentell. */
    val shape: Boolean = false,
) {
    init {
        require(xy.size % 2 == 0) { "xy muss Paare enthalten" }
    }

    val pointCount: Int get() = xy.size / 2
    fun x(i: Int) = xy[i * 2]
    fun y(i: Int) = xy[i * 2 + 1]
}

/**
 * Samsung-Notes-Stifte, die geschrieben werden können (beide von drawconvert auf einem Gerät geprüft).
 * [nameId]/[settingId] sind die IDs in der String-Tabelle von note.note, [flex2000] der Stiftparameter (§3.7).
 */
enum class SdocxPen(
    val samsungName: String,
    val nameId: Int,
    val setting: String,
    val settingId: Int,
    val flex2000: Float,
    /** Masken des Strich-Datensatzes wie in den Samsung-Beispielen (§3.6, §3.7). */
    val mask1: Int,
    val flexMask: Int,
) {
    /** „Stift“ (InkPen2) */
    PEN("com.samsung.android.sdk.pen.pen.preload.InkPen2", 0, "9;", 1, 0.33f, 0x0425, 0x258E),
    /** „Bleistift“ (Pencil2) – mit Körnung, deckt höchstens ca. 73 % */
    PENCIL("com.samsung.android.sdk.pen.pen.preload.Pencil2", 2, "15;", 3, java.lang.Float.intBitsToFloat(0x3EF15AE4), 0x0425, 0x258E),
    /** „Textmarker“ (Marker3) – durchsichtig über die Farbe (Alpha), wie Samsungs eigener Textmarker */
    MARKER("com.samsung.android.sdk.pen.pen.preload.Marker3", 4, "5;", 5, 2f, 0x0465, 0x248E);

    /** Rand des gezeichneten Bereichs (§8): InkPen2 gemessen, die anderen wie BrushPen angenommen. */
    fun pad(size: Double) = if (this == PEN) size / 2 + 4 else size + 4
}

/**
 * Schreibt Samsung-Notes-Dateien (`.sdocx`) mit echten Stiftstrichen.
 *
 * Das Format ist nicht offiziell dokumentiert. Dieser Writer ist eine Kotlin-Portierung des Writers aus
 * „drawconvert“ (https://github.com/AZP3001/drawconvert, MIT-Lizenz, © 2026 AZP3001 und
 * © 2026 Dietrich contributors), dessen Layout aus echten Samsung-Notes-Dateien rekonstruiert und auf einem
 * Galaxy-Gerät geprüft wurde. Feldnamen und Abschnittsnummern (§) beziehen sich auf dessen FORMAT.md.
 *
 * Aufbau: ZIP mit `pageIdInfo.dat`, einer Seite mit den Strichen, einer leeren Seite (wie Samsung Notes sie
 * anlegt), `media/mediaInfo.dat`, `note.note` und `end_tag.bin`, gefolgt von einer zweiten Kopie des End-Tags
 * hinter dem ZIP. Alle Objekte, Ebenen, Seiten und die Notiz tragen die SHA-256-Prüfsummen, die die App erwartet.
 */
object SdocxWriter {

    const val PAGE_WIDTH = 720
    const val PAGE_HEIGHT = 1018
    const val MAX_STROKE_POINTS = 65535
    const val MAX_STROKES = 20000

    /** Höchster Punktabstand in Seiteneinheiten (S-Pen-Striche in Samsung Notes: ca. 0,6–1). */
    const val MAX_SEGMENT = 2.0
    const val MIN_PEN_SIZE = 0.3
    const val MAX_PEN_SIZE = 100.0

    private const val FORMAT_VERSION = 4000
    private const val NOTE_VERTICAL_PADDING = 16
    private const val NOTE_HEADER_FLAGS = 0x00000008
    private const val NOTE_PROPERTY_FLAGS = 0x000C8E80
    private const val MEDIA_INFO_VERSION = 5500
    private const val UUID_EPOCH = 0x01B21DD213814000L

    /** Schlüssel, mit dem Samsung Notes Striche als Form („Auto-Form“) kennzeichnet (§3.5). */
    private const val SHAPE_KEY = "extra_key_stroke_shape"
    private const val PEN_TILT = 0.506f
    private const val PEN_ORIENTATION = -1.571f

    /**
     * InkPen2 ignoriert den Druck, wird aber bei schneller Bewegung schmaler. Bei höchstens 0,1 Einheiten/ms
     * behält er auf ganzer Länge die volle Stiftbreite (§8) – deshalb werden die Zeitstempel so geschrieben.
     * So sieht der Strich in Samsung Notes genau so aus wie in dieser App.
     */
    private const val PEN_SPEED = 0.1
    private const val STROKE_GAP_MS = 150L

    private val PAGE_FOOTER = "Page for SAMSUNG S-Pen SDK".toByteArray(Charsets.US_ASCII)
    private val END_TAG_FOOTER = "Document for S-Pen SDK".toByteArray(Charsets.US_ASCII)

    // Byte-genaue Bausteine von Titel-/Text-Objekten und der Stiftinfo aus Samsung-Notes-Dateien (§4)
    private val TEXT_BASE_PREFIX = b64("aQAAAAAAAAAAAAK/AQQAAAAAoA8AACQA")
    private val TEXT_SHAPE_BASE = b64("QgAAAAYAGwAAAAEAAQwAAAAABAAAAAAAAAAAEwAAAAEAAgAAAP8AAAAAAAAAAAAAAAAMAAAAAAAAAAAAAAAAAAAA")
    private val TITLE_SHAPE_HEADER = b64("hwAAAAcAPgAAAAEEBAEAAAAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
    private val BODY_SHAPE_TEXT = b64(
        "xAAAAAcAPgAAAAEEBAEgAAAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACBAAAAAAAAAAIAAAAYAAMAAAAA" +
            "AAAAAAAAAAEAAAAAAHBBAAAAABgAAQAAAAAAAAAAAAAAAQAAACUlJf8AAAAAAQAAABQAAwAAAAAAAAABAAAAAAAAAAAAAAAAAIBBAAAgQQAA" +
            "gEEAACBBAAIA/////wEAAAAAAAAAAAAAAAAAAAAAAAAAAg==",
    )
    private val TEXT_OBJECT_TRAILER = b64("DwAAAAIAAAAAAAEAAgAA")
    private val CURRENT_PEN_INFO = b64(
        "zgAAAC8AYwBvAG0ALgBzAGEAbQBzAHUAbgBnAC4AYQBuAGQAcgBvAGkAZAAuAHMAZABrAC4AcABlAG4ALgBwAGUAbgAuAHAAcgBlAGwAbwBh" +
            "AGQALgBJAG4AawBQAGUAbgAyAKIjgT8AAAD/AQAAAAAAAAAAAAUAAAABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAIA/" +
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAFAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    )

    /** Erzeugt die IDs (UUID v1). Austauschbar, damit Tests byte-genau vergleichen können. */
    fun interface IdSource {
        fun uuid(micros: Long): String
    }

    class Entry(val name: String, val data: ByteArray)

    class Built(
        val entries: List<Entry>,
        val trailer: ByteArray,
        val drawnRect: DoubleArray?,
    ) {
        /** ZIP mit unkomprimierten Einträgen (für Tests). */
        fun storedBytes(): ByteArray = zip(entries.map { ZipMember(it.name, it.data, null) }, trailer)

        /** ZIP mit Deflate-komprimierten Einträgen – so speichert Samsung Notes selbst. */
        fun deflatedBytes(): ByteArray = zip(entries.map { ZipMember(it.name, it.data, deflateRaw(it.data)) }, trailer)
    }

    /**
     * Baut eine Samsung-Notes-Notiz.
     *
     * @param strokes Striche in Seiteneinheiten; Punkte höchstens [MAX_SEGMENT] auseinander (siehe [densify]).
     * @param nowMicros Speicherzeitpunkt in Mikrosekunden seit 1970.
     */
    fun build(
        title: String,
        pageWidth: Int,
        pageHeight: Int,
        background: Int,
        strokes: List<SdocxStroke>,
        nowMicros: Long = System.currentTimeMillis() * 1000L,
        ids: IdSource = RandomIds,
        markShapes: Boolean = false,
    ): Built = buildPages(title, pageWidth, pageHeight, background, listOf(strokes), nowMicros, ids, markShapes)

    /**
     * Wie [build], aber mit mehreren Seiten: [pages] enthält je Seite ihre Striche (Koordinaten relativ zur Seite).
     * Seiten ohne Striche bleiben leer. Dahinter folgt wie bei Samsung eine leere Seite.
     */
    fun buildPages(
        title: String,
        pageWidth: Int,
        pageHeight: Int,
        background: Int,
        pages: List<List<SdocxStroke>>,
        nowMicros: Long = System.currentTimeMillis() * 1000L,
        ids: IdSource = RandomIds,
        markShapes: Boolean = false,
    ): Built {
        val strokes = pages.flatten()
        require(strokes.isNotEmpty()) { "Keine Striche" }
        require(strokes.size <= MAX_STROKES) { "Zu viele Striche (${strokes.size})" }
        val now = nowMicros
        val durations = strokes.map { s ->
            var ms = 0L
            for (i in 1 until s.pointCount) ms += stepMs(s.x(i - 1), s.y(i - 1), s.x(i), s.y(i))
            ms + STROKE_GAP_MS
        }
        var penDown = now - durations.sum() * 1000L
        var i = 0
        val contentPages = pages.map { pageStrokes ->
            val objects = pageStrokes.map { stroke ->
                val obj = packStrokeObject(stroke, ids.uuid(penDown), now - (strokes.size - i), penDown, pageWidth, pageHeight, markShapes && stroke.shape)
                penDown += durations[i] * 1000L
                i++
                obj
            }
            buildPage(ids.uuid(now), pageWidth, pageHeight, background, objects, now, ids)
        }
        val blankPage = buildPage(ids.uuid(now), PAGE_WIDTH, PAGE_HEIGHT, background, emptyList(), now, ids)
        val allPages = contentPages + blankPage
        val pens = buildList {
            add(SdocxPen.PEN)
            if (strokes.any { it.pen == SdocxPen.PENCIL }) add(SdocxPen.PENCIL)
            if (strokes.any { it.pen == SdocxPen.MARKER }) add(SdocxPen.MARKER)
        }
        val note = buildNoteFile(title, allPages, now, ids, pens)
        val noteWidth = allPages.maxOf { it.width }
        val noteHeight = allPages.sumOf { it.height } + NOTE_VERTICAL_PADDING
        val endTag = buildEndTag(noteWidth, noteHeight, now, now)
        val trailer = buildEndTag(noteWidth, noteHeight, now, now / 1000L)
        val entries = buildList {
            add(Entry("pageIdInfo.dat", buildPageIdInfo(note.hash, allPages)))
            allPages.forEach { add(Entry(it.id + ".page", it.data)) }
            add(Entry("media/mediaInfo.dat", buildMediaInfo()))
            add(Entry("note.note", note.data))
            add(Entry("end_tag.bin", endTag))
        }
        return Built(entries, trailer, contentPages[0].drawnRect)
    }

    /** Fügt Zwischenpunkte ein, sodass benachbarte Punkte höchstens [maxStep] Einheiten auseinanderliegen. */
    fun densify(xy: DoubleArray, maxStep: Double = MAX_SEGMENT): DoubleArray {
        val n = xy.size / 2
        if (n == 0) return xy
        val out = DoubleList(xy.size)
        out.add(xy[0]); out.add(xy[1])
        for (i in 1 until n) {
            val ax = xy[(i - 1) * 2]; val ay = xy[(i - 1) * 2 + 1]
            val bx = xy[i * 2]; val by = xy[i * 2 + 1]
            val steps = max(1, ceil(Math.hypot(bx - ax, by - ay) / maxStep).toInt())
            for (k in 1..steps) {
                val t = k.toDouble() / steps
                out.add(ax + (bx - ax) * t); out.add(ay + (by - ay) * t)
            }
        }
        return out.toArray()
    }

    // -----------------------------------------------------------------------------------------
    // Strichobjekt (§3.4–3.6)
    // -----------------------------------------------------------------------------------------

    private class PackedObject(val data: ByteArray, val hash: ByteArray, val rect: DoubleArray, val pad: Double)

    private fun stepMs(ax: Double, ay: Double, bx: Double, by: Double): Long =
        Math.round(Math.hypot(bx - ax, by - ay) / PEN_SPEED).coerceIn(1L, 0xFFFFL)

    /** Gepacktes Delta: Bit 15 Vorzeichen, Bits 14…0 Betrag in 1/32 Einheiten. */
    private fun packDelta(value: Double): Pair<Int, Double> {
        val magnitude = min(0x7FFFL, Math.round(abs(value) * 32)).toInt()
        val code = (if (value < 0) 0x8000 else 0) or magnitude
        return code to (if (value < 0) -magnitude else magnitude) / 32.0
    }

    private fun packStrokeObject(
        stroke: SdocxStroke,
        objectId: String,
        saveTime: Long,
        penDownMicros: Long,
        pageWidth: Int,
        pageHeight: Int,
        markShape: Boolean = false,
    ): PackedObject {
        val n = stroke.pointCount
        require(n in 2..MAX_STROKE_POINTS) { "Strich mit $n Punkten" }
        val size = stroke.size.coerceIn(MIN_PEN_SIZE, MAX_PEN_SIZE)
        val geometry = ByteWriter()
        var qx = stroke.x(0); var qy = stroke.y(0)
        var minX = qx; var minY = qy; var maxX = qx; var maxY = qy
        geometry.f64(qx).f64(qy)
        val decoded = DoubleArray(n * 2)
        decoded[0] = qx; decoded[1] = qy
        for (i in 1 until n) {
            // Samsung rundet gegen die bereits rekonstruierte Position – Fehler wachsen so nicht an
            val (cx, vx) = packDelta(stroke.x(i) - qx)
            val (cy, vy) = packDelta(stroke.y(i) - qy)
            geometry.u16(cx).u16(cy)
            qx += vx; qy += vy
            decoded[i * 2] = qx; decoded[i * 2 + 1] = qy
            minX = min(minX, qx); maxX = max(maxX, qx); minY = min(minY, qy); maxY = max(maxY, qy)
        }
        // Druck: InkPen2 ignoriert ihn, geschrieben wird konstant 1 (Deltas in 1/4096-Schritten)
        var qp = 1.0f.toDouble()
        geometry.f32(qp.toFloat())
        for (i in 1 until n) {
            val steps = Math.round((1.0 - qp) * 4096)
                .coerceIn(ceil(-qp * 4096).toLong(), floor((1 - qp) * 4096).toLong())
            geometry.u16((if (steps < 0) 0x8000 else 0) or min(0x7FFFL, abs(steps)).toInt())
            qp += steps / 4096.0
        }
        // Zeitstempel: t0 = 0, dann Δt in ms
        geometry.i32(0)
        var duration = 0L
        for (i in 1 until n) {
            val dt = stepMs(decoded[(i - 1) * 2], decoded[(i - 1) * 2 + 1], decoded[i * 2], decoded[i * 2 + 1])
            geometry.u16(dt.toInt())
            duration += dt
        }
        geometry.f32(PEN_TILT); repeat(n - 1) { geometry.u16(0) }
        geometry.f32(PEN_ORIENTATION); repeat(n - 1) { geometry.u16(0) }
        geometry.u16(2)
        val geometryBytes = geometry.toByteArray()

        val pen = stroke.pen
        // Flexible Felder in aufsteigender Bit-Reihenfolge (§3.6)
        val flexible = ByteWriter()
        val fm = pen.flexMask
        if (fm and 0x2 != 0) flexible.u32(pen.settingId)
        if (fm and 0x4 != 0) flexible.u32(stroke.color)
        if (fm and 0x8 != 0) flexible.f32(size.toFloat())
        if (fm and 0x80 != 0) flexible.u32(pen.nameId)
        if (fm and 0x100 != 0) flexible.f32(size.toFloat())
        if (fm and 0x400 != 0) flexible.u32(1)
        if (fm and 0x2000 != 0) flexible.f32(pen.flex2000)
        val flexibleBytes = flexible.toByteArray()
        val flexibleOffset = 20 + geometryBytes.size

        val own = ByteWriter()
        own.u32(flexibleOffset + flexibleBytes.size).u16(1).u32(flexibleOffset)
            .u8(2).u16(pen.mask1).u8(4).u32(pen.flexMask).u16(n)
            .bytes(geometryBytes).bytes(flexibleBytes)

        val rect = doubleArrayOf(minX, minY, maxX, maxY)
        // Objektbasis (§3.5); als Form markiert zusätzlich Drehung (0x1) und Zusatzdaten (0x20)
        val baseFlex = ByteWriter()
        if (markShape) {
            val key = (SHAPE_KEY + "\u0000").toByteArray(Charsets.US_ASCII)
            baseFlex.f32(0f)
            baseFlex.u8(2).u16(1).u16(key.size).bytes(key).u32(1)
        }
        baseFlex.u64(penDownMicros + duration * 1000L).u32(pageWidth).u32(pageHeight)
        val baseFlexBytes = baseFlex.toByteArray()
        val baseFlexMask = if (markShape) 0x6021 else 0x6000
        val base = ByteWriter()
        base.u32(105 + baseFlexBytes.size).u16(0).u32(105).u8(2).u16(0x01BF).u8(4).u32(baseFlexMask).u32(FORMAT_VERSION)
            .u16(36).bytes(objectId.toByteArray(Charsets.UTF_8)).u64(saveTime)
        rect.forEach { base.f64(it) }
        base.u32(0).u8(0).bytes(baseFlexBytes)

        val payload = base.toByteArray() + own.toByteArray()
        val hash = identityHash(objectId, saveTime)
        val obj = ByteWriter()
        obj.u8(1).u16(0).u32(payload.size + 32).bytes(payload).bytes(hash)
        return PackedObject(obj.toByteArray(), hash, rect, pen.pad(size))
    }

    // -----------------------------------------------------------------------------------------
    // Ebene und Seite (§3.1–3.3, §3.8)
    // -----------------------------------------------------------------------------------------

    private class Layer(val data: ByteArray, val hash: ByteArray)

    private class Page(val id: String, val data: ByteArray, val hash: ByteArray, val width: Int, val height: Int, val drawnRect: DoubleArray?)

    private fun buildLayerSection(objects: List<PackedObject>, layerOffset: Int, now: Long, ids: IdSource): Layer {
        val layerId = ids.uuid(now)
        val extra = ByteWriter().utf16u16(layerId).u64(now).toByteArray()
        val layer = ByteWriter()
        layer.u16(1).u16(0)
        layer.u32(16 + extra.size).u32(layerOffset + 4 + 16).bytes(byteArrayOf(1, 2, 1, 0x18)).u32(0).bytes(extra).u32(objects.size)
        objects.forEach { layer.bytes(it.data) }
        val hashInput = ByteWriter()
        objects.forEach { hashInput.bytes(it.hash) }
        hashInput.bytes(identityHash(layerId, now))
        val layerHash = sha256(hashInput.toByteArray())
        layer.bytes(layerHash)
        return Layer(layer.toByteArray(), layerHash)
    }

    private fun buildPage(
        pageId: String,
        width: Int,
        height: Int,
        background: Int,
        objects: List<PackedObject>,
        now: Long,
        ids: IdSource,
    ): Page {
        val propertyOffset = 0x80
        var drawnRect: DoubleArray? = null
        for (o in objects) {
            val p = o.pad // InkPen2: halbe Breite + 4 Einheiten, Pencil2: Breite + 4
            val r = doubleArrayOf(o.rect[0] - p, o.rect[1] - p, o.rect[2] + p, o.rect[3] + p)
            drawnRect = drawnRect?.let {
                doubleArrayOf(min(it[0], r[0]), min(it[1], r[1]), max(it[2], r[2]), max(it[3], r[3]))
            } ?: r
        }
        val propertyMask = 0x70 or (if (drawnRect != null) 0x01 else 0)
        val page = ByteWriter()
        page.zeros(18).u32(0).u32(width).u32(height).u32(0).u32(0).utf16u16(pageId).u64(now)
            .u32(FORMAT_VERSION).u32(FORMAT_VERSION)
        page.zeros(propertyOffset - page.size)
        drawnRect?.forEach { page.f64(it) }
        page.u32(2).u32(background).u32(width)
        val layerOffset = page.size
        val layer = buildLayerSection(objects, layerOffset, now, ids)
        page.bytes(layer.data)
        val bytes = page.toByteArray()
        patchU32(bytes, 0, layerOffset)
        patchU32(bytes, 4, propertyOffset)
        bytes[8] = 4
        patchU32(bytes, 9, 0)
        bytes[13] = 4
        patchU32(bytes, 14, propertyMask)
        val pageHash = sha256(layer.hash + identityHash(pageId, now))
        return Page(pageId, bytes + pageHash + PAGE_FOOTER, pageHash, width, height, drawnRect)
    }

    // -----------------------------------------------------------------------------------------
    // note.note (§4)
    // -----------------------------------------------------------------------------------------

    private class NoteFile(val data: ByteArray, val hash: ByteArray)

    private fun buildTitleTextCommon(title: String): ByteArray {
        val cps = title.codePoints().limit(240).toArray()
        val text = String(cps, 0, cps.size)
        val w = ByteWriter()
        w.u32(text.length)
        text.forEach { w.u16(it.code) }
        w.u32(0)
        if (text.isNotEmpty()) w.u32(1).u16(20).u32(6).u32(0).u32(1).u32(0).u32(0) else w.u32(0)
        floatArrayOf(0f, 7.5f, 0f, 7.5f).forEach { w.f32(it) }
        w.u8(0).u16(0).u32(0).u32(0)
        return w.toByteArray()
    }

    private fun buildTextObject(objectId: String, time: Long, shapeText: ByteArray): ByteArray {
        val base = ByteWriter().bytes(TEXT_BASE_PREFIX).bytes(objectId.toByteArray(Charsets.UTF_8)).u64(time).zeros(37)
        return base.toByteArray() + TEXT_SHAPE_BASE + shapeText + TEXT_OBJECT_TRAILER
    }

    private fun buildTitleShape(title: String): ByteArray {
        val common = buildTitleTextCommon(title)
        val head = TITLE_SHAPE_HEADER.copyOf()
        patchU32(head, 0, head.size + 4 + common.size)
        return ByteWriter().bytes(head).u32(common.size).bytes(common).toByteArray()
    }

    private fun buildStringIdBlock(entries: List<Pair<Int, String>>): ByteArray {
        val body = ByteWriter().u16(entries.size)
        entries.forEach { (id, value) -> body.i32(id).utf16u16(value) }
        val bytes = body.toByteArray()
        return ByteWriter().u32(bytes.size).bytes(bytes).toByteArray()
    }

    private fun buildNoteFile(title: String, pages: List<Page>, now: Long, ids: IdSource, pens: List<SdocxPen>): NoteFile {
        val width = pages.maxOf { it.width }
        val height = pages.sumOf { it.height } + NOTE_VERTICAL_PADDING
        val titleObject = buildTextObject(ids.uuid(now), now, buildTitleShape(title))
        val bodyObject = buildTextObject(ids.uuid(now), now, BODY_SHAPE_TEXT)
        val data = ByteWriter()
        data.zeros(4).u8(4).u32(NOTE_HEADER_FLAGS).u8(4).u32(NOTE_PROPERTY_FLAGS).u32(FORMAT_VERSION).utf16u16("").u32(1)
        data.u64(now).u64(now).u32(width).u32(height).u32(0).u32(NOTE_VERTICAL_PADDING).u32(FORMAT_VERSION)
        data.u32(titleObject.size).bytes(titleObject).u32(bodyObject.size).bytes(bodyObject)
        data.u32(pages[0].width).u32(pages[0].height) // Kopf-Flag 0x8: Seitengröße
        val optionalOffset = data.size
        // String-Tabelle mit absteigenden IDs, wie Samsung sie schreibt: (3,"15;") (2,Pencil2) (1,"9;") (0,InkPen2)
        val strings = pens.flatMap { listOf(it.settingId to it.setting, it.nameId to it.samsungName) }.sortedByDescending { it.first }
        data.i32(0).i32(-1).u64(0).bytes(buildStringIdBlock(strings)).i32(0).bytes(CURRENT_PEN_INFO).i32(2).i32(2)
        val full = data.toByteArray()
        patchU32(full, 0, optionalOffset)
        val hash = sha256(full)
        return NoteFile(full + hash, hash)
    }

    // -----------------------------------------------------------------------------------------
    // pageIdInfo.dat, mediaInfo.dat, end_tag.bin (§5–7)
    // -----------------------------------------------------------------------------------------

    private fun buildPageIdInfo(noteHash: ByteArray, pages: List<Page>): ByteArray {
        val w = ByteWriter().bytes(noteHash.copyOf(32)).u16(pages.size)
        pages.forEach { w.utf16u16(it.id).bytes(it.hash) }
        return w.toByteArray()
    }

    private fun buildMediaInfo(): ByteArray =
        ByteWriter().u32(MEDIA_INFO_VERSION).u16(0).bytes("EOFX".toByteArray(Charsets.US_ASCII)).toByteArray()

    /** Samsung speichert die Anzeigezeiten in end_tag.bin in µs, in der Kopie hinter dem ZIP in ms. */
    private fun buildEndTag(width: Int, height: Int, now: Long, displayTime: Long): ByteArray {
        val p = ByteWriter()
        p.i32(FORMAT_VERSION).utf16u16("").u64(now).i32(0).utf16u16("").i32(width).f32(height.toFloat()).utf16u16("")
        p.i32(-1).i32(-1).utf16u16("").i32(FORMAT_VERSION).u64(now).i32(0).u16(0).u16(0).utf16u16("")
        p.i32(0).i32(0).u64(displayTime).u64(displayTime).u64(0).utf16u16("")
        p.i32(2).i32(2).u64(-1L).i32(0).i32(0).utf16u32("").bytes(END_TAG_FOOTER)
        val bytes = p.toByteArray()
        return ByteWriter().u16(bytes.size).bytes(bytes).toByteArray()
    }

    // -----------------------------------------------------------------------------------------
    // ZIP (klassisch, ohne Datendeskriptoren – wie Samsung Notes)
    // -----------------------------------------------------------------------------------------

    private class ZipMember(val name: String, val data: ByteArray, val packed: ByteArray?)

    private fun zip(members: List<ZipMember>, trailingFooter: ByteArray): ByteArray {
        val locals = ByteWriter()
        val central = ByteWriter()
        for (m in members) {
            val name = m.name.toByteArray(Charsets.UTF_8)
            val crc = CRC32().apply { update(m.data) }.value
            val body = m.packed ?: m.data
            val method = if (m.packed != null) 8 else 0
            val offset = locals.size
            locals.u32(0x04034B50).u16(20).u16(0x0800).u16(method).u16(0).u16(0x0021)
                .u32(crc).u32(body.size).u32(m.data.size).u16(name.size).u16(0).bytes(name).bytes(body)
            central.u32(0x02014B50).u16(20).u16(20).u16(0x0800).u16(method).u16(0).u16(0x0021)
                .u32(crc).u32(body.size).u32(m.data.size).u16(name.size).u16(0).u16(0).u16(0).u16(0).u32(0).u32(offset).bytes(name)
        }
        val centralBytes = central.toByteArray()
        val end = ByteWriter()
        end.u32(0x06054B50).u16(0).u16(0).u16(members.size).u16(members.size).u32(centralBytes.size).u32(locals.size).u16(0)
        return locals.toByteArray() + centralBytes + end.toByteArray() + trailingFooter
    }

    private fun deflateRaw(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        try {
            deflater.setInput(data)
            deflater.finish()
            val out = ByteWriter()
            val buf = ByteArray(16 * 1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                out.bytes(buf, n)
            }
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    // -----------------------------------------------------------------------------------------
    // Hilfsfunktionen
    // -----------------------------------------------------------------------------------------

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    /** Objekt-, Ebenen- und Seitenprüfsummen: SHA-256 über ID + Zeitstempel als Dezimalzahl (§2). */
    fun identityHash(id: String, time: Long): ByteArray = sha256((id + time.toString()).toByteArray(Charsets.UTF_8))

    private fun patchU32(array: ByteArray, offset: Int, value: Int) {
        array[offset] = value.toByte()
        array[offset + 1] = (value ushr 8).toByte()
        array[offset + 2] = (value ushr 16).toByte()
        array[offset + 3] = (value ushr 24).toByte()
    }

    private fun b64(value: String): ByteArray = java.util.Base64.getDecoder().decode(value)

    /** Zeitbasierte UUID (v1) wie die IDs von Samsung Notes; [micros] ist der Zeitpunkt in µs. */
    fun uuidV1(micros: Long, jitter: Int, clockSeq: Int, node: ByteArray): String {
        val ticks = micros * 10L + UUID_EPOCH + jitter
        val timeLow = ticks and 0xFFFFFFFFL
        val timeMid = (ticks ushr 32) and 0xFFFFL
        val timeHi = ((ticks ushr 48) and 0x0FFFL) or 0x1000L
        val clock = (clockSeq and 0x3FFF) or 0x8000
        val nodeHex = node.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        return "%08x-%04x-%04x-%04x-%s".format(timeLow, timeMid, timeHi, clock, nodeHex)
    }

    object RandomIds : IdSource {
        private val random = SecureRandom()
        override fun uuid(micros: Long): String {
            val node = ByteArray(6).also { random.nextBytes(it) }
            node[0] = (node[0].toInt() or 1).toByte() // Multicast-Bit: zufällige Knoten-ID
            return uuidV1(micros, random.nextInt(10), random.nextInt(0x3FFF), node)
        }
    }
}

/** Little-Endian-Puffer für das Binärformat. */
internal class ByteWriter {
    private var buf = ByteArray(256)
    var size = 0
        private set

    private fun ensure(extra: Int) {
        if (size + extra > buf.size) buf = buf.copyOf(max(buf.size * 2, size + extra))
    }

    fun u8(v: Int) = apply { ensure(1); buf[size++] = v.toByte() }
    fun u16(v: Int) = apply { u8(v); u8(v ushr 8) }
    fun u32(v: Int) = apply { u8(v); u8(v ushr 8); u8(v ushr 16); u8(v ushr 24) }
    fun u32(v: Long) = u32(v.toInt())
    fun i32(v: Int) = u32(v)
    fun u64(v: Long) = apply { for (i in 0 until 8) u8((v ushr (8 * i)).toInt()) }
    fun f32(v: Float) = u32(java.lang.Float.floatToRawIntBits(v))
    fun f64(v: Double) = u64(java.lang.Double.doubleToRawLongBits(v))
    fun zeros(n: Int) = apply { repeat(n) { u8(0) } }
    fun bytes(b: ByteArray, length: Int = b.size) = apply {
        ensure(length); System.arraycopy(b, 0, buf, size, length); size += length
    }

    /** `str16`: u16-Zeichenzahl + UTF-16LE. */
    fun utf16u16(s: String) = apply { u16(s.length); s.forEach { u16(it.code) } }

    /** `str32`: u32-Zeichenzahl + UTF-16LE. */
    fun utf16u32(s: String) = apply { u32(s.length); s.forEach { u16(it.code) } }

    fun toByteArray(): ByteArray = buf.copyOf(size)
}

internal class DoubleList(capacity: Int = 64) {
    private var data = DoubleArray(max(capacity, 4))
    var size = 0
        private set

    fun add(v: Double) {
        if (size == data.size) data = data.copyOf(size * 2)
        data[size++] = v
    }

    fun toArray(): DoubleArray = data.copyOf(size)
}
