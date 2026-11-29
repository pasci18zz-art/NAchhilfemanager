package de.nachhilfemanager.app.ui.reader

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.SizeF
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Seitenquelle für den Reader (Produktiv: PdfRenderer; in Tests austauschbar). */
interface PdfPages : Closeable {
    /** Seitengrößen in PDF-Punkten (wie angezeigt, inkl. Rotation). */
    val pageSizes: List<SizeF>
    val pageCount: Int get() = pageSizes.size
    fun renderPage(index: Int, widthPx: Int, isCurrent: () -> Boolean, onDone: (Bitmap) -> Unit)
    fun renderRegion(index: Int, regionPt: RectF, scale: Float, isCurrent: () -> Boolean, onDone: (Bitmap) -> Unit)
    suspend fun thumbnail(index: Int, widthPx: Int): Bitmap?
}

/**
 * Kapselt einen PdfRenderer. Alle Render-Aufrufe laufen auf einem eigenen Thread,
 * da PdfRenderer nicht threadsicher ist. Ergebnisse werden auf dem Main-Thread geliefert.
 */
class PdfSession private constructor(
    val file: File,
    private val executor: ExecutorService,
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    override val pageSizes: List<SizeF>,
) : PdfPages {

    private val main = Handler(Looper.getMainLooper())
    private val closed = AtomicBoolean(false)
    private val dispatcher = executor.asCoroutineDispatcher()

    /** Rendert eine ganze Seite in der angegebenen Breite (Pixel). */
    override fun renderPage(index: Int, widthPx: Int, isCurrent: () -> Boolean, onDone: (Bitmap) -> Unit) {
        executor.execute {
            if (closed.get() || !isCurrent()) return@execute
            val bmp = runCatching { renderPageBlocking(index, widthPx) }.getOrNull() ?: return@execute
            main.post { if (!closed.get() && isCurrent()) onDone(bmp) else bmp.recycle() }
        }
    }

    /**
     * Rendert einen Ausschnitt [regionPt] (in Seiten-Punkten) einer Seite mit [scale] Pixel pro Punkt –
     * für gestochen scharfe Darstellung bei starkem Zoom.
     */
    override fun renderRegion(index: Int, regionPt: RectF, scale: Float, isCurrent: () -> Boolean, onDone: (Bitmap) -> Unit) {
        executor.execute {
            if (closed.get() || !isCurrent()) return@execute
            val w = (regionPt.width() * scale).toInt().coerceIn(1, 4096)
            val h = (regionPt.height() * scale).toInt().coerceIn(1, 4096)
            val bmp = runCatching {
                renderer.openPage(index).use { page ->
                    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    b.eraseColor(Color.WHITE)
                    val m = Matrix()
                    // Seitenpunkte -> Bitmap-Pixel. PdfRenderer erwartet die Abbildung von Seitenkoordinaten.
                    val sx = page.width.toFloat() / pageSizes[index].width
                    val sy = page.height.toFloat() / pageSizes[index].height
                    m.postScale(sx, sy)
                    m.postTranslate(-regionPt.left, -regionPt.top)
                    m.postScale(scale, scale)
                    page.render(b, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    b
                }
            }.getOrNull() ?: return@execute
            main.post { if (!closed.get() && isCurrent()) onDone(bmp) else bmp.recycle() }
        }
    }

    override suspend fun thumbnail(index: Int, widthPx: Int): Bitmap? = withContext(dispatcher) {
        if (closed.get()) null else runCatching { renderPageBlocking(index, widthPx) }.getOrNull()
    }

    private fun renderPageBlocking(index: Int, widthPx: Int): Bitmap {
        renderer.openPage(index).use { page ->
            val h = (widthPx * page.height.toFloat() / page.width).toInt().coerceAtLeast(1)
            val b = Bitmap.createBitmap(widthPx.coerceAtLeast(1), h, Bitmap.Config.ARGB_8888)
            b.eraseColor(Color.WHITE)
            page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return b
        }
    }

    override fun close() {
        if (closed.getAndSet(true)) return
        executor.execute {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
        executor.shutdown()
    }

    companion object {
        /** Öffnet die Datei auf dem Render-Thread und ermittelt alle Seitengrößen. */
        suspend fun open(file: File): PdfSession {
            val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "pdf-render").apply { priority = Thread.NORM_PRIORITY + 1 } }
            return try {
                withContext(executor.asCoroutineDispatcher()) {
                    val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    val renderer = try {
                        PdfRenderer(pfd)
                    } catch (t: Throwable) {
                        pfd.close(); throw t
                    }
                    val sizes = (0 until renderer.pageCount).map { i ->
                        renderer.openPage(i).use { SizeF(it.width.toFloat(), it.height.toFloat()) }
                    }
                    PdfSession(file, executor, pfd, renderer, sizes)
                }
            } catch (t: Throwable) {
                executor.shutdown()
                throw t
            }
        }
    }
}
