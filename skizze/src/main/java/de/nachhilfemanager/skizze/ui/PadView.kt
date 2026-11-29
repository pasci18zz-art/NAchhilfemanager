package de.nachhilfemanager.skizze.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import de.nachhilfemanager.skizze.model.FloatList

/**
 * Einfaches Schreibfeld: vergrößerte Fläche zum bequemen Schreiben mit dem S Pen. Nach einer kurzen Pause wird das
 * Geschriebene verkleinert an die Schreibposition der Seite übertragen (über [onCommit]).
 */
class PadView(context: Context) : View(context) {

    /** Striche in px, Druck je Punkt, Höhe Ober- bis Grundlinie, y der Grundlinie. */
    var onCommit: ((List<FloatArray>, List<FloatArray>, Float, Float) -> Unit)? = null

    var penColor = 0xFF000000.toInt()
    /** Strichbreite in Seiteneinheiten; wird auf das Schreibfeld hochgerechnet. */
    var penSizeUnits = 2f
    var pageLineHeight = 26f
    var stylusOnly = true

    private val density = resources.displayMetrics.density
    private val strokes = ArrayList<FloatArray>()
    private val pressures = ArrayList<FloatArray>()
    private val current = FloatList()
    private val currentP = FloatList()
    private var drawing = false
    private val commitRunnable = Runnable { commitNow() }

    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB9C3D3.toInt() }
    private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD5DBE6.toInt(); pathEffect = DashPathEffect(floatArrayOf(8f * density, 6f * density), 0f)
    }

    private val topLine get() = height * 0.2f
    private val baseline get() = height * 0.72f
    private val lineHeight get() = baseline - topLine

    val hasInk: Boolean get() = strokes.isNotEmpty()

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xFFFFFFFF.toInt())
        linePaint.strokeWidth = 1.5f * density
        canvas.drawLine(0f, baseline, width.toFloat(), baseline, linePaint)
        dashPaint.strokeWidth = 1f * density
        canvas.drawLine(0f, topLine, width.toFloat(), topLine, dashPaint)
        canvas.drawLine(0f, topLine + lineHeight * 0.45f, width.toFloat(), topLine + lineHeight * 0.45f, dashPaint)
        inkPaint.color = penColor
        inkPaint.strokeWidth = penSizeUnits * lineHeight / pageLineHeight
        for (s in strokes) canvas.drawPath(pathOf(s), inkPaint)
        if (current.size >= 2) canvas.drawPath(pathOf(current.toArray()), inkPaint)
    }

    private fun pathOf(p: FloatArray) = Path().apply {
        moveTo(p[0], p[1])
        if (p.size == 2) lineTo(p[0] + 0.5f, p[1])
        for (i in 1 until p.size / 2) lineTo(p[2 * i], p[2 * i + 1])
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val stylus = e.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!stylus && stylusOnly) return false
                removeCallbacks(commitRunnable)
                requestUnbufferedDispatch(e)
                parent?.requestDisallowInterceptTouchEvent(true)
                drawing = true
                current.clear(); currentP.clear()
                add(e.x, e.y, e.pressure)
            }
            MotionEvent.ACTION_MOVE -> if (drawing) {
                for (h in 0 until e.historySize) add(e.getHistoricalX(h), e.getHistoricalY(h), e.getHistoricalPressure(h))
                add(e.x, e.y, e.pressure)
            }
            MotionEvent.ACTION_UP -> if (drawing) {
                add(e.x, e.y, e.pressure)
                strokes += current.toArray(); pressures += currentP.toArray()
                current.clear(); currentP.clear()
                drawing = false
                postDelayed(commitRunnable, PAUSE_MS)
            }
            MotionEvent.ACTION_CANCEL -> { drawing = false; current.clear(); currentP.clear() }
        }
        invalidate()
        return true
    }

    private fun add(x: Float, y: Float, p: Float) {
        val n = current.size / 2
        if (n > 0 && kotlin.math.abs(current[2 * n - 2] - x) < 0.8f && kotlin.math.abs(current[2 * n - 1] - y) < 0.8f) return
        current.add(x); current.add(y); currentP.add(p.coerceIn(0.05f, 1f))
    }

    /** Überträgt das Geschriebene sofort. */
    fun commitNow() {
        removeCallbacks(commitRunnable)
        if (strokes.isEmpty()) return
        onCommit?.invoke(strokes.toList(), pressures.toList(), lineHeight, baseline)
        strokes.clear(); pressures.clear()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(commitRunnable)
    }

    companion object {
        /** Pause, nach der das Geschriebene übertragen wird. */
        const val PAUSE_MS = 900L
    }
}
