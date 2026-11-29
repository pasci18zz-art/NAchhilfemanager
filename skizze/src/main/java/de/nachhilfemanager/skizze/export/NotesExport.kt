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
import de.nachhilfemanager.skizze.model.SketchDocument
import de.nachhilfemanager.skizze.model.Stroke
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

    /** Wandelt die Skizze in Samsung-Notes-Striche um (Punktabstand ≤ 2 Einheiten, lange Striche geteilt). */
    fun toSdocxStrokes(doc: SketchDocument): List<SdocxStroke> {
        val out = ArrayList<SdocxStroke>(doc.strokes.size)
        for (s in doc.strokes) {
            val xy = DoubleArray(s.points.size) { s.points[it].toDouble() }
            val dense = SdocxWriter.densify(if (s.pointCount == 1) xy + doubleArrayOf(xy[0] + 0.0625, xy[1]) else xy)
            val n = dense.size / 2
            val max = SdocxWriter.MAX_STROKE_POINTS
            var start = 0
            while (start < n - 1) {
                val end = min(n - 1, start + max - 1)
                out += SdocxStroke(dense.copyOfRange(start * 2, (end + 1) * 2), s.size.toDouble(), s.color)
                start = end // Teilstücke teilen sich den Verbindungspunkt
            }
        }
        return out
    }

    fun buildSdocx(doc: SketchDocument, title: String): ByteArray =
        SdocxWriter.build(
            title = title,
            pageWidth = doc.format.width,
            pageHeight = doc.format.height,
            background = 0xFFFFFFFF.toInt(),
            strokes = toSdocxStrokes(doc),
        ).deflatedBytes()

    /**
     * Schreibt die Notiz in den App-Cache (für Samsung Notes/Teilen) und zusätzlich nach
     * „Download/Skizzenblock“, damit sie auch über „Eigene Dateien“ geöffnet werden kann.
     */
    fun export(context: Context, doc: SketchDocument): Exported {
        val now = Date()
        val title = title(now)
        val name = fileStem(now) + ".sdocx"
        val bytes = buildSdocx(doc, title)
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        dir.listFiles()?.forEach { if (it.name.endsWith(".sdocx")) it.delete() }
        val file = File(dir, name)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val downloads = runCatching { saveToDownloads(context, name, bytes) }.getOrNull()
        return Exported(name, title, file, uri, downloads)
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
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (s in doc.strokes) {
            val bb = s.bounds; val h = s.size / 2f
            l = min(l, bb[0] - h); t = min(t, bb[1] - h); r = max(r, bb[2] + h); b = max(b, bb[3] + h)
        }
        val pad = 6f
        l = floor(l - pad); t = floor(t - pad); r = ceil(r + pad); b = ceil(b + pad)
        val scale = min(pxPerUnit, maxSide / max(r - l, b - t))
        val w = max(1, ceil((r - l) * scale).toInt())
        val h = max(1, ceil((b - t) * scale).toInt())
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        c.translate(-l, -t)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        for (s in doc.strokes) {
            paint.color = s.color
            paint.strokeWidth = s.size
            c.drawPath(pathOf(s), paint)
        }
        return bmp
    }

    private fun pathOf(s: Stroke) = Path().apply {
        moveTo(s.x(0), s.y(0))
        if (s.pointCount == 1) lineTo(s.x(0) + 0.0625f, s.y(0))
        for (i in 1 until s.pointCount) lineTo(s.x(i), s.y(i))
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
