package de.nachhilfemanager.skizze.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.os.Build
import android.view.SurfaceHolder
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
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = android.graphics.Path()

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

    init {
        // Beim Start (und nach dem Zurückkehren in die App) ist der Puffer der Oberfläche nicht unbedingt leer –
        // er lag dann deckend über der Skizze, bis der erste Strich ihn geleert hat. Darum sofort leeren.
        runCatching {
            surface.holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) = clearSoon()
                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = clearSoon()
                override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
            })
        }
    }

    private fun clearSoon() {
        clear()
        // Der Renderer richtet sich selbst im selben Rückruf ein – ein Bild später noch einmal sicher leeren
        surface.postOnAnimation { clear() }
        surface.postDelayed({ clear() }, 120)
    }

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
        // Eine Fläche mit fließender Breite (keine Stufen zwischen den Teilstrecken)
        val widths = FloatArray(n) { i -> s.widths[(i - 1).coerceIn(0, s.widths.size - 1)] }
        path.rewind()
        InkBody.add(path, s.pts, widths)
        fill.color = s.color
        canvas.drawPath(path, fill)
    }

    companion object {
        /** In Robolectric-Tests gibt es keine echten Oberflächen. */
        val supported: Boolean get() = Build.FINGERPRINT != "robolectric"
    }
}
