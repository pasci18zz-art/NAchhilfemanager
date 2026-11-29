package de.nachhilfemanager.app.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.util.AtomicFile
import de.nachhilfemanager.app.data.ink.DocumentInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

/** Verwaltet die lokal gespeicherten PDF-Dateien (internes App-Verzeichnis, kein Cloud-Speicher). */
class PdfFileStore(private val context: Context) {

    val documentsDir: File = File(context.filesDir, "documents").apply { mkdirs() }
    private val thumbsDir: File get() = File(context.cacheDir, "thumbs").apply { mkdirs() }
    private val incomingDir: File get() = File(context.filesDir, "incoming").apply { mkdirs() }

    fun fileFor(fileName: String): File = File(documentsDir, fileName)

    data class CopiedPdf(
        val tempFile: File,
        val sha256: String,
        val sizeBytes: Long,
        val pageCount: Int,
        val displayName: String,
    )

    /**
     * Kopiert eine (ggf. nur temporär lesbare) Content-URI vollständig in den App-Speicher,
     * berechnet die Prüfsumme und validiert, dass es sich um ein lesbares PDF handelt.
     */
    suspend fun copyIn(uri: Uri): CopiedPdf = withContext(Dispatchers.IO) {
        val name = queryDisplayName(uri) ?: "Dokument.pdf"
        val tmp = File(incomingDir, UUID.randomUUID().toString() + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Datei konnte nicht geöffnet werden")
        input.use { ins ->
            FileOutputStream(tmp).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val r = ins.read(buf)
                    if (r < 0) break
                    digest.update(buf, 0, r)
                    out.write(buf, 0, r)
                    size += r
                }
                out.fd.sync()
            }
        }
        val pages = try {
            pageCounter(tmp)
        } catch (t: Throwable) {
            tmp.delete()
            throw IllegalArgumentException("\"$name\" ist keine lesbare PDF-Datei", t)
        }
        CopiedPdf(tmp, digest.digest().toHex(), size, pages, name.cleanPdfName())
    }

    /** Verschiebt eine kopierte Datei an ihren endgültigen Speicherort. */
    fun commit(copied: CopiedPdf): String {
        val fileName = UUID.randomUUID().toString() + ".pdf"
        val target = fileFor(fileName)
        if (!copied.tempFile.renameTo(target)) {
            copied.tempFile.copyTo(target, overwrite = true)
            copied.tempFile.delete()
        }
        return fileName
    }

    fun discard(copied: CopiedPdf) {
        copied.tempFile.delete()
    }

    fun delete(fileName: String) {
        fileFor(fileName).delete()
        clearThumbs(fileName)
    }

    fun clearThumbs(fileName: String) {
        thumbsDir.listFiles { f -> f.name.startsWith(fileName.substringBefore('.')) }?.forEach { it.delete() }
    }

    fun totalSize(): Long = documentsDir.listFiles()?.sumOf { it.length() } ?: 0L

    /** Entfernt liegengebliebene Teil-Kopien abgebrochener Importe (älter als eine Stunde). */
    fun cleanupIncoming() {
        val limit = System.currentTimeMillis() - 60 * 60 * 1000L
        incomingDir.listFiles()?.filter { it.lastModified() < limit }?.forEach { it.delete() }
    }

    fun clearAllThumbs() {
        thumbsDir.listFiles()?.forEach { it.delete() }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    /** Erzeugt (oder lädt aus dem Cache) ein Vorschaubild der ersten Seite. */
    suspend fun thumbnail(fileName: String, widthPx: Int, page: Int = 0): Bitmap? = withContext(Dispatchers.IO) {
        val key = fileName.substringBefore('.') + "_p" + page + "_w" + widthPx + ".png"
        val cached = File(thumbsDir, key)
        if (cached.exists()) {
            android.graphics.BitmapFactory.decodeFile(cached.absolutePath)?.let { return@withContext it }
        }
        val src = fileFor(fileName)
        if (!src.exists()) return@withContext null
        val bmp = renderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (renderer.pageCount == 0) return@use null
                        renderer.openPage(page.coerceIn(0, renderer.pageCount - 1)).use { p ->
                            val h = (widthPx * p.height.toFloat() / p.width).toInt().coerceAtLeast(1)
                            val b = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
                            b.eraseColor(Color.WHITE)
                            p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            b
                        }
                    }
                }
            }.getOrNull()
        } ?: return@withContext null
        runCatching { FileOutputStream(cached).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        bmp
    }

    companion object {
        private val renderMutex = Mutex()

        /** Seitenzahl ermitteln (in Tests austauschbar, da Robolectric kein PDFium enthält). */
        @Volatile
        var pageCounter: (File) -> Int = { pageCountOf(it) }

        fun pageCountOf(file: File): Int =
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            }

        private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

        fun String.cleanPdfName(): String {
            val base = trim().ifEmpty { "Dokument.pdf" }
            return if (base.lowercase().endsWith(".pdf")) base else "$base.pdf"
        }
    }
}

/** Speichert Annotationen je Dokument atomar (Schreiben in Temp-Datei + Umbenennen). */
class AnnotationStore(context: Context) {
    val dir: File = File(context.filesDir, "annotations").apply { mkdirs() }
    private val lock = Any()

    fun fileFor(documentId: Long) = File(dir, "doc_$documentId.ink")

    suspend fun load(documentId: Long): DocumentInk = withContext(Dispatchers.IO) { loadBlocking(documentId) }

    fun loadBlocking(documentId: Long): DocumentInk = synchronized(lock) {
        val af = AtomicFile(fileFor(documentId))
        if (!af.baseFile.exists()) return DocumentInk()
        runCatching { af.openRead().use { DocumentInk.readFrom(it) } }.getOrElse { DocumentInk() }
    }

    suspend fun save(documentId: Long, ink: DocumentInk) = withContext(Dispatchers.IO) { saveBlocking(documentId, ink) }

    /** Synchrones Speichern (z. B. aus onPause), damit beim Sperren/Beenden nichts verloren geht. */
    fun saveBlocking(documentId: Long, ink: DocumentInk): Unit = synchronized(lock) {
        val af = AtomicFile(fileFor(documentId))
        if (ink.isEmpty) {
            af.delete()
            return
        }
        val out = af.startWrite()
        try {
            ink.writeTo(out)
            af.finishWrite(out)
        } catch (t: Throwable) {
            af.failWrite(out)
            throw t
        }
    }

    fun delete(documentId: Long) {
        AtomicFile(fileFor(documentId)).delete()
    }

    fun hasAnnotations(documentId: Long): Boolean = fileFor(documentId).exists()

    fun totalSize(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L
}
