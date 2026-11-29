package de.nachhilfemanager.skizze.model

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Ein Strich in Samsung-Notes-Seiteneinheiten (Standardseite 720 × 1018).
 * [points] ist die bereits geglättete Linie als Paare (x, y) – genau diese Punkte gehen an Samsung Notes.
 */
class Stroke(
    val id: Long,
    val color: Int,
    val size: Float,
    val points: FloatArray,
) {
    val pointCount: Int get() = points.size / 2
    fun x(i: Int) = points[i * 2]
    fun y(i: Int) = points[i * 2 + 1]

    /** Begrenzung der Mittellinie: [left, top, right, bottom]. */
    val bounds: FloatArray by lazy {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in 0 until pointCount) {
            l = min(l, x(i)); t = min(t, y(i)); r = max(r, x(i)); b = max(b, y(i))
        }
        floatArrayOf(l, t, r, b)
    }

    /** Berührt der Kreis (cx, cy, radius) den Strich? */
    fun hitTest(cx: Float, cy: Float, radius: Float): Boolean {
        val bb = bounds
        val tol = radius + size / 2f
        if (cx < bb[0] - tol || cx > bb[2] + tol || cy < bb[1] - tol || cy > bb[3] + tol) return false
        val tol2 = tol * tol
        if (pointCount == 1) return dist2(cx, cy, x(0), y(0)) <= tol2
        for (i in 0 until pointCount - 1) {
            if (segmentDist2(cx, cy, x(i), y(i), x(i + 1), y(i + 1)) <= tol2) return true
        }
        return false
    }

    private fun dist2(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = ax - bx; val dy = ay - by
        return dx * dx + dy * dy
    }

    private fun segmentDist2(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val vx = bx - ax; val vy = by - ay
        val len2 = vx * vx + vy * vy
        if (len2 < 1e-6f) return dist2(px, py, ax, ay)
        val t = (((px - ax) * vx + (py - ay) * vy) / len2).coerceIn(0f, 1f)
        return dist2(px, py, ax + t * vx, ay + t * vy)
    }
}

/** Seitenformat. Maße wie in Samsung Notes. */
enum class PageFormat(val width: Int, val height: Int) {
    PORTRAIT(720, 1018),
    LANDSCAPE(1018, 720),
}

/** Hilfshintergrund – nur in dieser App sichtbar, er wird nicht an Samsung Notes übertragen. */
enum class PageBackground { PLAIN, GRID, LINES, DOTS }

/** Die aktuelle Skizze: eine Seite mit Strichen. */
class SketchDocument(
    var format: PageFormat = PageFormat.PORTRAIT,
    val strokes: MutableList<Stroke> = mutableListOf(),
) {
    private var nextId = (strokes.maxOfOrNull { it.id } ?: 0L) + 1L

    fun newId(): Long = nextId++

    val isEmpty: Boolean get() = strokes.isEmpty()

    fun writeTo(out: OutputStream) {
        val d = DataOutputStream(out.buffered())
        d.writeInt(MAGIC)
        d.writeInt(VERSION)
        d.writeByte(format.ordinal)
        d.writeInt(strokes.size)
        for (s in strokes) {
            d.writeLong(s.id)
            d.writeInt(s.color)
            d.writeFloat(s.size)
            d.writeInt(s.pointCount)
            for (v in s.points) d.writeFloat(v)
        }
        d.flush()
    }

    companion object {
        private const val MAGIC = 0x534B5A31 // "SKZ1"
        private const val VERSION = 1

        fun readFrom(input: InputStream): SketchDocument {
            val d = DataInputStream(input.buffered())
            require(d.readInt() == MAGIC) { "Keine Skizzendatei" }
            val version = d.readInt()
            require(version <= VERSION) { "Skizzenformat $version wird nicht unterstützt" }
            val format = PageFormat.entries[d.readByte().toInt()]
            val n = d.readInt()
            val list = ArrayList<Stroke>(n)
            repeat(n) {
                val id = d.readLong()
                val color = d.readInt()
                val size = d.readFloat()
                val pc = d.readInt()
                list.add(Stroke(id, color, size, FloatArray(pc * 2) { d.readFloat() }))
            }
            return SketchDocument(format, list)
        }
    }
}

/** Geometrie der Stiftstriche: Ausdünnen und Glätten der Rohpunkte. */
object StrokeGeometry {

    /** Entfernt Punkte, die näher als [minDistance] am letzten behaltenen Punkt liegen (Endpunkt bleibt). */
    fun thin(xy: FloatArray, minDistance: Float): FloatArray {
        val n = xy.size / 2
        if (n <= 2) return xy
        val out = FloatArray(xy.size)
        var k = 0
        fun add(i: Int) { out[k++] = xy[i * 2]; out[k++] = xy[i * 2 + 1] }
        add(0)
        var lx = xy[0]; var ly = xy[1]
        val md2 = minDistance * minDistance
        for (i in 1 until n - 1) {
            val dx = xy[i * 2] - lx; val dy = xy[i * 2 + 1] - ly
            if (dx * dx + dy * dy >= md2) { add(i); lx = xy[i * 2]; ly = xy[i * 2 + 1] }
        }
        add(n - 1)
        return out.copyOf(k)
    }

    /**
     * Glättet die Linie mit quadratischen Bézierkurven durch die Mittelpunkte und tastet sie in Schritten von
     * höchstens [step] Einheiten ab. Start- und Endpunkt bleiben exakt erhalten.
     */
    fun smooth(xy: FloatArray, step: Float = 0.75f): FloatArray {
        val n = xy.size / 2
        if (n <= 2) return xy
        val out = FloatList(xy.size * 2)
        out.add(xy[0]); out.add(xy[1])
        var sx = xy[0]; var sy = xy[1] // Start des aktuellen Abschnitts
        for (i in 1 until n - 1) {
            val cx = xy[i * 2]; val cy = xy[i * 2 + 1]
            val ex = if (i == n - 2) xy[(i + 1) * 2] else (cx + xy[(i + 1) * 2]) / 2f
            val ey = if (i == n - 2) xy[(i + 1) * 2 + 1] else (cy + xy[(i + 1) * 2 + 1]) / 2f
            val len = hypot(cx - sx, cy - sy) + hypot(ex - cx, ey - cy)
            val steps = max(1, ceil(len / step).toInt())
            for (k in 1..steps) {
                val t = k.toFloat() / steps
                val u = 1f - t
                out.add(u * u * sx + 2 * u * t * cx + t * t * ex)
                out.add(u * u * sy + 2 * u * t * cy + t * t * ey)
            }
            sx = ex; sy = ey
        }
        return out.toArray()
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
