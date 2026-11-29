package de.nachhilfemanager.skizze.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * „Zeichnen und halten“: erkennt aus einem freihändigen Strich eine saubere Form.
 * - fast gerade → gerade Linie (rastet bei 0°/45°/90° ein)
 * - offen und gebogen → glatte Kurve mit Kontrollpunkten (z. B. ein Funktionsgraph)
 * - geschlossen → Kreis/Ellipse, Rechteck, Dreieck oder Vieleck
 */
object ShapeRecognizer {

    class Result(val kind: ShapeKind, val pts: FloatArray, val arrowEnd: Boolean = false)

    /** Spitze eines „V“ (für Pfeilspitzen, die an eine vorhandene Linie gezeichnet werden). */
    class Vee(val tipX: Float, val tipY: Float, val size: Float)

    fun recognize(xy: FloatArray): Result? {
        val n = xy.size / 2
        if (n < 2) return null
        val bb = ItemRender.boundsOf(xy)
        val diag = hypot(bb[2] - bb[0], bb[3] - bb[1])
        if (diag < 6f) return null
        val length = pathLength(xy)
        val x0 = xy[0]; val y0 = xy[1]; val x1 = xy[2 * (n - 1)]; val y1 = xy[2 * (n - 1) + 1]
        val gap = hypot(x1 - x0, y1 - y0)
        val closed = gap < 0.25f * diag && length > 1.5f * diag

        if (!closed) {
            arrowInOneStroke(xy, diag)?.let { return it }
            val chord = gap
            var maxDev = 0f
            for (i in 0 until n) maxDev = max(maxDev, distToLine(xy[2 * i], xy[2 * i + 1], x0, y0, x1, y1))
            if (chord > 4f && maxDev < max(3f, 0.07f * chord)) {
                val (ex, ey) = ItemRender.angleSnap(x0, y0, x1, y1)
                return Result(ShapeKind.LINE, floatArrayOf(x0, y0, ex, ey))
            }
            return Result(ShapeKind.CURVE, curvePoints(xy))
        }
        return closedShape(xy, diag)
    }

    /**
     * Pfeil in einem Zug: gerader Schaft bis zur Spitze, dann ein kurzer Flügel zurück (Winkel < 60°).
     * Ergebnis: Linie mit Pfeilspitze am Ende.
     */
    private fun arrowInOneStroke(xy: FloatArray, diag: Float): Result? {
        val v = rdp(xy, max(2.5f, 0.06f * diag))
        val k = v.size / 2
        if (k < 3 || k > 5) return null
        val tipI = k - 2
        val tx = v[2 * tipI]; val ty = v[2 * tipI + 1]
        val sx = v[0]; val sy = v[1]
        val wx = v[2 * (k - 1)]; val wy = v[2 * (k - 1) + 1]
        val shaft = hypot(tx - sx, ty - sy)
        val wing = hypot(wx - tx, wy - ty)
        if (shaft < 20f || wing > 0.45f * shaft || wing < 0.06f * shaft) return null
        // Schaft muss gerade sein (alle Punkte bis zur Spitze nahe der Verbindungslinie)
        var tip = 0; var best = Float.MAX_VALUE
        val n = xy.size / 2
        for (i in 0 until n) {
            val d = hypot(xy[2 * i] - tx, xy[2 * i + 1] - ty)
            if (d < best) { best = d; tip = i }
        }
        for (i in 0..tip) if (distToLine(xy[2 * i], xy[2 * i + 1], sx, sy, tx, ty) > max(3f, 0.07f * shaft)) return null
        // Flügel zeigt zurück: Winkel zwischen Schaftrichtung (rückwärts) und Flügel < 60°
        val bx = sx - tx; val by = sy - ty
        val cosA = (bx * (wx - tx) + by * (wy - ty)) / max(1e-3f, shaft * wing)
        if (cosA < 0.5f) return null
        val (ex, ey) = ItemRender.angleSnap(sx, sy, tx, ty)
        return Result(ShapeKind.LINE, floatArrayOf(sx, sy, ex, ey), arrowEnd = true)
    }

    /** Erkennt ein kleines „V“ (zwei Schenkel, spitzer Winkel) – z. B. eine nachträglich gezeichnete Pfeilspitze. */
    fun vee(xy: FloatArray): Vee? {
        val bb = ItemRender.boundsOf(xy)
        val diag = hypot(bb[2] - bb[0], bb[3] - bb[1])
        if (diag < 4f) return null
        val v = rdp(xy, max(1.5f, 0.12f * diag))
        if (v.size / 2 != 3) return null
        val ax = v[0] - v[2]; val ay = v[1] - v[3]
        val cx = v[4] - v[2]; val cy = v[5] - v[3]
        val la = hypot(ax, ay); val lc = hypot(cx, cy)
        if (la < 3f || lc < 3f || max(la, lc) > 2.5f * min(la, lc)) return null
        val cosA = (ax * cx + ay * cy) / (la * lc)
        if (cosA < -0.2f) return null // stumpfer als ~100°: kein Pfeilkopf
        return Vee(v[2], v[3], max(la, lc))
    }

    /** Kontrollpunkte einer glatten Kurve durch den Strich (3–10 Punkte). */
    fun curvePoints(xy: FloatArray): FloatArray {
        val bb = ItemRender.boundsOf(xy)
        val diag = max(1f, hypot(bb[2] - bb[0], bb[3] - bb[1]))
        var eps = max(2f, 0.025f * diag)
        var pts = rdp(xy, eps)
        var guard = 0
        while (pts.size / 2 > 10 && guard++ < 12) { eps *= 1.4f; pts = rdp(xy, eps) }
        if (pts.size / 2 == 2 && xy.size / 2 >= 3) {
            // Mindestens ein Mittelpunkt, damit die Kurve bearbeitbar ist
            val m = farthestFromChord(xy)
            pts = floatArrayOf(pts[0], pts[1], xy[2 * m], xy[2 * m + 1], pts[2], pts[3])
        }
        return pts
    }

    private fun closedShape(xy: FloatArray, diag: Float): Result {
        val loop = resampleClosed(xy, 96)
        val m = loop.size / 2
        // Ellipse über Hauptachsen (Kovarianz) anpassen
        var cx = 0f; var cy = 0f
        for (i in 0 until m) { cx += loop[2 * i]; cy += loop[2 * i + 1] }
        cx /= m; cy /= m
        var sxx = 0f; var syy = 0f; var sxy = 0f
        for (i in 0 until m) {
            val dx = loop[2 * i] - cx; val dy = loop[2 * i + 1] - cy
            sxx += dx * dx; syy += dy * dy; sxy += dx * dy
        }
        sxx /= m; syy /= m; sxy /= m
        var theta = 0.5f * atan2(2 * sxy, sxx - syy)
        val co = cos(theta); val si = sin(theta)
        // Halbachsen aus der Ausdehnung entlang der Hauptachsen (passt sichtbar zum gezeichneten Strich)
        var minU = Float.MAX_VALUE; var maxU = -Float.MAX_VALUE; var minV = Float.MAX_VALUE; var maxV = -Float.MAX_VALUE
        for (i in 0 until m) {
            val dx = loop[2 * i] - cx; val dy = loop[2 * i + 1] - cy
            val u = dx * co + dy * si; val v = -dx * si + dy * co
            minU = minOf(minU, u); maxU = maxOf(maxU, u); minV = minOf(minV, v); maxV = maxOf(maxV, v)
        }
        var rx = (maxU - minU) / 2; var ry = (maxV - minV) / 2
        val du = (maxU + minU) / 2; val dv = (maxV + minV) / 2
        cx += du * co - dv * si; cy += du * si + dv * co
        var err = 0f
        for (i in 0 until m) {
            val dx = loop[2 * i] - cx; val dy = loop[2 * i + 1] - cy
            val u = dx * co + dy * si; val v = -dx * si + dy * co
            err += abs(sqrt((u / max(rx, 1e-3f)).let { it * it } + (v / max(ry, 1e-3f)).let { it * it }) - 1f)
        }
        err /= m

        val corners = polygonCorners(loop, 0.085f * diag, 0.12f * diag)
        val k = corners.size / 2

        if (err < 0.075f || (k !in 3..8 && err < 0.16f)) {
            // Fast kreisrund → Kreis; fast achsparallel → nicht gedreht
            if (abs(rx - ry) < 0.12f * max(rx, ry)) { val r = (rx + ry) / 2; rx = r; ry = r; theta = 0f }
            // Winkel der Hauptachse zur Waagerechten (0…90°)
            val deg = abs((theta * 180 / PI).toFloat())
            if (deg < 8f || deg > 82f) {
                // auf die nächste Achse drehen; senkrechte Hauptachse → Radien tauschen
                if (deg > 45f) { val t = rx; rx = ry; ry = t }
                theta = 0f
            }
            val c2 = cos(theta); val s2 = sin(theta)
            return Result(
                ShapeKind.ELLIPSE,
                floatArrayOf(cx, cy, cx + rx * c2, cy + rx * s2, cx - ry * s2, cy + ry * c2),
            )
        }
        if (k == 4 && isRectangular(corners)) return Result(ShapeKind.POLYGON, rectangleFrom(loop, corners))
        if (k in 3..8) return Result(ShapeKind.POLYGON, corners)
        return Result(ShapeKind.POLYGON, rdp(loop, 0.04f * diag).let { it.copyOf(it.size - 2) })
    }

    private fun isRectangular(c: FloatArray): Boolean {
        for (i in 0 until 4) {
            val p = (i + 3) % 4; val q = (i + 1) % 4
            val ax = c[2 * p] - c[2 * i]; val ay = c[2 * p + 1] - c[2 * i + 1]
            val bx = c[2 * q] - c[2 * i]; val by = c[2 * q + 1] - c[2 * i + 1]
            val cosA = (ax * bx + ay * by) / max(1e-3f, hypot(ax, ay) * hypot(bx, by))
            if (abs(cosA) > 0.3f) return false // weiter als ±17° vom rechten Winkel
        }
        return true
    }

    /** Rechteck in Richtung der längsten Seite, fast waagerecht → achsparallel. */
    private fun rectangleFrom(loop: FloatArray, c: FloatArray): FloatArray {
        var best = 0; var bestLen = 0f
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            val l = hypot(c[2 * j] - c[2 * i], c[2 * j + 1] - c[2 * i + 1])
            if (l > bestLen) { bestLen = l; best = i }
        }
        val j = (best + 1) % 4
        var ang = atan2(c[2 * j + 1] - c[2 * best + 1], c[2 * j] - c[2 * best])
        val deg = ((ang * 180 / PI).toFloat() % 90f + 90f) % 90f
        if (deg < 7f || deg > 83f) ang = 0f
        val co = cos(ang); val si = sin(ang)
        var minU = Float.MAX_VALUE; var maxU = -Float.MAX_VALUE; var minV = Float.MAX_VALUE; var maxV = -Float.MAX_VALUE
        for (i in 0 until 4) {
            val x = c[2 * i]; val y = c[2 * i + 1]
            val u = x * co + y * si; val v = -x * si + y * co
            minU = minOf(minU, u); maxU = maxOf(maxU, u); minV = minOf(minV, v); maxV = maxOf(maxV, v)
        }
        fun back(u: Float, v: Float) = floatArrayOf(u * co - v * si, u * si + v * co)
        return back(minU, minV) + back(maxU, minV) + back(maxU, maxV) + back(minU, maxV)
    }

    // -----------------------------------------------------------------------------------------

    private fun pathLength(xy: FloatArray): Float {
        var l = 0f
        for (i in 1 until xy.size / 2) l += hypot(xy[2 * i] - xy[2 * i - 2], xy[2 * i + 1] - xy[2 * i - 1])
        return l
    }

    private fun distToLine(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val d = hypot(bx - ax, by - ay)
        if (d < 1e-4f) return hypot(px - ax, py - ay)
        return abs((bx - ax) * (ay - py) - (ax - px) * (by - ay)) / d
    }

    private fun farthestFromChord(xy: FloatArray): Int {
        val n = xy.size / 2
        var best = n / 2; var bd = -1f
        for (i in 1 until n - 1) {
            val d = distToLine(xy[2 * i], xy[2 * i + 1], xy[0], xy[1], xy[2 * n - 2], xy[2 * n - 1])
            if (d > bd) { bd = d; best = i }
        }
        return best
    }

    /** Ramer-Douglas-Peucker für offene Linien. */
    fun rdp(xy: FloatArray, eps: Float): FloatArray {
        val n = xy.size / 2
        if (n <= 2) return xy
        val keep = BooleanArray(n)
        keep[0] = true; keep[n - 1] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to n - 1)
        while (stack.isNotEmpty()) {
            val (a, b) = stack.removeLast()
            var idx = -1; var md = 0f
            for (i in a + 1 until b) {
                val d = distToLine(xy[2 * i], xy[2 * i + 1], xy[2 * a], xy[2 * a + 1], xy[2 * b], xy[2 * b + 1])
                if (d > md) { md = d; idx = i }
            }
            if (idx >= 0 && md > eps) { keep[idx] = true; stack.addLast(a to idx); stack.addLast(idx to b) }
        }
        val out = FloatList(n)
        for (i in 0 until n) if (keep[i]) { out.add(xy[2 * i]); out.add(xy[2 * i + 1]) }
        return out.toArray()
    }

    /** Gleichmäßig verteilte Punkte entlang des geschlossenen Strichs (letzter ≠ erster). */
    private fun resampleClosed(xy: FloatArray, count: Int): FloatArray {
        val pts = xy + floatArrayOf(xy[0], xy[1])
        val n = pts.size / 2
        val total = pathLength(pts)
        if (total < 1e-3f) return xy
        val step = total / count
        val out = FloatArray(count * 2)
        var seg = 0; var segStart = 0f
        for (k in 0 until count) {
            val target = k * step
            while (seg < n - 2) {
                val l = hypot(pts[2 * seg + 2] - pts[2 * seg], pts[2 * seg + 3] - pts[2 * seg + 1])
                if (segStart + l >= target) break
                segStart += l; seg++
            }
            val l = max(1e-6f, hypot(pts[2 * seg + 2] - pts[2 * seg], pts[2 * seg + 3] - pts[2 * seg + 1]))
            val t = ((target - segStart) / l).coerceIn(0f, 1f)
            out[2 * k] = pts[2 * seg] + t * (pts[2 * seg + 2] - pts[2 * seg])
            out[2 * k + 1] = pts[2 * seg + 1] + t * (pts[2 * seg + 3] - pts[2 * seg + 1])
        }
        return out
    }

    /** Ecken eines geschlossenen Strichs: RDP vom weitesten Punktepaar aus, nahe Ecken zusammengefasst. */
    private fun polygonCorners(loop: FloatArray, eps: Float, mergeDist: Float): FloatArray {
        val m = loop.size / 2
        var far = 0; var fd = 0f
        for (i in 0 until m) {
            val d = hypot(loop[2 * i] - loop[0], loop[2 * i + 1] - loop[1])
            if (d > fd) { fd = d; far = i }
        }
        val first = rdp(loop.copyOfRange(0, (far + 1) * 2), eps)
        val second = rdp(loop.copyOfRange(far * 2, m * 2) + floatArrayOf(loop[0], loop[1]), eps)
        val all = first.copyOf(first.size - 2) + second.copyOf(second.size - 2)
        // nahe Punkte zusammenfassen
        val out = FloatList(all.size)
        for (i in 0 until all.size / 2) {
            val x = all[2 * i]; val y = all[2 * i + 1]
            if (out.size >= 2 && hypot(out[out.size - 2] - x, out[out.size - 1] - y) < mergeDist) continue
            out.add(x); out.add(y)
        }
        var res = out.toArray()
        if (res.size >= 6 && hypot(res[0] - res[res.size - 2], res[1] - res[res.size - 1]) < mergeDist) res = res.copyOf(res.size - 2)
        // fast gerade Ecken (> 160°) entfernen
        var changed = true
        while (changed && res.size / 2 > 3) {
            changed = false
            val k = res.size / 2
            for (i in 0 until k) {
                val p = (i + k - 1) % k; val q = (i + 1) % k
                val ax = res[2 * p] - res[2 * i]; val ay = res[2 * p + 1] - res[2 * i + 1]
                val bx = res[2 * q] - res[2 * i]; val by = res[2 * q + 1] - res[2 * i + 1]
                val cosA = (ax * bx + ay * by) / max(1e-3f, hypot(ax, ay) * hypot(bx, by))
                if (cosA < -0.94f) {
                    res = res.copyOfRange(0, 2 * i) + res.copyOfRange(2 * i + 2, res.size)
                    changed = true
                    break
                }
            }
        }
        return res
    }
}
