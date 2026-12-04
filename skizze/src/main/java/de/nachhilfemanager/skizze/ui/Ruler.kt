package de.nachhilfemanager.skizze.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Lineal oder Geodreieck auf der Seite. */
enum class RulerKind(val label: String) { NONE("Aus"), RULER("Lineal"), SET_SQUARE("Geodreieck") }

/**
 * Lineal (30 cm) und Geodreieck (16 cm) wie echte Zeichengeräte: Sie liegen auf der Seite (Seiteneinheiten,
 * 36 Einheiten = 1 cm), lassen sich verschieben und drehen, und Striche an einer Kante laufen genau an ihr entlang.
 *
 * Lokale Koordinaten: x entlang der Kante, y senkrecht dazu; das Geodreieck hat die lange Kante (Hypotenuse)
 * auf y = 0 und die Spitze bei y = −H.
 */
class Ruler {
    var kind = RulerKind.NONE
    var cx = 360f
    var cy = 500f
    /** Drehung im Bogenmaß. */
    var angle = 0f

    class Edge(val ax: Float, val ay: Float, val bx: Float, val by: Float, val nx: Float, val ny: Float)

    fun toLocal(x: Float, y: Float): Pair<Float, Float> {
        val c = cos(angle); val s = sin(angle)
        val dx = x - cx; val dy = y - cy
        return (c * dx + s * dy) to (-s * dx + c * dy)
    }

    fun toWorld(lx: Float, ly: Float): Pair<Float, Float> {
        val c = cos(angle); val s = sin(angle)
        return (cx + c * lx - s * ly) to (cy + s * lx + c * ly)
    }

    /** Umriss in lokalen Koordinaten (Eckpunkte im Uhrzeigersinn). */
    private fun localPolygon(): FloatArray = when (kind) {
        RulerKind.RULER -> floatArrayOf(-RULER_L / 2, -RULER_W / 2, RULER_L / 2, -RULER_W / 2, RULER_L / 2, RULER_W / 2, -RULER_L / 2, RULER_W / 2)
        RulerKind.SET_SQUARE -> floatArrayOf(-SQ_L / 2, 0f, 0f, -SQ_L / 2, SQ_L / 2, 0f)
        RulerKind.NONE -> FloatArray(0)
    }

    fun contains(x: Float, y: Float): Boolean {
        if (kind == RulerKind.NONE) return false
        val (lx, ly) = toLocal(x, y)
        return when (kind) {
            RulerKind.RULER -> abs(lx) <= RULER_L / 2 && abs(ly) <= RULER_W / 2
            RulerKind.SET_SQUARE -> ly <= 0f && ly >= -SQ_L / 2 + abs(lx)
            RulerKind.NONE -> false
        }
    }

    /** Kanten, an denen gezeichnet werden kann (Seiteneinheiten), mit nach außen zeigender Normale. */
    fun edges(): List<Edge> {
        val poly = localPolygon()
        val n = poly.size / 2
        if (n == 0) return emptyList()
        val out = ArrayList<Edge>()
        for (i in 0 until n) {
            // Beim Lineal nur die beiden langen Kanten
            if (kind == RulerKind.RULER && (i == 1 || i == 3)) continue
            val ax = poly[2 * i]; val ay = poly[2 * i + 1]
            val bx = poly[(2 * i + 2) % poly.size]; val by = poly[(2 * i + 3) % poly.size]
            val len = hypot(bx - ax, by - ay)
            // Polygon im Uhrzeigersinn (y nach unten): Außen-Normale = (dy, −dx)
            var nx = (by - ay) / len; var ny = -(bx - ax) / len
            // Sicherheitshalber prüfen: Normale zeigt vom Schwerpunkt weg
            val mx = (ax + bx) / 2; val my = (ay + by) / 2
            val gx = (0 until n).sumOf { poly[2 * it].toDouble() }.toFloat() / n
            val gy = (0 until n).sumOf { poly[2 * it + 1].toDouble() }.toFloat() / n
            if ((mx - gx) * nx + (my - gy) * ny < 0) { nx = -nx; ny = -ny }
            val (wax, way) = toWorld(ax, ay); val (wbx, wby) = toWorld(bx, by)
            val c = cos(angle); val s = sin(angle)
            out += Edge(wax, way, wbx, wby, c * nx - s * ny, s * nx + c * ny)
        }
        return out
    }

    /**
     * Kante für einen Strich, der bei (x, y) beginnt: Liegt der Punkt auf dem Gerät oder höchstens [maxDist]
     * außerhalb einer Kante, wird diese Kante genommen.
     */
    fun snapEdge(x: Float, y: Float, maxDist: Float): Edge? {
        if (kind == RulerKind.NONE) return null
        val inside = contains(x, y)
        var best: Edge? = null
        var bestD = Float.MAX_VALUE
        for (e in edges()) {
            val t = project(e, x, y)
            if (t < -0.02f || t > 1.02f) continue
            val px = e.ax + (e.bx - e.ax) * t; val py = e.ay + (e.by - e.ay) * t
            val d = hypot(x - px, y - py)
            if ((inside || d <= maxDist) && d < bestD) { best = e; bestD = d }
        }
        return best
    }

    private fun project(e: Edge, x: Float, y: Float): Float {
        val dx = e.bx - e.ax; val dy = e.by - e.ay
        return ((x - e.ax) * dx + (y - e.ay) * dy) / (dx * dx + dy * dy)
    }

    /** Punkt auf die Kante legen, um [offset] nach außen versetzt (halbe Strichbreite). */
    fun snapPoint(e: Edge, x: Float, y: Float, offset: Float): Pair<Float, Float> {
        val t = project(e, x, y).coerceIn(0f, 1f)
        return (e.ax + (e.bx - e.ax) * t + e.nx * offset) to (e.ay + (e.by - e.ay) * t + e.ny * offset)
    }

    /** Winkel in Grad (0–179), wie er auf dem Gerät angezeigt wird. */
    fun degrees(): Int {
        var d = Math.toDegrees(angle.toDouble()).roundToInt() % 180
        if (d < 0) d += 180
        return d
    }

    /** Rastet bei Vielfachen von 15° ein (±2,5°). Gibt true zurück, wenn gerade eingerastet. */
    fun snapAngle(): Boolean {
        val step = (PI / 12).toFloat()
        val k = (angle / step).roundToInt()
        val target = k * step
        return if (abs(angle - target) < Math.toRadians(2.5).toFloat()) { angle = target; true } else false
    }

    // -----------------------------------------------------------------------------------------
    // Zeichnen (Bildschirm): sx/sy wandeln Seiteneinheiten in px, scale = px je Einheit
    // -----------------------------------------------------------------------------------------

    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, sx: (Float) -> Float, sy: (Float) -> Float, scale: Float, density: Float, dark: Boolean, active: Boolean, locked: Boolean = false) {
        if (kind == RulerKind.NONE) return
        val poly = localPolygon()
        val path = Path()
        for (i in 0 until poly.size / 2) {
            val (wx, wy) = toWorld(poly[2 * i], poly[2 * i + 1])
            if (i == 0) path.moveTo(sx(wx), sy(wy)) else path.lineTo(sx(wx), sy(wy))
        }
        path.close()
        body.color = if (dark) 0xB82A2F3A.toInt() else 0xC8F4F7FB.toInt()
        body.setShadowLayer(10f * density, 0f, 3f * density, 0x33000000)
        canvas.drawPath(path, body)
        outline.color = if (active) 0xFF3E7BFA.toInt() else 0xFF8D97A8.toInt()
        outline.strokeWidth = (if (active) 1.8f else 1.2f) * density
        canvas.drawPath(path, outline)

        val ink = if (dark) 0xFFD7DCE5.toInt() else 0xFF4A5363.toInt()
        tick.color = ink
        tick.strokeWidth = 1f * density
        text.color = ink
        text.textSize = 10f * density
        val mm = MM * scale
        fun line(lx0: Float, ly0: Float, lx1: Float, ly1: Float) {
            val (ax, ay) = toWorld(lx0, ly0); val (bx, by) = toWorld(lx1, ly1)
            canvas.drawLine(sx(ax), sy(ay), sx(bx), sy(by), tick)
        }
        fun label(lx: Float, ly: Float, s: String) {
            val (wx, wy) = toWorld(lx, ly)
            canvas.save()
            canvas.rotate(Math.toDegrees(angle.toDouble()).toFloat(), sx(wx), sy(wy))
            canvas.drawText(s, sx(wx), sy(wy) + text.textSize * 0.35f, text)
            canvas.restore()
        }

        when (kind) {
            RulerKind.RULER -> {
                // Millimeter-Skala an beiden langen Kanten, Zahlen je Zentimeter
                val zero = -RULER_L / 2 + MM * 5
                val count = ((RULER_L - MM * 10) / MM).toInt()
                for (k in 0..count) {
                    val x = zero + k * MM
                    val len = when { k % 10 == 0 -> MM * 4f; k % 5 == 0 -> MM * 2.6f; else -> MM * 1.6f }
                    if (k % 5 != 0 && mm < 2.5f) continue
                    line(x, -RULER_W / 2, x, -RULER_W / 2 + len)
                    line(x, RULER_W / 2, x, RULER_W / 2 - len)
                    if (k % 10 == 0 && mm * 10 > text.textSize * 1.6f) label(x, -RULER_W / 2 + MM * 7f, (k / 10).toString())
                }
                label(0f, MM * 2.5f, "${degrees()}°")
            }
            RulerKind.SET_SQUARE -> {
                // Zentimeter-Skala auf der langen Kante, von der Mitte aus
                val half = (SQ_L / 2 / MM).toInt() - 3
                for (k in -half..half) {
                    val x = k * MM
                    val len = when { k % 10 == 0 -> MM * 4f; k % 5 == 0 -> MM * 2.6f; else -> MM * 1.6f }
                    if (k % 5 != 0 && mm < 2.5f) continue
                    line(x, 0f, x, -len)
                    if (k % 10 == 0 && k != 0 && mm * 10 > text.textSize * 1.6f) label(x, -MM * 6.5f, abs(k / 10).toString())
                }
                // Mitte und Senkrechte zur Spitze
                line(0f, 0f, 0f, -SQ_L / 2 + MM * 8)
                // Winkelskala (Halbkreis um die Mitte der langen Kante)
                val r = SQ_L * 0.31f
                for (deg in 0..180) {
                    val big = deg % 10 == 0
                    if (!big && deg % 5 != 0 && r * scale * PI.toFloat() / 180f < 2.2f) continue
                    val a = Math.toRadians(deg.toDouble())
                    val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
                    val len = if (big) MM * 3.5f else if (deg % 5 == 0) MM * 2.4f else MM * 1.4f
                    line(r * ca, -r * sa, (r - len) * ca, -(r - len) * sa)
                    if (big && deg in 20..160 && r * scale * 0.17f > text.textSize * 1.2f) {
                        val rl = r - MM * 6.5f
                        label(rl * ca, -rl * sa, deg.toString())
                    }
                }
                label(0f, -SQ_L * 0.42f + MM * 9, "${degrees()}°")
            }
            RulerKind.NONE -> Unit
        }
        // Mittelpunkt (Dreh-Hinweis) bzw. Schloss, wenn gesperrt
        val (mx, my) = toWorld(0f, if (kind == RulerKind.SET_SQUARE) -MM * 12f else MM * 7f)
        badge.color = outline.color
        if (locked) {
            val x = sx(mx); val y = sy(my); val d = density
            tick.color = ink; tick.strokeWidth = 1.6f * d
            canvas.drawRoundRect(x - 6f * d, y - 2f * d, x + 6f * d, y + 7f * d, 2f * d, 2f * d, badge)
            canvas.drawArc(x - 4f * d, y - 8f * d, x + 4f * d, y + 2f * d, 180f, 180f, false, tick)
        } else {
            val (cx0, cy0) = toWorld(0f, if (kind == RulerKind.SET_SQUARE) -MM * 0.01f else 0f)
            canvas.drawCircle(sx(cx0), sy(cy0), 2.2f * density, badge)
        }
    }

    companion object {
        /** 1 mm in Seiteneinheiten (720 Einheiten ≈ 20 cm). */
        const val MM = 3.6f
        const val RULER_L = MM * 300
        const val RULER_W = MM * 22
        const val SQ_L = MM * 160

        fun angleOf(x0: Float, y0: Float, x1: Float, y1: Float): Float = atan2(y1 - y0, x1 - x0)

        @Suppress("unused")
        private fun clamp(v: Float, lo: Float, hi: Float) = max(lo, min(hi, v))
    }
}
