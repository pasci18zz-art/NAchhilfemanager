package de.nachhilfemanager.skizze.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Darstellungsart eines Strichs – bestimmt auch den Samsung-Notes-Stift beim Export:
 * PEN = Stift (InkPen2), PENCIL = Bleistift (Pencil2), MARKER = durchsichtiger Textmarker (Marker3).
 */
enum class RKind { PEN, PENCIL, MARKER }

/**
 * Ein darzustellender Strich (Polylinie in Seiteneinheiten, konstante Breite).
 * Dieselben Striche werden in der App gezeichnet und an Samsung Notes übergeben – so sieht es dort gleich aus.
 * [exportOnly]: nur für Samsung Notes (z. B. Füllbahnen – in der App wird die Fläche direkt gefüllt).
 * [shape]: Umriss einer Form (kann in Samsung Notes als Form markiert werden).
 */
class RStroke(
    val pts: FloatArray,
    val width: Float,
    val color: Int,
    val kind: RKind,
    val exportOnly: Boolean = false,
    val shape: Boolean = false,
)

/** Gefüllte Fläche (nur Darstellung in der App; für Samsung Notes wird sie als Strichfläche exportiert). */
class RFill(val poly: FloatArray, val color: Int)

/** Geometrie aller Elemente: Striche, Formen, Pfeile, Füllungen, Text, Kontrollpunkte, Treffertests. */
object ItemRender {

    /** Standard-Deckkraft des Textmarkers – die Schrift darunter bleibt lesbar. */
    const val HIGHLIGHT_ALPHA = 0.4f
    /** Bleistift: Samsung Notes zeichnet ihn mit Körnung und höchstens ca. 73 % Deckung. */
    const val PENCIL_VIEW_ALPHA = 0.75f

    /**
     * Deckkraft, mit der Samsung Notes einen Bleistift (Pencil2) mit der Farb-Deckkraft a zeigt (gemessen,
     * drawconvert §8): die Körnung macht ihn heller, deckend sind es nur 0,726.
     */
    private val PENCIL_TONE = floatArrayOf(0f, 0.133f, 0.183f, 0.229f, 0.299f, 0.386f, 0.466f, 0.548f, 0.608f, 0.671f, 0.726f)

    /** Deckkraft (0…1) eines Bleistiftstrichs mit Farbe [color] auf dem Bildschirm. */
    fun pencilAlpha(color: Int): Float {
        val a = ((color ushr 24) and 0xFF) / 255f * 10f
        val i = a.toInt().coerceIn(0, 9)
        val t = PENCIL_TONE[i] + (PENCIL_TONE[i + 1] - PENCIL_TONE[i]) * (a - i)
        return t * (PENCIL_VIEW_ALPHA / 0.726f)
    }
    /** Abstand der Achsen-Teilstriche (≈ ein Kästchen). */
    const val TICK_SPACING = 18f

    fun strokes(item: Item): List<RStroke> = when (item) {
        is InkItem -> inkStrokes(item)
        is ShapeItem -> shapeStrokes(item)
        is TextItem -> textStrokes(item)
        is StickyItem -> stickyStrokes(item)
    }

    fun fills(item: Item): List<RFill> = when {
        item is ShapeItem && item.hasFill -> fillPolygon(item)?.let { listOf(RFill(it, item.fillColor)) } ?: emptyList()
        item is StickyItem -> listOf(RFill(item.corners(), item.color))
        else -> emptyList()
    }

    // -----------------------------------------------------------------------------------------
    // Notizzettel
    // -----------------------------------------------------------------------------------------

    /** Zettel als Fläche mit Rahmen (wie eine gefüllte Form) plus Text – so kommt er auch in Samsung Notes an. */
    private fun stickyStrokes(n: StickyItem): List<RStroke> {
        val border = composite(darker(n.color), 1f)
        val card = ShapeItem(n.id, ShapeKind.POLYGON, n.corners(), border, 1.2f * n.m.scale, n.color)
        val out = ArrayList(shapeStrokes(card))
        val w = max(0.3f, n.m.scale * StickyItem.TEXT_SIZE * StrokeFont.WEIGHT)
        for (line in stickyLines(n)) out += RStroke(n.m.apply(line), w, 0xFF2B2B2B.toInt(), RKind.PEN)
        return out
    }

    /** Text des Zettels umgebrochen auf die Zettelbreite (lokale Koordinaten). */
    fun stickyLines(n: StickyItem): List<FloatArray> {
        if (n.text.isBlank() || !StrokeFont.isLoaded) return emptyList()
        val size = StickyItem.TEXT_SIZE
        val maxW = n.w - 2 * StickyItem.PADDING
        val rows = ArrayList<String>()
        for (para in n.text.split('\n')) {
            var line = ""
            for (word in para.split(' ')) {
                val cand = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && StrokeFont.lineWidth(cand, size) > maxW) { rows += line; line = word } else line = cand
            }
            rows += line
        }
        val lineH = size * StrokeFont.LINE_SPACING
        val maxRows = max(1, ((n.h - 2 * StickyItem.PADDING) / lineH).toInt())
        val shown = rows.take(maxRows).joinToString("\n")
        val shift = Affine.translate(StickyItem.PADDING, StickyItem.PADDING)
        return StrokeFont.layout(shown, size).map { shift.apply(it) }
    }

    private fun darker(c: Int): Int {
        fun ch(shift: Int) = (((c ushr shift) and 0xFF) * 0.72f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    fun withAlpha(color: Int, alpha: Float): Int = ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24) or (color and 0xFFFFFF)

    // -----------------------------------------------------------------------------------------
    // Handschrift
    // -----------------------------------------------------------------------------------------

    fun fuellerWidth(size: Float, pressure: Float) = size * (0.3f + 0.9f * pressure.coerceIn(0f, 1f))

    /** Pinsel: stark druckabhängig, an Anfang und Ende spitz zulaufend. */
    fun pinselWidth(size: Float, pressure: Float, t: Float): Float {
        val taper = (minOf(t, 1f - t) / 0.12f).coerceIn(0.25f, 1f)
        return size * (0.15f + 1.45f * pressure.coerceIn(0f, 1f)) * taper
    }

    private fun inkStrokes(s: InkItem): List<RStroke> {
        val pts = if (s.pointCount == 1) floatArrayOf(s.x(0), s.y(0), s.x(0) + 0.0625f, s.y(0)) else s.points
        return when (s.pen) {
            PenType.STIFT -> listOf(RStroke(pts, s.size, s.color, RKind.PEN))
            PenType.BLEISTIFT -> listOf(RStroke(pts, s.size, s.color, RKind.PENCIL))
            PenType.TEXTMARKER -> listOf(
                RStroke(pts, s.size, if ((s.color ushr 24) == 0xFF) withAlpha(s.color, HIGHLIGHT_ALPHA) else s.color, RKind.MARKER),
            )
            PenType.FUELLER, PenType.PINSEL, PenType.KALLIGRAFIE -> {
                val w = widthProfile(s)
                if (w == null || pts.size < 4) listOf(RStroke(pts, s.size, s.color, RKind.PEN)) else widthPieces(s, pts, w)
            }
        }
    }

    /**
     * Breite je Punkt für Stifte mit fließender Breite (Füller, Pinsel, Kalligrafie), geglättet; sonst null.
     * In der App wird daraus eine geschlossene Fläche gezeichnet, für Samsung Notes werden Stücke gebildet.
     */
    fun widthProfile(s: InkItem): FloatArray? {
        val n = s.pointCount
        if (n < 2) return null
        val raw = when (s.pen) {
            PenType.FUELLER -> s.pressures?.takeIf { it.size == n }?.let { pr -> FloatArray(n) { fuellerWidth(s.size, pr[it]) } }
            PenType.PINSEL -> s.pressures?.takeIf { it.size == n }?.let { pr -> FloatArray(n) { pinselWidth(s.size, pr[it], it / (n - 1f)) } }
            PenType.KALLIGRAFIE -> calligraphyWidths(s.points, s.size)
            else -> null
        } ?: return null
        return smoothWidths(raw, 3)
    }

    fun smoothWidths(w: FloatArray, radius: Int): FloatArray {
        if (w.size < 3) return w
        return FloatArray(w.size) { i ->
            var sum = 0f; var c = 0
            for (k in max(0, i - radius)..min(w.size - 1, i + radius)) { sum += w[k]; c++ }
            sum / c
        }
    }

    /** Neigung der flachen Kalligrafie-Spitze (45°, von links unten nach rechts oben). */
    private const val NIB_ANGLE = (-PI / 4).toFloat()

    /** Kalligrafie: Breite aus der Richtung; quer zur Spitze breit, entlang der Spitze schmal. */
    fun calligraphyWidth(size: Float, dx: Float, dy: Float): Float {
        if (dx == 0f && dy == 0f) return size * 0.6f
        val a = kotlin.math.atan2(dy, dx) - NIB_ANGLE
        return size * (0.18f + 0.82f * abs(kotlin.math.sin(a)))
    }

    /** Breiten je Punkt, über die Nachbarn gemittelt, damit Richtungswechsel nicht springen. */
    fun calligraphyWidths(pts: FloatArray, size: Float): FloatArray {
        val n = pts.size / 2
        val raw = FloatArray(n) {
            val a = max(0, it - 2); val b = min(n - 1, it + 2)
            calligraphyWidth(size, pts[2 * b] - pts[2 * a], pts[2 * b + 1] - pts[2 * a + 1])
        }
        return FloatArray(n) {
            var sum = 0f; var c = 0
            for (k in max(0, it - 3)..min(n - 1, it + 3)) { sum += raw[k]; c++ }
            sum / c
        }
    }


    /**
     * Druckbreite: Samsungs Stift kennt keine Druckbreite. Der Strich wird daher in Stücke mit je eigener Breite
     * geteilt (neues Stück, sobald sich die Breite um mehr als 12 % und 0,3 Einheiten ändert) – wie bei drawconvert.
     */
    private fun widthPieces(s: InkItem, pts: FloatArray, w: FloatArray): List<RStroke> {
        val n = pts.size / 2
        val out = ArrayList<RStroke>()
        var a = 0
        while (a < n - 1) {
            var b = a + 1
            var lo = min(w[a], w[b]); var hi = max(w[a], w[b])
            while (b + 1 < n) {
                val l = min(lo, w[b + 1]); val h = max(hi, w[b + 1])
                // Feinere Stufen als früher (7 % statt 12 %), damit der Strich auch in Samsung Notes glatt wirkt
                if (h > 1.07f * l && h - l > 0.15f) break
                lo = l; hi = h; b++
            }
            var sum = 0f
            for (i in a..b) sum += w[i]
            out += RStroke(pts.copyOfRange(a * 2, (b + 1) * 2), sum / (b - a + 1), s.color, RKind.PEN)
            a = b
        }
        return out
    }

    /** Farbe mit Deckkraft über Weiß verrechnet (deckend). */
    fun composite(color: Int, alpha: Float): Int {
        fun ch(shift: Int) = round(((color ushr shift) and 0xFF) * alpha + 255 * (1 - alpha)).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    // -----------------------------------------------------------------------------------------
    // Text (einstrichige Schrift)
    // -----------------------------------------------------------------------------------------

    private fun textStrokes(t: TextItem): List<RStroke> {
        val w = max(0.3f, t.weight * t.m.scale)
        return StrokeFont.layout(t.text, t.size).map { RStroke(t.m.apply(it), w, t.color, RKind.PEN) }
    }

    // -----------------------------------------------------------------------------------------
    // Formen
    // -----------------------------------------------------------------------------------------

    private fun shapeStrokes(s: ShapeItem): List<RStroke> {
        val out = ArrayList<RStroke>()
        if (s.hasFill) {
            fillPolygon(s)?.let { poly ->
                val w = hatchWidth(poly)
                val opaque = (s.fillColor ushr 24) == 0xFF
                if (opaque) {
                    serpentine(poly, w).forEach { out += RStroke(it, w, s.fillColor, RKind.PEN, exportOnly = true) }
                    // Randstreifen entlang der Innenkante: schließt die Lücken zwischen Bahnen und Umriss
                    val ring = insetPolygon(poly, w / 2f)
                    out += RStroke(ring + floatArrayOf(ring[0], ring[1]), w, s.fillColor, RKind.PEN, exportOnly = true)
                } else {
                    // Durchsichtig: eine Textmarker-Schlangenlinie – Linien und Schrift darunter bleiben sichtbar
                    serpentine(poly, w, step = 0.85f * w).forEach { out += RStroke(it, w, s.fillColor, RKind.MARKER, exportOnly = true) }
                }
            }
        }
        outline(s).forEach { out += RStroke(it, s.strokeWidth, s.strokeColor, RKind.PEN, shape = true) }
        return out
    }

    /** Umriss der Form als Polylinien – Pfeilspitzen und Achsen-Teilstriche gehören jeweils zum selben Strich. */
    fun outline(s: ShapeItem): List<FloatArray> {
        val p = s.pts
        return when (s.kind) {
            ShapeKind.LINE -> listOf(withArrows(s, floatArrayOf(p[0], p[1], p[2], p[3])))
            ShapeKind.CURVE -> listOf(withArrows(s, catmullRom(p)))
            ShapeKind.POLYGON -> listOf(closed(p))
            ShapeKind.ELLIPSE -> listOf(ellipse(p))
            ShapeKind.AXES -> axes(s)
        }
    }

    /** Fläche für die Füllung (geschlossenes Polygon ohne Wiederholung des Startpunkts). */
    fun fillPolygon(s: ShapeItem): FloatArray? = when (s.kind) {
        ShapeKind.POLYGON -> s.pts
        ShapeKind.ELLIPSE -> ellipse(s.pts).let { it.copyOf(it.size - 2) }
        else -> null
    }

    private fun closed(p: FloatArray) = p + floatArrayOf(p[0], p[1])

    /**
     * Linie mit **ausgefüllten** Pfeilspitzen als EIN Strich: Die Linie endet am Fuß der Spitze, die Spitze wird im
     * selben Strich mit Bahnen ausgefüllt. In Samsung Notes bleibt ein Pfeil damit ein einziges Objekt.
     */
    private fun withArrows(s: ShapeItem, line: FloatArray): FloatArray {
        val w = s.strokeWidth
        val len = arrowLength(w)
        var out = line
        if (s.arrowEnd) directionBack(out, fromEnd = true, len)?.let { (dx, dy) ->
            val tx = out[out.size - 2]; val ty = out[out.size - 1]
            out = trim(out, fromEnd = true, len * 0.85f) + filledHead(tx, ty, dx, dy, len, w)
        }
        if (s.arrowStart) directionBack(out, fromEnd = false, len)?.let { (dx, dy) ->
            val tx = out[0]; val ty = out[1]
            out = reversePairs(filledHead(tx, ty, dx, dy, len, w)) + trim(out, fromEnd = false, len * 0.85f)
        }
        return out
    }

    /** Länge der Pfeilspitze – proportional zur Strichstärke (dünner Strich = kleine Spitze). */
    fun arrowLength(width: Float) = max(5f, 4.8f * width)

    /** Kürzt die Polylinie am Ende (bzw. Anfang) um [dist] (Strecke entlang der Linie). */
    private fun trim(line: FloatArray, fromEnd: Boolean, dist: Float): FloatArray {
        val n = line.size / 2
        if (n < 2) return line
        val pts = if (fromEnd) line else reversePairs(line)
        var rest = dist
        var k = n - 1
        while (k > 0) {
            val sx = pts[2 * k]; val sy = pts[2 * k + 1]
            val px = pts[2 * k - 2]; val py = pts[2 * k - 1]
            val seg = hypot(sx - px, sy - py)
            if (seg >= rest) {
                val t = (seg - rest) / seg
                val cut = pts.copyOf(2 * k + 2)
                cut[2 * k] = px + (sx - px) * t; cut[2 * k + 1] = py + (sy - py) * t
                return if (fromEnd) cut else reversePairs(cut)
            }
            rest -= seg; k--
        }
        // Linie kürzer als die Spitze: nur den Anfangspunkt behalten
        val one = floatArrayOf(pts[0], pts[1])
        return if (fromEnd) one else one
    }

    private fun reversePairs(a: FloatArray): FloatArray {
        val n = a.size / 2
        return FloatArray(a.size) { i -> val k = n - 1 - i / 2; a[2 * k + i % 2] }
    }

    /**
     * Ausgefüllte Dreiecksspitze als Strichfolge (beginnt am Fuß der Spitze): Mittellinie des Dreiecks um die halbe
     * Strichbreite nach innen, dann immer kleinere Dreiecke bis zur Mitte – die runden Strichenden füllen die Fläche.
     */
    private fun filledHead(tx: Float, ty: Float, dx: Float, dy: Float, len: Float, w: Float): FloatArray {
        val half = len * 0.42f
        val nx = -dy; val ny = dx
        val bx = tx - dx * len; val by = ty - dy * len
        // Ecken: Spitze, linke und rechte Ecke am Fuß
        val ax = tx; val ay = ty
        val lx = bx + nx * half; val ly = by + ny * half
        val rx = bx - nx * half; val ry = by - ny * half
        // Inkreis
        val la = hypot(lx - rx, ly - ry); val lb = hypot(ax - rx, ay - ry); val lc = hypot(ax - lx, ay - ly)
        val per = la + lb + lc
        val ix = (la * ax + lb * lx + lc * rx) / per; val iy = (la * ay + lb * ly + lc * ry) / per
        val area = abs((lx - ax) * (ry - ay) - (rx - ax) * (ly - ay)) / 2f
        val r = 2f * area / per
        val out = FloatList(64)
        out.add(tx - dx * len * 0.85f); out.add(ty - dy * len * 0.85f)
        var d = w / 2f
        if (d >= r) { out.add(ix); out.add(iy); return out.toArray() }
        while (d < r) {
            val f = (r - d) / r
            fun px(x: Float) = ix + (x - ix) * f
            fun py(y: Float) = iy + (y - iy) * f
            out.add(px(lx)); out.add(py(ly))
            out.add(px(ax)); out.add(py(ay))
            out.add(px(rx)); out.add(py(ry))
            out.add(px(lx)); out.add(py(ly))
            d += w * 0.8f
        }
        out.add(ix); out.add(iy)
        return out.toArray()
    }

    /** Richtung zur Spitze, gemessen über ein Stück der Länge ~[len] vor dem Ende. */
    private fun directionBack(line: FloatArray, fromEnd: Boolean, len: Float): Pair<Float, Float>? {
        val n = line.size / 2
        if (n < 2) return null
        val tipX = if (fromEnd) line[2 * (n - 1)] else line[0]
        val tipY = if (fromEnd) line[2 * (n - 1) + 1] else line[1]
        var bx = tipX; var by = tipY
        for (k in 1 until n) {
            val i = if (fromEnd) n - 1 - k else k
            bx = line[2 * i]; by = line[2 * i + 1]
            if (hypot(tipX - bx, tipY - by) >= len * 0.6f) break
        }
        val dx = tipX - bx; val dy = tipY - by
        val d = hypot(dx, dy)
        if (d < 1e-3f) return null
        return (dx / d) to (dy / d)
    }

    /** Ellipse aus Mittelpunkt und zwei konjugierten Halbmessern: p(t) = c + a·cos t + b·sin t (geschlossen). */
    fun ellipse(p: FloatArray): FloatArray {
        val cx = p[0]; val cy = p[1]
        val ax = p[2] - cx; val ay = p[3] - cy
        val bx = p[4] - cx; val by = p[5] - cy
        val r = sqrt((ax * ax + ay * ay + bx * bx + by * by) / 2f)
        val n = (2 * PI * r / 1.5).toInt().coerceIn(24, 900)
        val out = FloatArray((n + 1) * 2)
        for (i in 0..n) {
            val t = (2 * PI * i / n).toFloat()
            val co = cos(t); val si = sin(t)
            out[2 * i] = cx + ax * co + bx * si
            out[2 * i + 1] = cy + ay * co + by * si
        }
        return out
    }

    /** Glatte Kurve durch alle Punkte (zentripetaler Catmull-Rom-Spline), abgetastet in ≤ 1,5 Einheiten. */
    fun catmullRom(p: FloatArray): FloatArray {
        val n = p.size / 2
        if (n < 3) return p
        val out = FloatList(n * 32)
        out.add(p[0]); out.add(p[1])
        fun px(i: Int) = p[2 * i]
        fun py(i: Int) = p[2 * i + 1]
        for (i in 0 until n - 1) {
            val p1x = px(i); val p1y = py(i); val p2x = px(i + 1); val p2y = py(i + 1)
            val p0x = if (i == 0) 2 * p1x - p2x else px(i - 1)
            val p0y = if (i == 0) 2 * p1y - p2y else py(i - 1)
            val p3x = if (i + 1 == n - 1) 2 * p2x - p1x else px(i + 2)
            val p3y = if (i + 1 == n - 1) 2 * p2y - p1y else py(i + 2)
            fun knot(ax: Float, ay: Float, bx: Float, by: Float) = max(hypot(bx - ax, by - ay), 1e-3f).pow(0.5f)
            val t0 = 0f
            val t1 = t0 + knot(p0x, p0y, p1x, p1y)
            val t2 = t1 + knot(p1x, p1y, p2x, p2y)
            val t3 = t2 + knot(p2x, p2y, p3x, p3y)
            val steps = max(2, ceil(hypot(p2x - p1x, p2y - p1y) / 1.5f).toInt())
            for (k in 1..steps) {
                val t = t1 + (t2 - t1) * k / steps
                fun lerp(a: Float, b: Float, ta: Float, tb: Float) = ((tb - t) * a + (t - ta) * b) / (tb - ta)
                val a1x = lerp(p0x, p1x, t0, t1); val a1y = lerp(p0y, p1y, t0, t1)
                val a2x = lerp(p1x, p2x, t1, t2); val a2y = lerp(p1y, p2y, t1, t2)
                val a3x = lerp(p2x, p3x, t2, t3); val a3y = lerp(p2y, p3y, t2, t3)
                val b1x = lerp(a1x, a2x, t0, t2); val b1y = lerp(a1y, a2y, t0, t2)
                val b2x = lerp(a2x, a3x, t1, t3); val b2y = lerp(a2y, a3y, t1, t3)
                out.add(lerp(b1x, b2x, t1, t2)); out.add(lerp(b1y, b2y, t1, t2))
            }
        }
        return out.toArray()
    }

    /** Koordinatensystem: zwei Achsen mit Teilstrichen (im selben Strich) und Pfeilspitzen. */
    private fun axes(s: ShapeItem): List<FloatArray> {
        val p = s.pts
        val (ox, oy) = intersection(p) ?: ((p[0] + p[2]) / 2f to (p[1] + p[3]) / 2f)
        val len = arrowLength(s.strokeWidth)
        val out = ArrayList<FloatArray>()
        for (k in 0..1) {
            val sx = p[4 * k]; val sy = p[4 * k + 1]; val ex = p[4 * k + 2]; val ey = p[4 * k + 3]
            var axis = axisWithTicks(sx, sy, ex, ey, ox, oy, len)
            val d = hypot(ex - sx, ey - sy)
            if (d > 1e-3f) {
                // Achse + ausgefüllte Spitze = ein Strich (die Achse endet am Fuß der Spitze)
                axis = trim(axis, fromEnd = true, len * 0.85f) + filledHead(ex, ey, (ex - sx) / d, (ey - sy) / d, len, s.strokeWidth)
            }
            out += axis
        }
        return out
    }

    private fun intersection(p: FloatArray): Pair<Float, Float>? {
        val x1 = p[0]; val y1 = p[1]; val x2 = p[2]; val y2 = p[3]
        val x3 = p[4]; val y3 = p[5]; val x4 = p[6]; val y4 = p[7]
        val den = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4)
        if (abs(den) < 1e-4f) return null
        val t = ((x1 - x3) * (y3 - y4) - (y1 - y3) * (x3 - x4)) / den
        return (x1 + t * (x2 - x1)) to (y1 + t * (y2 - y1))
    }

    private fun axisWithTicks(sx: Float, sy: Float, ex: Float, ey: Float, ox: Float, oy: Float, arrowLen: Float): FloatArray {
        val d = hypot(ex - sx, ey - sy)
        if (d < 1e-3f) return floatArrayOf(sx, sy, ex, ey)
        val ux = (ex - sx) / d; val uy = (ey - sy) / d
        val nx = -uy; val ny = ux
        val tl = 3.5f
        val out = FloatList(64)
        out.add(sx); out.add(sy)
        // Position des Ursprungs entlang der Achse
        val o = (ox - sx) * ux + (oy - sy) * uy
        val kMin = ceil((6f - o) / TICK_SPACING).toInt()
        val kMax = kotlin.math.floor((d - arrowLen - 4f - o) / TICK_SPACING).toInt()
        for (k in kMin..kMax) {
            if (k == 0) continue
            val t = o + k * TICK_SPACING
            val tx = sx + ux * t; val ty = sy + uy * t
            out.add(tx); out.add(ty)
            out.add(tx + nx * tl); out.add(ty + ny * tl)
            out.add(tx - nx * tl); out.add(ty - ny * tl)
            out.add(tx); out.add(ty)
        }
        out.add(ex); out.add(ey)
        return out.toArray()
    }

    // -----------------------------------------------------------------------------------------
    // Füllung: dichte Schlangenlinie aus Stiftstrichen (Samsung Notes kennt keine gefüllten Flächen)
    // -----------------------------------------------------------------------------------------

    fun hatchWidth(poly: FloatArray): Float {
        val b = boundsOf(poly)
        return (min(b[2] - b[0], b[3] - b[1]) / 4f).coerceIn(1.5f, 6f)
    }

    /**
     * Füllt das Polygon mit waagerechten Bahnen der Breite [w] (Abstand 0,72·w), die – wo möglich – zu einer
     * einzigen Schlangenlinie verbunden werden. Die Bahnen bleiben w/2 innerhalb des Randes.
     */
    fun serpentine(poly: FloatArray, w: Float, step: Float = 0.72f * w): List<FloatArray> {
        val b = boundsOf(poly)
        val result = ArrayList<FloatArray>()
        var cur = FloatList(64)
        var reverse = false
        fun flush() {
            if (cur.size >= 4) result += cur.toArray()
            cur = FloatList(64)
            reverse = false
        }
        val ys = ArrayList<Float>()
        if (b[3] - b[1] <= w) ys += (b[1] + b[3]) / 2f
        else {
            var y = b[1] + w / 2f
            while (y <= b[3] - w / 2f + 1e-3f) { ys += y; y += step }
            if (ys.isNotEmpty() && b[3] - w / 2f - ys.last() > step * 0.3f) ys += b[3] - w / 2f
        }
        for (y in ys) {
            val xs = scanline(poly, y)
            // Bei genau einer Bahn: auch am oberen/unteren Rand der Strichbreite messen, damit die runden Enden
            // an schrägen oder gebogenen Rändern (z. B. oben an der Ellipse) nicht über die Form hinausragen.
            var lo = if (xs.size == 2) xs[0] else 0f
            var hi = if (xs.size == 2) xs[1] else 0f
            if (xs.size == 2) {
                for (dy in floatArrayOf(-w / 2f + 0.05f, w / 2f - 0.05f)) {
                    val e = scanline(poly, (y + dy).coerceIn(b[1] + 0.01f, b[3] - 0.01f))
                    if (e.size == 2) { lo = max(lo, e[0]); hi = min(hi, e[1]) }
                }
            }
            val segs = ArrayList<Pair<Float, Float>>()
            var i = 0
            while (i + 1 < xs.size) {
                val l = if (xs.size == 2) lo else xs[i]
                val r = if (xs.size == 2) hi else xs[i + 1]
                var x0 = l + w / 2f; var x1 = r - w / 2f
                if (x1 < x0) { val m = (l + r) / 2f; x0 = m; x1 = m }
                if (xs[i + 1] - xs[i] > 0.2f) segs += x0 to x1
                i += 2
            }
            if (segs.size == 1) {
                val (a, bx) = segs[0]
                var sx = if (reverse) bx else a
                var ex = if (reverse) a else bx
                // Verbindung zur vorigen Bahn nur, wenn sie kurz ist (sonst läge sie außerhalb der Form)
                if (cur.size >= 2 && abs(cur[cur.size - 2] - sx) > 4f * step + 2 * w) { flush(); sx = a; ex = bx }
                cur.add(sx); cur.add(y)
                cur.add(if (ex == sx) ex + 0.0625f else ex); cur.add(y)
                reverse = !reverse
            } else {
                flush()
                segs.forEach { (x0, x1) -> result += floatArrayOf(x0, y, if (x1 == x0) x1 + 0.0625f else x1, y) }
            }
        }
        flush()
        return result
    }

    /** Polygon um [d] nach innen versetzt (Gehrung an den Ecken, begrenzt auf 3·d). */
    fun insetPolygon(poly: FloatArray, d: Float): FloatArray {
        val n = poly.size / 2
        var area = 0f
        for (i in 0 until n) {
            val j = (i + 1) % n
            area += poly[2 * i] * poly[2 * j + 1] - poly[2 * j] * poly[2 * i + 1]
        }
        val sign = if (area > 0) 1f else -1f // Bildschirmkoordinaten: y nach unten
        val out = FloatArray(poly.size)
        for (i in 0 until n) {
            val p = (i + n - 1) % n; val q = (i + 1) % n
            fun normal(ax: Float, ay: Float, bx: Float, by: Float): Pair<Float, Float> {
                val dx = bx - ax; val dy = by - ay
                val l = max(1e-6f, hypot(dx, dy))
                // nach innen zeigende Normale
                return (-dy / l * sign) to (dx / l * sign)
            }
            val (n1x, n1y) = normal(poly[2 * p], poly[2 * p + 1], poly[2 * i], poly[2 * i + 1])
            val (n2x, n2y) = normal(poly[2 * i], poly[2 * i + 1], poly[2 * q], poly[2 * q + 1])
            var mx = n1x + n2x; var my = n1y + n2y
            val ml = hypot(mx, my)
            if (ml < 1e-4f) { mx = n1x; my = n1y } else { mx /= ml; my /= ml }
            val cosHalf = max(1f / 3f, mx * n1x + my * n1y)
            out[2 * i] = poly[2 * i] + mx * d / cosHalf
            out[2 * i + 1] = poly[2 * i + 1] + my * d / cosHalf
        }
        return out
    }

    private fun scanline(poly: FloatArray, y: Float): List<Float> {
        val n = poly.size / 2
        val xs = ArrayList<Float>()
        for (i in 0 until n) {
            val j = (i + 1) % n
            val yi = poly[2 * i + 1]; val yj = poly[2 * j + 1]
            if ((yi <= y && yj > y) || (yj <= y && yi > y)) {
                val xi = poly[2 * i]; val xj = poly[2 * j]
                xs += xi + (y - yi) * (xj - xi) / (yj - yi)
            }
        }
        xs.sort()
        return xs
    }

    fun pointInPolygon(poly: FloatArray, x: Float, y: Float): Boolean {
        val n = poly.size / 2
        var inside = false
        var j = n - 1
        for (i in 0 until n) {
            val xi = poly[2 * i]; val yi = poly[2 * i + 1]; val xj = poly[2 * j]; val yj = poly[2 * j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    // -----------------------------------------------------------------------------------------
    // Kontrollpunkte (Bearbeiten wie in GoodNotes)
    // -----------------------------------------------------------------------------------------

    /** Ziehbare Punkte der Form (Paare x, y). */
    fun handles(s: ShapeItem): FloatArray = when (s.kind) {
        ShapeKind.ELLIPSE -> {
            val p = s.pts
            floatArrayOf(p[2], p[3], p[4], p[5], 2 * p[0] - p[2], 2 * p[1] - p[3], 2 * p[0] - p[4], 2 * p[1] - p[5])
        }
        else -> s.pts
    }

    /** Neue Form, wenn Kontrollpunkt [index] nach (x, y) gezogen wird. */
    fun moveHandle(s: ShapeItem, index: Int, x: Float, y: Float): ShapeItem {
        val p = s.pts.copyOf()
        if (s.kind == ShapeKind.ELLIPSE) {
            val cx = p[0]; val cy = p[1]
            when (index) {
                0 -> { p[2] = x; p[3] = y }
                1 -> { p[4] = x; p[5] = y }
                2 -> { p[2] = 2 * cx - x; p[3] = 2 * cy - y }
                else -> { p[4] = 2 * cx - x; p[5] = 2 * cy - y }
            }
        } else {
            p[2 * index] = x; p[2 * index + 1] = y
        }
        return s.copy(pts = p)
    }

    /** Fügt einer Kurve oder einem Polygon nach Kontrollpunkt [after] einen Punkt hinzu. */
    fun insertPoint(s: ShapeItem, after: Int, x: Float, y: Float): ShapeItem {
        val p = s.pts
        val out = FloatArray(p.size + 2)
        System.arraycopy(p, 0, out, 0, (after + 1) * 2)
        out[(after + 1) * 2] = x; out[(after + 1) * 2 + 1] = y
        System.arraycopy(p, (after + 1) * 2, out, (after + 2) * 2, p.size - (after + 1) * 2)
        return s.copy(pts = out)
    }

    /** Entfernt einen Kontrollpunkt (Kurve ≥ 2, Polygon ≥ 3 Punkte bleiben). */
    fun removePoint(s: ShapeItem, index: Int): ShapeItem? {
        val n = s.pts.size / 2
        val min = if (s.kind == ShapeKind.POLYGON) 3 else 2
        if (s.kind != ShapeKind.CURVE && s.kind != ShapeKind.POLYGON || n <= min) return null
        val out = FloatArray(s.pts.size - 2)
        System.arraycopy(s.pts, 0, out, 0, index * 2)
        System.arraycopy(s.pts, (index + 1) * 2, out, index * 2, s.pts.size - (index + 1) * 2)
        return s.copy(pts = out)
    }

    // -----------------------------------------------------------------------------------------
    // Treffer, Grenzen, Stichproben
    // -----------------------------------------------------------------------------------------

    fun boundsOf(pts: FloatArray): FloatArray {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in 0 until pts.size / 2) {
            val x = pts[2 * i]; val y = pts[2 * i + 1]
            l = min(l, x); t = min(t, y); r = max(r, x); b = max(b, y)
        }
        return floatArrayOf(l, t, r, b)
    }

    /** Begrenzung der gezeichneten Striche inkl. halber Strichbreite. */
    fun bounds(strokes: List<RStroke>): FloatArray {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (s in strokes) {
            val bb = boundsOf(s.pts); val h = s.width / 2
            l = min(l, bb[0] - h); t = min(t, bb[1] - h); r = max(r, bb[2] + h); b = max(b, bb[3] + h)
        }
        return floatArrayOf(l, t, r, b)
    }

    fun polylineDistance(pts: FloatArray, x: Float, y: Float): Float {
        val n = pts.size / 2
        if (n == 1) return hypot(pts[0] - x, pts[1] - y)
        var best = Float.MAX_VALUE
        for (i in 0 until n - 1) best = min(best, segDist(x, y, pts[2 * i], pts[2 * i + 1], pts[2 * i + 2], pts[2 * i + 3]))
        return best
    }

    private fun segDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val vx = bx - ax; val vy = by - ay
        val len2 = vx * vx + vy * vy
        if (len2 < 1e-9f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * vx + (py - ay) * vy) / len2).coerceIn(0f, 1f)
        return hypot(px - (ax + t * vx), py - (ay + t * vy))
    }

    /** Berührt der Kreis (x, y, r) das Element? Gefüllte Formen zählen auch innen. */
    fun hitTest(item: Item, strokes: List<RStroke>, x: Float, y: Float, r: Float): Boolean {
        val bb = bounds(strokes)
        if (x < bb[0] - r || x > bb[2] + r || y < bb[1] - r || y > bb[3] + r) return false
        for (s in strokes) if (polylineDistance(s.pts, x, y) <= r + s.width / 2) return true
        if (item is ShapeItem && item.hasFill) fillPolygon(item)?.let { if (pointInPolygon(it, x, y)) return true }
        return false
    }

    /** Stichprobe der Punkte eines Elements (für die Lasso-Auswahl). */
    fun samples(strokes: List<RStroke>): FloatArray {
        val out = FloatList(256)
        for (s in strokes) {
            val n = s.pts.size / 2
            val step = max(1, n / 40)
            var i = 0
            while (i < n) { out.add(s.pts[2 * i]); out.add(s.pts[2 * i + 1]); i += step }
            out.add(s.pts[2 * (n - 1)]); out.add(s.pts[2 * (n - 1) + 1])
        }
        return out.toArray()
    }

    fun angleSnap(x0: Float, y0: Float, x1: Float, y1: Float, toleranceDeg: Float = 4f): Pair<Float, Float> {
        val ang = atan2(y1 - y0, x1 - x0)
        val stepRad = (PI / 4).toFloat()
        val snapped = round(ang / stepRad) * stepRad
        if (abs(ang - snapped) > toleranceDeg * PI.toFloat() / 180f) return x1 to y1
        val d = hypot(x1 - x0, y1 - y0)
        return (x0 + d * cos(snapped)) to (y0 + d * sin(snapped))
    }
}
