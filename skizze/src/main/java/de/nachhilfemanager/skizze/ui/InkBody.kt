package de.nachhilfemanager.skizze.ui

import android.graphics.Path
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Strich mit fließender Breite als **eine Fläche**: an jedem Punkt ein Kreis, zwischen zwei Punkten ein Trapez,
 * dessen Enden genau so breit sind wie die Kreise. Gefüllt (Nonzero) ergibt das einen glatten Strich ohne Stufen –
 * statt vieler kurzer Linienstücke mit je eigener Breite.
 */
object InkBody {

    /** Fügt den Strich [pts] (x, y …) mit Breite je Punkt [widths] zu [path] hinzu. */
    fun add(path: Path, pts: FloatArray, widths: FloatArray) {
        path.fillType = Path.FillType.WINDING
        val n = min(pts.size / 2, widths.size)
        if (n == 0) return
        for (i in 0 until n) {
            val x = pts[2 * i]; val y = pts[2 * i + 1]
            val r = max(0.05f, widths[i] / 2f)
            path.addCircle(x, y, r, Path.Direction.CW)
            if (i == 0) continue
            val x0 = pts[2 * i - 2]; val y0 = pts[2 * i - 1]
            val r0 = max(0.05f, widths[i - 1] / 2f)
            val len = hypot(x - x0, y - y0)
            if (len < 1e-4f) continue
            val nx = -(y - y0) / len; val ny = (x - x0) / len
            val ax = x0 + nx * r0; val ay = y0 + ny * r0
            val bx = x + nx * r; val by = y + ny * r
            val cx = x - nx * r; val cy = y - ny * r
            val dx = x0 - nx * r0; val dy = y0 - ny * r0
            // Gleiche Umlaufrichtung wie die Kreise (sonst heben sich Flächen beim Füllen auf)
            val area = (ax * by - bx * ay) + (bx * cy - cx * by) + (cx * dy - dx * cy) + (dx * ay - ax * dy)
            if (area >= 0f) {
                path.moveTo(ax, ay); path.lineTo(bx, by); path.lineTo(cx, cy); path.lineTo(dx, dy)
            } else {
                path.moveTo(dx, dy); path.lineTo(cx, cy); path.lineTo(bx, by); path.lineTo(ax, ay)
            }
            path.close()
        }
    }

    /** Breiten über die Nachbarn mitteln, damit der Strich nicht „zittert“. */
    fun smooth(w: FloatArray, radius: Int = 3): FloatArray {
        if (w.size < 3) return w
        val out = FloatArray(w.size)
        for (i in w.indices) {
            var sum = 0f; var c = 0
            for (k in max(0, i - radius)..min(w.size - 1, i + radius)) { sum += w[k]; c++ }
            out[i] = sum / c
        }
        return out
    }
}
