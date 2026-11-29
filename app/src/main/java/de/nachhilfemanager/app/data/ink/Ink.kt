package de.nachhilfemanager.app.data.ink

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Art eines gespeicherten Strichs. Unterstreichungen werden als gerade PEN/HIGHLIGHTER-Striche gespeichert. */
enum class StrokeKind { PEN, HIGHLIGHTER }

/**
 * Ein Strich auf einer PDF-Seite.
 * Koordinaten liegen im Seitenkoordinatensystem der gerenderten Seite in PDF-Punkten (1/72 Zoll),
 * Ursprung oben links – unabhängig von Zoom und Bildschirmauflösung.
 *
 * [points] enthält Tripel (x, y, druck).
 */
class InkStroke(
    val id: Long,
    val kind: StrokeKind,
    val color: Int,
    val width: Float,
    val points: FloatArray,
) {
    val pointCount: Int get() = points.size / 3

    fun x(i: Int) = points[i * 3]
    fun y(i: Int) = points[i * 3 + 1]
    fun pressure(i: Int) = points[i * 3 + 2]

    /** Begrenzungsrechteck inkl. halber Strichbreite: [left, top, right, bottom]. */
    val bounds: FloatArray by lazy {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in 0 until pointCount) {
            l = min(l, x(i)); t = min(t, y(i)); r = max(r, x(i)); b = max(b, y(i))
        }
        val h = width
        floatArrayOf(l - h, t - h, r + h, b + h)
    }

    /** Prüft, ob der Kreis (cx, cy, radius) den Strich berührt. */
    fun hitTest(cx: Float, cy: Float, radius: Float): Boolean {
        val bb = bounds
        if (cx < bb[0] - radius || cx > bb[2] + radius || cy < bb[1] - radius || cy > bb[3] + radius) return false
        val tol = radius + width / 2f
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
        var t = ((px - ax) * vx + (py - ay) * vy) / len2
        t = t.coerceIn(0f, 1f)
        return dist2(px, py, ax + t * vx, ay + t * vy)
    }
}

/** Alle Annotationen eines Dokuments, nach Seitenindex. */
class DocumentInk(val pages: MutableMap<Int, MutableList<InkStroke>> = mutableMapOf()) {

    fun strokes(page: Int): List<InkStroke> = pages[page] ?: emptyList()

    fun add(page: Int, stroke: InkStroke) {
        pages.getOrPut(page) { mutableListOf() }.add(stroke)
    }

    fun remove(page: Int, ids: Set<Long>) {
        pages[page]?.removeAll { it.id in ids }
        if (pages[page]?.isEmpty() == true) pages.remove(page)
    }

    val isEmpty: Boolean get() = pages.values.all { it.isEmpty() }

    val strokeCount: Int get() = pages.values.sumOf { it.size }

    fun nextId(): Long = (pages.values.flatten().maxOfOrNull { it.id } ?: 0L) + 1L

    fun deepCopy(): DocumentInk = DocumentInk(
        pages.mapValues { (_, list) -> list.toMutableList() }.toMutableMap(),
    )

    // -----------------------------------------------------------------------------------------
    // Binärformat (kompakt, versioniert)
    // -----------------------------------------------------------------------------------------

    fun writeTo(out: OutputStream) {
        val d = DataOutputStream(out.buffered())
        d.writeInt(MAGIC)
        d.writeInt(VERSION)
        val nonEmpty = pages.filterValues { it.isNotEmpty() }
        d.writeInt(nonEmpty.size)
        for ((page, strokes) in nonEmpty.toSortedMap()) {
            d.writeInt(page)
            d.writeInt(strokes.size)
            for (s in strokes) {
                d.writeLong(s.id)
                d.writeByte(s.kind.ordinal)
                d.writeInt(s.color)
                d.writeFloat(s.width)
                d.writeInt(s.pointCount)
                for (v in s.points) d.writeFloat(v)
            }
        }
        d.flush()
    }

    companion object {
        private const val MAGIC = 0x4E48494E // "NHIN"
        private const val VERSION = 1

        fun readFrom(input: InputStream): DocumentInk {
            val d = DataInputStream(input.buffered())
            require(d.readInt() == MAGIC) { "Keine gültige Annotationsdatei" }
            val version = d.readInt()
            require(version <= VERSION) { "Annotationsformat $version wird nicht unterstützt" }
            val result = DocumentInk()
            val pageCount = d.readInt()
            repeat(pageCount) {
                val page = d.readInt()
                val n = d.readInt()
                val list = ArrayList<InkStroke>(n)
                repeat(n) {
                    val id = d.readLong()
                    val kind = StrokeKind.entries[d.readByte().toInt()]
                    val color = d.readInt()
                    val width = d.readFloat()
                    val pc = d.readInt()
                    val pts = FloatArray(pc * 3) { d.readFloat() }
                    list.add(InkStroke(id, kind, color, width, pts))
                }
                result.pages[page] = list
            }
            return result
        }

        /** Reduziert Punktdichte (Ramer-Douglas-Peucker-ähnlich, nur Distanzfilter) für kompakte Speicherung. */
        fun simplify(points: FloatArray, minDistance: Float): FloatArray {
            val n = points.size / 3
            if (n <= 2) return points
            val out = ArrayList<Float>(points.size)
            fun add(i: Int) { out.add(points[i * 3]); out.add(points[i * 3 + 1]); out.add(points[i * 3 + 2]) }
            add(0)
            var lx = points[0]; var ly = points[1]
            val md2 = minDistance * minDistance
            for (i in 1 until n - 1) {
                val x = points[i * 3]; val y = points[i * 3 + 1]
                val dx = x - lx; val dy = y - ly
                if (dx * dx + dy * dy >= md2) { add(i); lx = x; ly = y }
            }
            add(n - 1)
            return out.toFloatArray()
        }

        fun length(points: FloatArray): Float {
            var len = 0f
            for (i in 1 until points.size / 3) {
                val dx = points[i * 3] - points[(i - 1) * 3]
                val dy = points[i * 3 + 1] - points[(i - 1) * 3 + 1]
                len += sqrt(dx * dx + dy * dy)
            }
            return len
        }
    }
}
