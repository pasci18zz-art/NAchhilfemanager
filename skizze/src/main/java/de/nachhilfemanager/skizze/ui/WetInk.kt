package de.nachhilfemanager.skizze.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.os.Build
import android.view.SurfaceView
import androidx.graphics.lowlatency.CanvasFrontBufferedRenderer

/** Ein neues Stück des gerade geschriebenen Strichs in Bildschirm-px; [widths] je Teilstrecke. */
class WetSegment(val pts: FloatArray, val widths: FloatArray, val color: Int)

/**
 * Schnelles Schreiben: Der gerade entstehende Strich wird direkt in den angezeigten Bildpuffer gezeichnet
 * (androidx.graphics, „Front Buffer“) statt erst im nächsten Bild der Zeichenfläche. Das spart ein bis zwei
 * Bilder Verzögerung, so wie es Zeichen-Apps mit S Pen machen. Die fertigen Striche zeichnet weiterhin die
 * Zeichenfläche; danach wird diese Ebene geleert.
 */
class WetInk(val surface: SurfaceView) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    /** Sichtbarer Bereich der Zeichenfläche (unter den Leisten wird nicht gezeichnet). */
    @Volatile var clipTop = 0f
    @Volatile var clipBottom = Float.MAX_VALUE

    private val renderer: CanvasFrontBufferedRenderer<WetSegment>? = runCatching {
        surface.setZOrderOnTop(true)
        surface.holder.setFormat(PixelFormat.TRANSLUCENT)
        CanvasFrontBufferedRenderer(surface, object : CanvasFrontBufferedRenderer.Callback<WetSegment> {
            override fun onDrawFrontBufferedLayer(canvas: Canvas, bufferWidth: Int, bufferHeight: Int, param: WetSegment) {
                canvas.save()
                canvas.clipRect(0f, clipTop, bufferWidth.toFloat(), clipBottom)
                draw(canvas, param)
                canvas.restore()
            }

            override fun onDrawMultiBufferedLayer(canvas: Canvas, bufferWidth: Int, bufferHeight: Int, params: Collection<WetSegment>) {
                canvas.drawColor(0, PorterDuff.Mode.CLEAR)
            }
        })
    }.getOrNull()

    val isValid: Boolean get() = renderer?.let { runCatching { it.isValid() }.getOrDefault(false) } ?: false

    fun render(segment: WetSegment) { renderer?.let { runCatching { it.renderFrontBufferedLayer(segment) } } }

    fun clear() { renderer?.let { runCatching { it.clear() } } }

    fun release() { renderer?.let { runCatching { it.release(true) } } }

    private fun draw(canvas: Canvas, s: WetSegment) {
        paint.color = s.color
        val n = s.pts.size / 2
        if (n == 1) {
            paint.strokeWidth = s.widths.firstOrNull() ?: 2f
            canvas.drawPoint(s.pts[0], s.pts[1], paint)
            return
        }
        for (i in 0 until n - 1) {
            paint.strokeWidth = s.widths[i]
            canvas.drawLine(s.pts[2 * i], s.pts[2 * i + 1], s.pts[2 * i + 2], s.pts[2 * i + 3], paint)
        }
    }

    companion object {
        /** In Robolectric-Tests gibt es keine echten Oberflächen. */
        val supported: Boolean get() = Build.FINGERPRINT != "robolectric"
    }
}
