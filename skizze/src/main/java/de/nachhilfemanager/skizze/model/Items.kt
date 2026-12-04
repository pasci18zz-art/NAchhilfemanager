package de.nachhilfemanager.skizze.model

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Affine Abbildung x' = a·x + c·y + e, y' = b·x + d·y + f (wie android.graphics.Matrix). */
class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float) {
    fun mapX(x: Float, y: Float) = a * x + c * y + e
    fun mapY(x: Float, y: Float) = b * x + d * y + f

    fun apply(pts: FloatArray): FloatArray {
        val out = FloatArray(pts.size)
        for (i in 0 until pts.size / 2) {
            val x = pts[2 * i]; val y = pts[2 * i + 1]
            out[2 * i] = mapX(x, y); out[2 * i + 1] = mapY(x, y)
        }
        return out
    }

    /** Mittlerer Skalierungsfaktor (für Strichbreiten). */
    val scale: Float get() = sqrt(abs(a * d - b * c))

    /** Verkettung: erst [o], dann diese Abbildung. */
    operator fun times(o: Affine) = Affine(
        a * o.a + c * o.b, b * o.a + d * o.b,
        a * o.c + c * o.d, b * o.c + d * o.d,
        a * o.e + c * o.f + e, b * o.e + d * o.f + f,
    )

    fun values() = floatArrayOf(a, b, c, d, e, f)

    companion object {
        val IDENTITY = Affine(1f, 0f, 0f, 1f, 0f, 0f)
        fun translate(dx: Float, dy: Float) = Affine(1f, 0f, 0f, 1f, dx, dy)
        fun scale(sx: Float, sy: Float, px: Float, py: Float) = Affine(sx, 0f, 0f, sy, px - sx * px, py - sy * py)
        fun rotate(rad: Float, px: Float, py: Float): Affine {
            val co = cos(rad); val si = sin(rad)
            return Affine(co, si, -si, co, px - co * px + si * py, py - si * px - co * py)
        }
    }
}

/** Stiftarten wie in Samsung Notes. Reihenfolge nicht ändern (wird gespeichert) – neue nur hinten anfügen. */
enum class PenType(val label: String) {
    FUELLER("Füller"),
    STIFT("Kugelschreiber"),
    BLEISTIFT("Bleistift"),
    TEXTMARKER("Textmarker"),
    PINSEL("Pinsel"),
    /** Breite hängt von der Schreibrichtung ab (schräge, flache Spitze). */
    KALLIGRAFIE("Kalligrafie"),
}

/** Ein Element auf der Seite: Handschrift oder Form. Elemente sind unveränderlich. */
sealed class Item {
    abstract val id: Long
    abstract fun transformed(m: Affine): Item
    abstract fun recolored(color: Int): Item
    abstract fun withId(newId: Long): Item
}

/**
 * Handschrift in Samsung-Notes-Seiteneinheiten (Standardseite 720 × 1018).
 * [points] sind Paare (x, y), [pressures] (nur beim Füller) der S-Pen-Druck je Punkt.
 */
class InkItem(
    override val id: Long,
    val pen: PenType,
    val color: Int,
    val size: Float,
    val points: FloatArray,
    val pressures: FloatArray? = null,
) : Item() {
    val pointCount: Int get() = points.size / 2
    fun x(i: Int) = points[2 * i]
    fun y(i: Int) = points[2 * i + 1]

    override fun transformed(m: Affine) = InkItem(id, pen, color, size * m.scale, m.apply(points), pressures)
    override fun recolored(color: Int) = InkItem(id, pen, color, size, points, pressures)
    override fun withId(newId: Long) = InkItem(newId, pen, color, size, points, pressures)

    /** Teilstück (Punkte from..to) als eigener Strich – für den Bereichs-Radierer. */
    fun slice(newId: Long, from: Int, to: Int) = InkItem(
        newId, pen, color, size,
        points.copyOfRange(from * 2, (to + 1) * 2),
        pressures?.copyOfRange(from, to + 1),
    )
}

/**
 * Form mit Kontrollpunkten [pts] (Paare x, y):
 * - LINE: Start, Ende · CURVE: Punkte, durch die die Kurve läuft · POLYGON: Ecken (geschlossen)
 * - ELLIPSE: Mittelpunkt, Halbachse a, Halbachse b (konjugierte Halbmesser – bleibt bei Drehen/Verzerren exakt)
 * - AXES: x-Achse (Start, Ende), y-Achse (Start, Ende)
 */
enum class ShapeKind { LINE, CURVE, POLYGON, ELLIPSE, AXES }

class ShapeItem(
    override val id: Long,
    val kind: ShapeKind,
    val pts: FloatArray,
    val strokeColor: Int,
    val strokeWidth: Float,
    /** Füllfarbe (deckend) oder 0 für keine Füllung. */
    val fillColor: Int = 0,
    val arrowStart: Boolean = false,
    val arrowEnd: Boolean = false,
) : Item() {
    val canFill: Boolean get() = kind == ShapeKind.POLYGON || kind == ShapeKind.ELLIPSE
    val canArrow: Boolean get() = kind == ShapeKind.LINE || kind == ShapeKind.CURVE
    val hasFill: Boolean get() = canFill && fillColor != 0

    fun copy(
        pts: FloatArray = this.pts,
        strokeColor: Int = this.strokeColor,
        strokeWidth: Float = this.strokeWidth,
        fillColor: Int = this.fillColor,
        arrowStart: Boolean = this.arrowStart,
        arrowEnd: Boolean = this.arrowEnd,
        id: Long = this.id,
    ) = ShapeItem(id, kind, pts, strokeColor, strokeWidth, fillColor, arrowStart, arrowEnd)

    override fun transformed(m: Affine) = copy(pts = m.apply(pts), strokeWidth = strokeWidth * m.scale)
    override fun recolored(color: Int) = copy(strokeColor = color)
    override fun withId(newId: Long) = copy(id = newId)
}

/**
 * Text (z. B. aus „Handschrift in Text“) in einer einstrichigen Schrift – so kommt er in Samsung Notes als
 * saubere Striche an. [m] bildet den Textraum (Ursprung oben links, Einheiten) auf die Seite ab.
 */
class TextItem(
    override val id: Long,
    val text: String,
    /** Schriftgröße (Geviert) in Einheiten. */
    val size: Float,
    val color: Int,
    /** Strichstärke im Textraum. */
    val weight: Float,
    val m: Affine,
) : Item() {
    override fun transformed(m: Affine) = TextItem(id, text, size, color, weight, m * this.m)
    override fun recolored(color: Int) = TextItem(id, text, size, color, weight, m)
    override fun withId(newId: Long) = TextItem(newId, text, size, color, weight, m)
    fun withWeight(w: Float) = TextItem(id, text, size, color, w, m)
}

/**
 * Notizzettel: farbiger Zettel (lokal [w] × [h] Einheiten, auf die Seite abgebildet mit [m]) mit Text.
 * Handschrift darauf sind normale Striche, die beim Verschieben mitwandern.
 */
class StickyItem(
    override val id: Long,
    val text: String,
    /** Papierfarbe des Zettels (deckend). */
    val color: Int,
    val w: Float,
    val h: Float,
    val m: Affine,
) : Item() {
    override fun transformed(m: Affine) = StickyItem(id, text, color, w, h, m * this.m)
    /** Farbe ändern betrifft den Zettel nicht (sonst würde er dunkel) – dafür gibt es [withColor]. */
    override fun recolored(color: Int) = this
    override fun withId(newId: Long) = StickyItem(newId, text, color, w, h, m)
    fun withText(t: String) = StickyItem(id, t, color, w, h, m)
    fun withColor(c: Int) = StickyItem(id, text, c, w, h, m)

    /** Ecken auf der Seite (oben links, oben rechts, unten rechts, unten links). */
    fun corners(): FloatArray = m.apply(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h))

    companion object {
        const val SIZE = 200f
        const val TEXT_SIZE = 17f
        const val PADDING = 14f
        val COLORS = listOf(0xFFFFF0A0, 0xFFFFD3DE, 0xFFCFE6FF, 0xFFD6F4CF, 0xFFFFDDB3, 0xFFE7DBFF).map { it.toInt() }
    }
}

/** Seitenformat. Maße wie in Samsung Notes. */
enum class PageFormat(val width: Int, val height: Int) {
    PORTRAIT(720, 1018),
    LANDSCAPE(1018, 720),
}

/**
 * Seitenvorlage – nur in dieser App sichtbar, sie wird nicht an Samsung Notes übertragen.
 * Reihenfolge wird gespeichert: nur hinten anfügen.
 */
enum class PageBackground(val label: String) {
    PLAIN("Leer"),
    GRID("Kariert"),
    LINES("Liniert"),
    DOTS("Punkte"),
    GRID_SMALL("Kariert fein"),
    LINES_NARROW("Liniert eng"),
    LINES_MARGIN("Mit Rand"),
    CORNELL("Cornell"),
    MUSIC("Notenlinien"),
    MILLIMETER("Millimeter"),
    ISO_DOTS("Iso-Punkte"),
    TODO("Checkliste"),
}

/** Vorlage einer Seite: eingebaute Vorlage oder eigene (Bilddatei-Name), dann zählt die eigene. */
data class PageTemplate(val background: PageBackground, val custom: String? = null)

/** Seitenstil wie in Samsung Notes: einzelne Seiten mit Abstand oder eine durchgehende Endlosseite. */
enum class PageStyle(val label: String) {
    PAGES("Einzelne Seiten"),
    ENDLESS("Endlos scrollen"),
}

/**
 * Die aktuelle Skizze: eine oder mehrere Seiten untereinander mit Elementen (Reihenfolge = Zeichenreihenfolge).
 * Seite k liegt in Seiteneinheiten bei y = k · (Seitenhöhe + [gap]).
 */
class SketchDocument(
    var format: PageFormat = PageFormat.PORTRAIT,
    val items: MutableList<Item> = mutableListOf(),
    var pageCount: Int = 1,
    var pageStyle: PageStyle = PageStyle.PAGES,
    /** Vorlage je Seite (Index = Seite). */
    val templates: MutableList<PageTemplate> = mutableListOf(),
) {
    fun templateOf(k: Int): PageTemplate = templates.getOrNull(k) ?: templates.lastOrNull() ?: PageTemplate(PageBackground.GRID)

    /** Vorlagenliste an die Seitenzahl anpassen (neue Seiten übernehmen die Vorlage der letzten Seite). */
    fun normalizeTemplates(default: PageTemplate) {
        while (templates.size < pageCount) templates.add(templates.lastOrNull() ?: default)
        while (templates.size > pageCount) templates.removeAt(templates.size - 1)
    }

    private val step get() = format.height + gap

    /** Elemente auf Seite [k]. */
    fun itemsOnPage(k: Int): List<Item> = items.filter { pageOf(it) == k }

    /** Leere Seite hinter Seite [after] einfügen; was darunter liegt, rückt eine Seite nach unten. */
    fun insertPage(after: Int) {
        if (pageCount >= MAX_PAGES) return
        val k = after.coerceIn(-1, pageCount - 1)
        val shift = Affine.translate(0f, step)
        for (i in items.indices) if (pageOf(items[i]) > k) items[i] = items[i].transformed(shift)
        templates.add(k + 1, templateOf(k.coerceAtLeast(0)))
        pageCount++
    }

    /** Seite [k] mit ihren Elementen löschen; was darunter liegt, rückt nach oben. */
    fun deletePage(k: Int) {
        if (pageCount <= 1 || k !in 0 until pageCount) return
        val shift = Affine.translate(0f, -step)
        val byPage = items.map { pageOf(it) }
        val kept = ArrayList<Item>()
        for (i in items.indices) when {
            byPage[i] == k -> Unit
            byPage[i] > k -> kept += items[i].transformed(shift)
            else -> kept += items[i]
        }
        items.clear(); items.addAll(kept)
        if (k < templates.size) templates.removeAt(k)
        pageCount--
    }

    /** Seiten [a] und [b] tauschen (mit Elementen und Vorlage). */
    fun swapPages(a: Int, b: Int) {
        if (a !in 0 until pageCount || b !in 0 until pageCount || a == b) return
        val byPage = items.map { pageOf(it) }
        val toB = Affine.translate(0f, (b - a) * step)
        val toA = Affine.translate(0f, (a - b) * step)
        for (i in items.indices) when (byPage[i]) {
            a -> items[i] = items[i].transformed(toB)
            b -> items[i] = items[i].transformed(toA)
        }
        val ta = templateOf(a); val tb = templateOf(b)
        while (templates.size < pageCount) templates.add(templates.lastOrNull() ?: ta)
        templates[a] = tb; templates[b] = ta
    }

    /** Abstand zwischen zwei Seiten (Endlosseite: keiner). */
    val gap: Float get() = gapFor(pageStyle)

    val pageHeight: Int get() = format.height

    /** Höhe aller Seiten zusammen (Seiteneinheiten). */
    val sheetHeight: Float get() = pageCount * format.height + (pageCount - 1) * gap

    fun pageTop(k: Int): Float = k * (format.height + gap)

    /** Seite, zu der die Höhe y gehört (Lücken zählen zur oberen Seite). */
    fun pageAt(y: Float): Int = (y / (format.height + gap)).toInt().coerceIn(0, pageCount - 1)

    fun pageOf(item: Item): Int {
        val b = ItemRender.bounds(ItemRender.strokes(item))
        return pageAt((b[1] + b[3]) / 2f)
    }

    /** Seitenstil wechseln: Elemente rutschen mit ihrer Seite, damit sie auf derselben Seite bleiben. */
    fun changeStyle(style: PageStyle) {
        if (style == pageStyle) return
        val oldStep = format.height + gap
        val newStep = format.height + gapFor(style)
        for (i in items.indices) {
            val b = ItemRender.bounds(ItemRender.strokes(items[i]))
            val k = ((b[1] + b[3]) / 2f / oldStep).toInt().coerceIn(0, pageCount - 1)
            if (k > 0) items[i] = items[i].transformed(Affine.translate(0f, k * (newStep - oldStep)))
        }
        pageStyle = style
    }
    private var nextId = (items.maxOfOrNull { it.id } ?: 0L) + 1L

    fun newId(): Long = nextId++

    /** Inhalt einer anderen Skizze übernehmen (Notiz wechseln, ohne das Objekt auszutauschen). */
    fun replaceWith(o: SketchDocument) {
        format = o.format
        items.clear(); items.addAll(o.items)
        pageCount = o.pageCount
        pageStyle = o.pageStyle
        templates.clear(); templates.addAll(o.templates)
        nextId = (items.maxOfOrNull { it.id } ?: 0L) + 1L
    }

    /** Nach dem Wiederherstellen eines Stands: IDs dürfen nicht doppelt vergeben werden. */
    fun ensureIdsAbove(max: Long) { if (nextId <= max) nextId = max + 1 }

    val isEmpty: Boolean get() = items.isEmpty()

    fun indexOf(id: Long): Int = items.indexOfFirst { it.id == id }
    fun find(id: Long): Item? = items.firstOrNull { it.id == id }

    fun writeTo(out: OutputStream) {
        val d = DataOutputStream(out.buffered())
        d.writeInt(MAGIC)
        d.writeInt(VERSION)
        d.writeByte(format.ordinal)
        d.writeInt(pageCount)
        d.writeByte(pageStyle.ordinal)
        d.writeInt(templates.size)
        for (t in templates) {
            d.writeByte(t.background.ordinal)
            d.writeBoolean(t.custom != null)
            t.custom?.let { d.writeUTF(it) }
        }
        d.writeInt(items.size)
        for (item in items) {
            d.writeLong(item.id)
            when (item) {
                is InkItem -> {
                    d.writeByte(0)
                    d.writeByte(item.pen.ordinal)
                    d.writeInt(item.color)
                    d.writeFloat(item.size)
                    d.writeInt(item.pointCount)
                    for (v in item.points) d.writeFloat(v)
                    d.writeBoolean(item.pressures != null)
                    item.pressures?.forEach { d.writeFloat(it) }
                }
                is StickyItem -> {
                    d.writeByte(3)
                    d.writeUTF(item.text)
                    d.writeInt(item.color)
                    d.writeFloat(item.w)
                    d.writeFloat(item.h)
                    item.m.values().forEach { d.writeFloat(it) }
                }
                is TextItem -> {
                    d.writeByte(2)
                    d.writeUTF(item.text)
                    d.writeFloat(item.size)
                    d.writeInt(item.color)
                    d.writeFloat(item.weight)
                    item.m.values().forEach { d.writeFloat(it) }
                }
                is ShapeItem -> {
                    d.writeByte(1)
                    d.writeByte(item.kind.ordinal)
                    d.writeInt(item.strokeColor)
                    d.writeFloat(item.strokeWidth)
                    d.writeInt(item.fillColor)
                    d.writeBoolean(item.arrowStart)
                    d.writeBoolean(item.arrowEnd)
                    d.writeInt(item.pts.size / 2)
                    for (v in item.pts) d.writeFloat(v)
                }
            }
        }
        d.flush()
    }

    companion object {
        private const val MAGIC = 0x534B5A31 // "SKZ1"
        private const val VERSION = 6
        const val PAGE_GAP = 28f

        const val MAX_PAGES = 200

        fun gapFor(style: PageStyle) = if (style == PageStyle.PAGES) PAGE_GAP else 0f

        fun readFrom(input: InputStream): SketchDocument {
            val d = DataInputStream(input.buffered())
            require(d.readInt() == MAGIC) { "Keine Skizzendatei" }
            val version = d.readInt()
            require(version <= VERSION) { "Skizzenformat $version wird nicht unterstützt" }
            val format = PageFormat.entries[d.readByte().toInt()]
            var pages = 1
            var style = PageStyle.PAGES
            if (version >= 4) {
                pages = d.readInt().coerceIn(1, MAX_PAGES)
                style = PageStyle.entries.getOrElse(d.readByte().toInt()) { PageStyle.PAGES }
            }
            val templates = ArrayList<PageTemplate>()
            if (version >= 6) repeat(d.readInt()) {
                val bg = PageBackground.entries.getOrElse(d.readByte().toInt()) { PageBackground.GRID }
                val custom = if (d.readBoolean()) d.readUTF() else null
                templates += PageTemplate(bg, custom)
            }
            val n = d.readInt()
            val list = ArrayList<Item>(n)
            repeat(n) {
                val id = d.readLong()
                if (version == 1) {
                    // Version 1: nur Stiftstriche
                    val color = d.readInt()
                    val size = d.readFloat()
                    val pc = d.readInt()
                    list.add(InkItem(id, PenType.STIFT, color, size, FloatArray(pc * 2) { d.readFloat() }))
                } else {
                    when (d.readByte().toInt()) {
                        0 -> {
                            val pen = PenType.entries[d.readByte().toInt()]
                            val color = d.readInt()
                            val size = d.readFloat()
                            val pc = d.readInt()
                            val pts = FloatArray(pc * 2) { d.readFloat() }
                            val pr = if (d.readBoolean()) FloatArray(pc) { d.readFloat() } else null
                            list.add(InkItem(id, pen, color, size, pts, pr))
                        }
                        3 -> {
                            val text = d.readUTF()
                            val color = d.readInt()
                            val w = d.readFloat()
                            val h = d.readFloat()
                            val v = FloatArray(6) { d.readFloat() }
                            list.add(StickyItem(id, text, color, w, h, Affine(v[0], v[1], v[2], v[3], v[4], v[5])))
                        }
                        2 -> {
                            val text = d.readUTF()
                            val size = d.readFloat()
                            val color = d.readInt()
                            val weight = d.readFloat()
                            val v = FloatArray(6) { d.readFloat() }
                            list.add(TextItem(id, text, size, color, weight, Affine(v[0], v[1], v[2], v[3], v[4], v[5])))
                        }
                        else -> {
                            val kind = ShapeKind.entries[d.readByte().toInt()]
                            val stroke = d.readInt()
                            val width = d.readFloat()
                            val fill = d.readInt()
                            val a0 = d.readBoolean()
                            val a1 = d.readBoolean()
                            val pc = d.readInt()
                            list.add(ShapeItem(id, kind, FloatArray(pc * 2) { d.readFloat() }, stroke, width, fill, a0, a1))
                        }
                    }
                }
            }
            return SketchDocument(format, list, pages, style, templates)
        }
    }
}

/** Ausdünnen und Glätten der Rohpunkte eines Stiftstrichs. */
object StrokeGeometry {

    /** Entfernt Punkte näher als [minDistance] am letzten behaltenen Punkt. Liefert die behaltenen Indizes. */
    fun thinIndices(xy: FloatArray, minDistance: Float): IntArray {
        val n = xy.size / 2
        if (n <= 2) return IntArray(n) { it }
        val keep = ArrayList<Int>(n)
        keep.add(0)
        var lx = xy[0]; var ly = xy[1]
        val md2 = minDistance * minDistance
        for (i in 1 until n - 1) {
            val dx = xy[i * 2] - lx; val dy = xy[i * 2 + 1] - ly
            if (dx * dx + dy * dy >= md2) { keep.add(i); lx = xy[i * 2]; ly = xy[i * 2 + 1] }
        }
        keep.add(n - 1)
        return keep.toIntArray()
    }

    /**
     * Glättet mit quadratischen Bézierkurven durch die Mittelpunkte und tastet in Schritten ≤ [step] ab.
     * [values] (z. B. Druck) wird mitinterpoliert. Start und Ende bleiben exakt.
     */
    fun smooth(xy: FloatArray, values: FloatArray?, step: Float = 0.75f): Pair<FloatArray, FloatArray?> {
        val n = xy.size / 2
        if (n <= 2) return xy to values
        val out = FloatList(xy.size * 2)
        val outV = if (values != null) FloatList(n * 2) else null
        out.add(xy[0]); out.add(xy[1]); outV?.add(values!![0])
        var sx = xy[0]; var sy = xy[1]
        var sv = values?.get(0) ?: 0f
        for (i in 1 until n - 1) {
            val cx = xy[i * 2]; val cy = xy[i * 2 + 1]
            val last = i == n - 2
            val ex = if (last) xy[(i + 1) * 2] else (cx + xy[(i + 1) * 2]) / 2f
            val ey = if (last) xy[(i + 1) * 2 + 1] else (cy + xy[(i + 1) * 2 + 1]) / 2f
            val cv = values?.get(i) ?: 0f
            val ev = if (values == null) 0f else if (last) values[i + 1] else (cv + values[i + 1]) / 2f
            val len = kotlin.math.hypot(cx - sx, cy - sy) + kotlin.math.hypot(ex - cx, ey - cy)
            val steps = max(1, kotlin.math.ceil(len / step).toInt())
            for (k in 1..steps) {
                val t = k.toFloat() / steps
                val u = 1f - t
                out.add(u * u * sx + 2 * u * t * cx + t * t * ex)
                out.add(u * u * sy + 2 * u * t * cy + t * t * ey)
                outV?.add(u * u * sv + 2 * u * t * cv + t * t * ev)
            }
            sx = ex; sy = ey; sv = ev
        }
        return out.toArray() to outV?.toArray()
    }
}

class FloatList(capacity: Int = 256) {
    private var data = FloatArray(max(capacity, 8))
    var size = 0
        private set

    fun add(v: Float) {
        if (size == data.size) data = data.copyOf(size * 2)
        data[size++] = v
    }

    operator fun get(i: Int) = data[i]
    fun clear() { size = 0 }
    fun toArray(): FloatArray = data.copyOf(size)
}
