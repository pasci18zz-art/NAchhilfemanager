package de.nachhilfemanager.skizze.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import de.nachhilfemanager.skizze.model.PageFormat
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Eigene Seitenvorlagen: ein Bild oder die erste Seite einer PDF wird auf Seitengröße gebracht und als PNG
 * gespeichert. So lassen sich auch Vorlagen aus Samsung Notes übernehmen (leere Seite als PDF teilen).
 */
object TemplateImport {

    /** Breite der gespeicherten Vorlage in px (2 px je Seiteneinheit – scharf auch beim Zoomen). */
    private const val WIDTH_PX = 1440

    fun import(context: Context, uri: Uri, target: File, format: PageFormat): Boolean {
        val type = context.contentResolver.getType(uri).orEmpty()
        val source = if (type == "application/pdf" || uri.toString().endsWith(".pdf", ignoreCase = true)) renderPdf(context, uri)
        else decodeImage(context, uri)
        source ?: return false
        // Auf das Seitenformat bringen: Bild füllt die Seite (Vorlagen sind fast immer A4 wie die Seite)
        val w = WIDTH_PX
        val h = (WIDTH_PX.toFloat() * format.height / format.width).roundToInt()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        source.recycle()
        target.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        out.recycle()
        return true
    }

    /** Papier aus einer Samsung-Notes-Datei (PDF oder Bild als Bytes) als Vorlage speichern. */
    fun importBytes(context: Context, name: String, bytes: ByteArray, target: File, format: PageFormat): Boolean {
        val source = if (name.endsWith(".pdf", ignoreCase = true)) {
            val tmp = File(context.cacheDir, "papier_${System.nanoTime()}.pdf")
            try {
                tmp.writeBytes(bytes)
                runCatching {
                    android.os.ParcelFileDescriptor.open(tmp, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd -> renderFirstPage(pfd) }
                }.getOrNull()
            } finally { tmp.delete() }
        } else runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        source ?: return false
        val w = WIDTH_PX
        val h = (WIDTH_PX.toFloat() * format.height / format.width).roundToInt()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        source.recycle()
        target.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        out.recycle()
        return true
    }

    private fun renderFirstPage(pfd: android.os.ParcelFileDescriptor): Bitmap =
        PdfRenderer(pfd).use { renderer ->
            renderer.openPage(0).use { page ->
                val h = (WIDTH_PX.toFloat() * page.height / page.width).roundToInt()
                val bmp = Bitmap.createBitmap(WIDTH_PX, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp
            }
        }

    private fun decodeImage(context: Context, uri: Uri): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val s = info.size
            val scale = WIDTH_PX.toFloat() / max(1, s.width)
            if (scale < 1f) decoder.setTargetSize(WIDTH_PX, max(1, (s.height * scale).roundToInt()))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    private fun renderPdf(context: Context, uri: Uri): Bitmap? = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")!!.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                renderer.openPage(0).use { page ->
                    val h = (WIDTH_PX.toFloat() * page.height / page.width).roundToInt()
                    val bmp = Bitmap.createBitmap(WIDTH_PX, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }.getOrNull()

    fun load(file: File): Bitmap? = runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull()

    fun thumbnail(file: File): Bitmap? = runCatching {
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 8 })
    }.getOrNull()
}
