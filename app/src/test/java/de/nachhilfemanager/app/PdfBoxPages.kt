package de.nachhilfemanager.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.SizeF
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer
import de.nachhilfemanager.app.ui.reader.PdfPages
import java.io.File

/** Test-Seitenquelle: rendert mit PdfBox statt PDFium (in Robolectric nicht verfügbar). */
class PdfBoxPages(file: File) : PdfPages {
    private val doc = PDDocument.load(file)
    private val renderer = PDFRenderer(doc)
    private val main = Handler(Looper.getMainLooper())
    override val pageSizes: List<SizeF> = (0 until doc.numberOfPages).map {
        val box = doc.getPage(it).cropBox
        SizeF(box.width, box.height)
    }

    private fun render(index: Int, widthPx: Int): Bitmap {
        val scale = widthPx / pageSizes[index].width
        return runCatching { renderer.renderImage(index, scale) }.getOrElse {
            Bitmap.createBitmap(widthPx, (pageSizes[index].height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        }
    }

    override fun renderPage(index: Int, widthPx: Int, isCurrent: () -> Boolean, onDone: (Bitmap) -> Unit) {
        val b = render(index, widthPx)
        main.post { onDone(b) }
    }

    override fun renderRegion(index: Int, regionPt: RectF, scale: Float, isCurrent: () -> Boolean, onDone: (Bitmap) -> Unit) {
        val full = render(index, (pageSizes[index].width * scale).toInt().coerceIn(1, 3000))
        val s = full.width / pageSizes[index].width
        val out = Bitmap.createBitmap((regionPt.width() * s).toInt().coerceAtLeast(1), (regionPt.height() * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(full, -regionPt.left * s, -regionPt.top * s, null)
        main.post { onDone(out) }
    }

    override suspend fun thumbnail(index: Int, widthPx: Int): Bitmap? = render(index, widthPx)

    override fun close() = doc.close()
}
