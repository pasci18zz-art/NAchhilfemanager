package de.nachhilfemanager.app.ui.reader

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import de.nachhilfemanager.app.data.ink.InkStroke
import de.nachhilfemanager.app.data.ink.StrokeKind

/** Werkzeuge des Readers. */
enum class ReaderTool { HAND, PEN, HIGHLIGHTER, LINE, ERASER }

/**
 * Vorberechnete Pfade eines Strichs (in Seiten-Punkten). Stiftstriche werden in kurze Abschnitte
 * mit eigener Breite zerlegt – so entsteht ein druckempfindlicher Strich bei geringem Zeichenaufwand.
 */
class StrokeRender(val chunks: List<Pair<Path, Float>>)

object InkRenderer {

    /** Breite eines Stiftpunkts abhängig vom S-Pen-Druck. */
    fun pressureWidth(base: Float, pressure: Float): Float = base * (0.42f + 0.78f * pressure.coerceIn(0f, 1f))

    fun build(stroke: InkStroke): StrokeRender {
        val n = stroke.pointCount
        if (n == 0) return StrokeRender(emptyList())
        if (stroke.kind == StrokeKind.HIGHLIGHTER || n <= 2) {
            val p = smoothPath(stroke.points, 0, n - 1)
            val w = if (stroke.kind == StrokeKind.PEN) pressureWidth(stroke.width, avgPressure(stroke.points, 0, n - 1)) else stroke.width
            return StrokeRender(listOf(p to w))
        }
        val chunks = ArrayList<Pair<Path, Float>>()
        val size = 5
        var start = 0
        while (start < n - 1) {
            val end = minOf(start + size, n - 1)
            chunks.add(smoothPath(stroke.points, start, end) to pressureWidth(stroke.width, avgPressure(stroke.points, start, end)))
            start = end
        }
        return StrokeRender(chunks)
    }

    private fun avgPressure(p: FloatArray, from: Int, to: Int): Float {
        var s = 0f
        for (i in from..to) s += p[i * 3 + 2]
        return s / (to - from + 1)
    }

    /** Glatter Pfad durch die Punkte (quadratische Bézierkurven über Mittelpunkte). */
    fun smoothPath(p: FloatArray, from: Int, to: Int): Path {
        val path = Path()
        val x0 = p[from * 3]; val y0 = p[from * 3 + 1]
        path.moveTo(x0, y0)
        if (to == from) {
            path.lineTo(x0 + 0.01f, y0 + 0.01f)
            return path
        }
        if (to - from == 1) {
            path.lineTo(p[to * 3], p[to * 3 + 1])
            return path
        }
        for (i in from + 1 until to) {
            val cx = p[i * 3]; val cy = p[i * 3 + 1]
            val nx = p[(i + 1) * 3]; val ny = p[(i + 1) * 3 + 1]
            path.quadTo(cx, cy, (cx + nx) / 2f, (cy + ny) / 2f)
        }
        path.lineTo(p[to * 3], p[to * 3 + 1])
        return path
    }

    fun penPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
    }

    fun highlighterPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
        blendMode = BlendMode.MULTIPLY
    }

    fun draw(canvas: Canvas, stroke: InkStroke, render: StrokeRender, pen: Paint, hl: Paint) {
        val paint = if (stroke.kind == StrokeKind.HIGHLIGHTER) hl else pen
        paint.color = stroke.color
        for ((path, w) in render.chunks) {
            paint.strokeWidth = w
            canvas.drawPath(path, paint)
        }
    }
}
