package de.nachhilfemanager.app.ui.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.graphics.blend.BlendMode
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.data.ink.DocumentInk
import de.nachhilfemanager.app.data.ink.InkStroke
import de.nachhilfemanager.app.data.ink.StrokeKind
import de.nachhilfemanager.app.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

/**
 * Exportiert eine PDF inklusive handschriftlicher Notizen und Markierungen.
 * Die Originaldatei bleibt unverändert; Notizen werden als Vektorpfade auf die Seiten gelegt.
 */
object PdfExporter {

    suspend fun export(container: AppContainer, doc: DocumentEntity, out: OutputStream) = withContext(Dispatchers.IO) {
        val src = container.documents.fileOf(doc)
        val ink = container.annotations.load(doc.id)
        exportFile(src, ink, out, container.context.cacheDir)
    }

    fun exportFile(src: File, ink: DocumentInk, out: OutputStream, tmpDir: File) {
        if (ink.isEmpty) {
            src.inputStream().use { it.copyTo(out) }
            return
        }
        val tmp = File(tmpDir, "export_${System.nanoTime()}.pdf")
        try {
            val ok = runCatching { writeVector(src, ink, tmp) }.isSuccess
            if (!ok) writeRasterized(src, ink, tmp)
            tmp.inputStream().use { it.copyTo(out) }
            out.flush()
        } finally {
            tmp.delete()
        }
    }

    // -----------------------------------------------------------------------------------------
    // Vektor-Export mit PdfBox
    // -----------------------------------------------------------------------------------------

    private fun writeVector(src: File, ink: DocumentInk, target: File) {
        PDDocument.load(src).use { pdf ->
            if (pdf.isEncrypted) pdf.isAllSecurityToBeRemoved = true
            for ((pageIndex, strokes) in ink.pages) {
                if (pageIndex !in 0 until pdf.numberOfPages || strokes.isEmpty()) continue
                val page = pdf.getPage(pageIndex)
                val mapper = PageMapper(page)
                PDPageContentStream(pdf, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setLineCapStyle(1)
                    cs.setLineJoinStyle(1)
                    // Marker zuerst (unter der Schrift-Optik), dann Stift
                    strokes.filter { it.kind == StrokeKind.HIGHLIGHTER }.forEach { drawStroke(cs, it, mapper) }
                    strokes.filter { it.kind == StrokeKind.PEN }.forEach { drawStroke(cs, it, mapper) }
                }
            }
            pdf.save(target)
        }
    }

    private class PageMapper(page: PDPage) {
        private val box = page.cropBox
        private val rot = ((page.rotation % 360) + 360) % 360
        private val llx = box.lowerLeftX
        private val lly = box.lowerLeftY
        private val urx = box.upperRightX
        private val ury = box.upperRightY
        private val w = box.width
        private val h = box.height

        /** Angezeigte Seitenkoordinaten (oben links, y nach unten) -> PDF-Benutzerkoordinaten. */
        fun map(dx: Float, dy: Float): Pair<Float, Float> = when (rot) {
            90 -> (llx + dy) to (lly + dx)
            180 -> (urx - dx) to (lly + dy)
            270 -> (urx - dy) to (ury - dx)
            else -> (llx + dx) to (ury - dy)
        }

        @Suppress("unused")
        val size get() = w to h
    }

    private fun drawStroke(cs: PDPageContentStream, s: InkStroke, m: PageMapper) {
        val a = Color.alpha(s.color) / 255f
        cs.saveGraphicsState()
        if (s.kind == StrokeKind.HIGHLIGHTER || a < 0.99f) {
            val gs = PDExtendedGraphicsState()
            gs.strokingAlphaConstant = a
            if (s.kind == StrokeKind.HIGHLIGHTER) gs.blendMode = BlendMode.MULTIPLY
            cs.setGraphicsStateParameters(gs)
        }
        cs.setStrokingColor(Color.red(s.color) / 255f, Color.green(s.color) / 255f, Color.blue(s.color) / 255f)
        for ((from, to, width) in chunks(s)) {
            cs.setLineWidth(width)
            pathTo(cs, s.points, from, to, m)
            cs.stroke()
        }
        cs.restoreGraphicsState()
    }

    /** Gleiche Abschnittsbildung wie bei der Bildschirmdarstellung. */
    private fun chunks(s: InkStroke): List<Triple<Int, Int, Float>> {
        val n = s.pointCount
        if (n == 0) return emptyList()
        if (s.kind == StrokeKind.HIGHLIGHTER || n <= 2) {
            val w = if (s.kind == StrokeKind.PEN) InkRenderer.pressureWidth(s.width, avg(s.points, 0, n - 1)) else s.width
            return listOf(Triple(0, n - 1, w))
        }
        val out = ArrayList<Triple<Int, Int, Float>>()
        var start = 0
        while (start < n - 1) {
            val end = minOf(start + 5, n - 1)
            out.add(Triple(start, end, InkRenderer.pressureWidth(s.width, avg(s.points, start, end))))
            start = end
        }
        return out
    }

    private fun avg(p: FloatArray, from: Int, to: Int): Float {
        var sum = 0f
        for (i in from..to) sum += p[i * 3 + 2]
        return sum / (to - from + 1)
    }

    /** Quadratische Glättung (wie am Bildschirm) als kubische Bézierkurven. */
    private fun pathTo(cs: PDPageContentStream, p: FloatArray, from: Int, to: Int, m: PageMapper) {
        fun pt(i: Int) = p[i * 3] to p[i * 3 + 1]
        var (cx, cy) = pt(from)
        val start = m.map(cx, cy)
        cs.moveTo(start.first, start.second)
        if (to - from <= 1) {
            val (ex, ey) = pt(to)
            val e = m.map(if (to == from) ex + 0.01f else ex, ey)
            cs.lineTo(e.first, e.second)
            return
        }
        for (i in from + 1 until to) {
            val (qx, qy) = pt(i)
            val (nx, ny) = pt(i + 1)
            val ex = (qx + nx) / 2f; val ey = (qy + ny) / 2f
            val c1x = cx + 2f / 3f * (qx - cx); val c1y = cy + 2f / 3f * (qy - cy)
            val c2x = ex + 2f / 3f * (qx - ex); val c2y = ey + 2f / 3f * (qy - ey)
            val c1 = m.map(c1x, c1y); val c2 = m.map(c2x, c2y); val e = m.map(ex, ey)
            cs.curveTo(c1.first, c1.second, c2.first, c2.second, e.first, e.second)
            cx = ex; cy = ey
        }
        val (lx, ly) = pt(to)
        val l = m.map(lx, ly)
        cs.lineTo(l.first, l.second)
    }

    // -----------------------------------------------------------------------------------------
    // Rückfallebene: Seiten als Bild + Notizen als Vektoren (z. B. bei beschädigten PDFs)
    // -----------------------------------------------------------------------------------------

    private fun writeRasterized(src: File, ink: DocumentInk, target: File) {
        ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val out = PdfDocument()
                try {
                    val pen = InkRenderer.penPaint(Color.BLACK)
                    val hl = InkRenderer.highlighterPaint(Color.YELLOW)
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val w = page.width; val h = page.height
                            val scale = 2f
                            val bmp = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val p = out.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                            val c: Canvas = p.canvas
                            c.drawBitmap(bmp, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), null)
                            for (s in ink.strokes(i)) InkRenderer.draw(c, s, InkRenderer.build(s), pen, hl)
                            out.finishPage(p)
                            bmp.recycle()
                        }
                    }
                    target.outputStream().use { out.writeTo(it) }
                } finally {
                    out.close()
                }
            }
        }
    }
}
