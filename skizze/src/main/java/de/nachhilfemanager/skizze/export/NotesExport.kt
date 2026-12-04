package de.nachhilfemanager.skizze.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import de.nachhilfemanager.skizze.model.ItemRender
import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.RKind
import de.nachhilfemanager.skizze.model.RStroke
import de.nachhilfemanager.skizze.model.SketchDocument
import de.nachhilfemanager.skizze.sdocx.SdocxPen
import de.nachhilfemanager.skizze.sdocx.SdocxStroke
import de.nachhilfemanager.skizze.sdocx.SdocxWriter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Übergabe der Skizze an Samsung Notes und andere Apps. */
object NotesExport {

    const val NOTES_PACKAGE = "com.samsung.android.app.notes"
    const val DOWNLOAD_FOLDER = "Skizzenblock"
    private const val SDOCX_MIME_FALLBACK = "application/octet-stream"

    class Exported(val name: String, val title: String, val file: File, val uri: Uri, val downloadsUri: Uri?)

    fun title(now: Date = Date()): String =
        "Skizze " + SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.GERMANY).format(now)

    private fun fileStem(now: Date): String =
        "Skizze_" + SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.GERMANY).format(now)

    /** Alle Striche der Skizze in Zeichenreihenfolge (Füllung vor Umriss) – so, wie sie in der App liegen. */
    fun renderStrokes(doc: SketchDocument): List<RStroke> = doc.items.flatMap { ItemRender.strokes(it) }

    /** Wandelt die Skizze in Samsung-Notes-Striche um (Punktabstand ≤ 2 Einheiten, lange Striche geteilt). */
    fun toSdocxStrokes(doc: SketchDocument): List<SdocxStroke> = convert(renderStrokes(doc), 0f)

    /**
     * Striche je Seite: Jedes Element gehört zu der Seite, auf der seine Mitte liegt, und wird relativ zu
     * deren Oberkante übertragen. Leere Seiten am Ende fallen weg.
     */
    fun toSdocxPages(doc: SketchDocument, withTemplates: Boolean = false): List<List<SdocxStroke>> {
        val perPage = List(doc.pageCount) { ArrayList<RStroke>() }
        for (item in doc.items) perPage[doc.pageOf(item)] += ItemRender.strokes(item)
        val last = perPage.indexOfLast { it.isNotEmpty() }
        // Vorlage je Seite als Hilfslinien (eigene Bild-Vorlagen lassen sich so nicht übertragen)
        fun templateLines(k: Int): List<SdocxStroke> {
            if (!withTemplates) return emptyList()
            val t = doc.templateOf(k)
            if (t.custom != null || !TemplateStrokes.supported(t.background)) return emptyList()
            return convert(TemplateStrokes.strokes(t.background, doc.format.width.toFloat(), doc.format.height.toFloat()), 0f)
        }
        return (0..max(0, last)).map { k -> templateLines(k) + convert(perPage[k], doc.pageTop(k)) }
    }

    private fun convert(strokes: List<RStroke>, top: Float): List<SdocxStroke> {
        val out = ArrayList<SdocxStroke>()
        for (s in strokes) {
            val xy = DoubleArray(s.pts.size) { (if (it % 2 == 1) s.pts[it] - top else s.pts[it]).toDouble() }
            val dense = SdocxWriter.densify(if (xy.size == 2) xy + doubleArrayOf(xy[0] + 0.0625, xy[1]) else xy)
            val n = dense.size / 2
            val pen = when (s.kind) {
                RKind.PENCIL -> SdocxPen.PENCIL
                RKind.MARKER -> SdocxPen.MARKER
                RKind.PEN -> SdocxPen.PEN
            }
            var start = 0
            while (start < n - 1) {
                val end = min(n - 1, start + SdocxWriter.MAX_STROKE_POINTS - 1)
                out += SdocxStroke(dense.copyOfRange(start * 2, (end + 1) * 2), s.width.toDouble(), s.color, pen, s.shape)
                start = end // Teilstücke teilen sich den Verbindungspunkt
            }
        }
        return out
    }

    fun buildSdocx(
        doc: SketchDocument, title: String, markShapes: Boolean = false, pageColor: Int = WHITE, templates: Boolean = false,
    ): ByteArray =
        SdocxWriter.buildPages(
            title = title,
            pageWidth = doc.format.width,
            pageHeight = doc.format.height,
            background = pageColor,
            pages = toSdocxPages(doc, templates),
            markShapes = markShapes,
        ).deflatedBytes()

    const val WHITE = 0xFFFFFFFF.toInt()

    /**
     * Schreibt die Notiz in den App-Cache (für Samsung Notes/Teilen) und zusätzlich nach
     * „Download/Skizzenblock“, damit sie auch über „Eigene Dateien“ geöffnet werden kann.
     */
    fun export(
        context: Context, doc: SketchDocument, markShapes: Boolean = false, pageColor: Int = WHITE, templates: Boolean = false,
        noteTitle: String? = null,
    ): Exported {
        val now = Date()
        val title = noteTitle?.takeIf { it.isNotBlank() } ?: title(now)
        val name = fileStem(now) + ".sdocx"
        val bytes = buildSdocx(doc, title, markShapes, pageColor, templates)
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        dir.listFiles()?.forEach { if (it.name.endsWith(".sdocx")) it.delete() }
        val file = File(dir, name)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val downloads = runCatching { saveToDownloads(context, name, bytes) }.getOrNull()
        return Exported(name, title, file, uri, downloads)
    }

    /**
     * Seiten als PNG-Bilder in „Bilder/Skizzenblock“ speichern (Galerie): Papierfarbe, eigene Vorlage (falls vorhanden)
     * und alle Elemente der Seite, 2 px je Seiteneinheit. Liefert die Anzahl gespeicherter Bilder.
     */
    fun savePagesAsImages(
        context: Context, doc: SketchDocument, pages: List<Int>, title: String, pageColor: Int,
        templateBitmaps: Map<String, Bitmap> = emptyMap(),
    ): Int {
        val stem = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "Skizze" }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.GERMANY).format(Date())
        var saved = 0
        for (k in pages.distinct().sorted()) {
            if (k !in 0 until doc.pageCount) continue
            val bmp = renderPage(doc, k, pageColor, templateBitmaps)
            val name = if (pages.size == 1) "${stem}_S${k + 1}_$stamp.png" else "${stem}_$stamp" + "_S${k + 1}.png"
            val ok = runCatching { saveImage(context, name, bmp) }.isSuccess
            bmp.recycle()
            if (ok) saved++
        }
        return saved
    }

    /** Eine Seite wie in der App: Papier, eigene Vorlage, Elemente (2 px je Einheit). */
    fun renderPage(doc: SketchDocument, k: Int, pageColor: Int, templateBitmaps: Map<String, Bitmap> = emptyMap(), pxPerUnit: Float = 2f): Bitmap {
        val w = doc.format.width.toFloat(); val h = doc.format.height.toFloat()
        val bmp = Bitmap.createBitmap((w * pxPerUnit).toInt(), (h * pxPerUnit).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(pageColor or 0xFF000000.toInt())
        doc.templateOf(k).custom?.let { templateBitmaps[it] }?.let { t ->
            c.drawBitmap(t, null, android.graphics.Rect(0, 0, bmp.width, bmp.height), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        c.scale(pxPerUnit, pxPerUnit)
        c.translate(0f, -doc.pageTop(k))
        c.clipRect(0f, doc.pageTop(k), w, doc.pageTop(k) + h)
        drawItems(c, doc.itemsOnPage(k))
        return bmp
    }

    private fun saveImage(context: Context, name: String, bmp: Bitmap) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + DOWNLOAD_FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Kein Speicherort")
        try {
            resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("Kein Ausgabestrom")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    }

    private fun saveToDownloads(context: Context, name: String, bytes: ByteArray): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, sdocxMime())
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + DOWNLOAD_FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Kein Ausgabestrom")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return uri
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    }

    private fun sdocxMime(): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension("sdocx") ?: SDOCX_MIME_FALLBACK

    fun isSamsungNotesInstalled(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(NOTES_PACKAGE, 0) }.isSuccess

    /**
     * Öffnet die Datei direkt in Samsung Notes. Der genaue MIME-Typ, auf den Samsung Notes reagiert, ist nicht
     * dokumentiert – deshalb werden die üblichen Kandidaten der Reihe nach geprüft.
     * @return true, wenn Samsung Notes gestartet wurde.
     */
    fun openInSamsungNotes(context: Context, exported: Exported): Boolean {
        val pm = context.packageManager
        val candidates = listOf(
            MimeTypeMap.getSingleton().getMimeTypeFromExtension("sdocx"),
            "application/sdocx",
            "application/vnd.samsung.android.sdocx",
            "application/x-sdocx",
            SDOCX_MIME_FALLBACK,
            "application/zip",
        ).filterNotNull().distinct()
        for (type in candidates) {
            val intent = viewIntent(exported.uri, type).setPackage(NOTES_PACKAGE)
            if (pm.queryIntentActivities(intent, 0).isNotEmpty()) {
                if (runCatching { context.startActivity(intent) }.isSuccess) return true
            }
        }
        return false
    }

    private fun viewIntent(uri: Uri, type: String) = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, type)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        .apply { clipData = ClipData.newRawUri("", uri) }

    /** Systemdialog „Teilen“/„Öffnen mit“ für die .sdocx-Datei. */
    fun share(context: Context, exported: Exported) {
        val send = Intent(Intent.ACTION_SEND)
            .setType(SDOCX_MIME_FALLBACK)
            .putExtra(Intent.EXTRA_STREAM, exported.uri)
            .putExtra(Intent.EXTRA_TITLE, exported.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri(exported.name, exported.uri) }
        context.startActivity(Intent.createChooser(send, "Samsung-Notes-Datei teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // -----------------------------------------------------------------------------------------
    // Als Bild in die Zwischenablage
    // -----------------------------------------------------------------------------------------

    /**
     * Rendert die Striche als PNG mit transparentem Hintergrund, auf den Inhalt zugeschnitten.
     * [pxPerUnit] 3 ≈ doppelte Bildschirmauflösung von Samsung Notes auf dem Tab S10+.
     */
    fun renderImage(doc: SketchDocument, pxPerUnit: Float = 3f, maxSide: Int = 4096): Bitmap? {
        if (doc.isEmpty) return null
        val bb = ItemRender.bounds(renderStrokes(doc))
        val pad = 6f
        val l = floor(bb[0] - pad); val t = floor(bb[1] - pad); val r = ceil(bb[2] + pad); val b = ceil(bb[3] + pad)
        val scale = min(pxPerUnit, maxSide / max(r - l, b - t))
        val w = max(1, ceil((r - l) * scale).toInt())
        val h = max(1, ceil((b - t) * scale).toInt())
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        c.translate(-l, -t)
        drawItems(c, doc.items)
        return bmp
    }

    /**
     * Vorschaubild einzelner Elemente (z. B. für „Begradigen“ und „In Text“). [area] = Seitenrechteck
     * [l, t, r, b]; ohne Angabe die Grenzen der Elemente. Weißer Hintergrund.
     */
    fun renderItems(
        items: List<de.nachhilfemanager.skizze.model.Item>, area: FloatArray? = null, maxSide: Int = 1400, transparent: Boolean = false,
    ): Bitmap? {
        if (items.isEmpty()) return null
        val bb = area ?: ItemRender.bounds(items.flatMap { ItemRender.strokes(it) })
        val pad = if (area != null) 0f else 8f
        val l = bb[0] - pad; val t = bb[1] - pad; val r = bb[2] + pad; val b = bb[3] + pad
        val scale = min(3f, maxSide / max(r - l, b - t))
        val bmp = Bitmap.createBitmap(max(1, ceil((r - l) * scale).toInt()), max(1, ceil((b - t) * scale).toInt()), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (!transparent) c.drawColor(0xFFFFFFFF.toInt())
        c.scale(scale, scale)
        c.translate(-l, -t)
        drawItems(c, items)
        return bmp
    }

    /** Zeichnet Elemente wie in der App: Flächen, dann sichtbare Striche (Textmarker/Bleistift durchsichtig). */
    fun drawItems(c: Canvas, items: List<de.nachhilfemanager.skizze.model.Item>) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (item in items) {
            for (f in ItemRender.fills(item)) {
                fill.color = f.color
                c.drawPath(Path().apply {
                    moveTo(f.poly[0], f.poly[1])
                    for (i in 1 until f.poly.size / 2) lineTo(f.poly[2 * i], f.poly[2 * i + 1])
                    close()
                }, fill)
            }
            for (s in ItemRender.strokes(item)) {
                if (s.exportOnly) continue
                paint.color = s.color
                if (s.kind == RKind.PENCIL) paint.alpha = (255 * ItemRender.pencilAlpha(s.color)).toInt()
                paint.strokeWidth = s.width
                c.drawPath(Path().apply {
                    moveTo(s.pts[0], s.pts[1])
                    for (i in 1 until s.pts.size / 2) lineTo(s.pts[2 * i], s.pts[2 * i + 1])
                }, paint)
            }
        }
    }

    /** Legt die Skizze als Bild in die Zwischenablage. In Samsung Notes: lange tippen → Einfügen. */
    fun copyAsImage(context: Context, doc: SketchDocument): Boolean {
        val bmp = renderImage(doc) ?: return false
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        dir.listFiles()?.forEach { if (it.name.endsWith(".png")) it.delete() }
        val file = File(dir, "Skizze_${System.currentTimeMillis()}.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val clip = ClipData.newUri(context.contentResolver, "Skizze", uri)
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(clip)
        return true
    }
}
