package de.nachhilfemanager.skizze.model

import java.io.File

/** Eine Notiz der Startseite. [coverColor] 0 = kein Cover (Vorschau der ersten Seite), [coverIcon] Index des Symbols. */
data class NoteInfo(
    val id: String,
    val title: String,
    val folderId: String?,
    val coverColor: Int,
    val coverIcon: Int,
    val created: Long,
    val modified: Long,
)

/** Ein Ordner der Startseite. */
data class FolderInfo(val id: String, val name: String, val color: Int)

/**
 * Notizen und Ordner (wie in Samsung Notes): jede Notiz ist eine Skizzendatei `<id>.bin` mit Vorschaubild
 * `<id>.png`; Verzeichnisse als einfache Textdateien (Tab-getrennt).
 */
class NoteStore(private val dir: File) {

    init { dir.mkdirs() }

    private val notesIndex get() = File(dir, "notizen.tsv")
    private val foldersIndex get() = File(dir, "ordner.tsv")

    fun file(id: String) = File(dir, "$id.bin")
    fun thumbnail(id: String) = File(dir, "$id.png")

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').trim().take(80)

    fun notes(): List<NoteInfo> {
        if (!notesIndex.exists()) return emptyList()
        return notesIndex.readLines().mapNotNull { l ->
            val p = l.split('\t')
            if (p.size < 7) null else runCatching {
                NoteInfo(p[0], p[6], p[1].ifEmpty { null }, p[2].toInt(), p[3].toInt(), p[4].toLong(), p[5].toLong())
            }.getOrNull()
        }.filter { file(it.id).exists() }.sortedByDescending { it.modified }
    }

    fun folders(): List<FolderInfo> {
        if (!foldersIndex.exists()) return emptyList()
        return foldersIndex.readLines().mapNotNull { l ->
            val p = l.split('\t')
            if (p.size < 3) null else runCatching { FolderInfo(p[0], p[2], p[1].toInt()) }.getOrNull()
        }
    }

    private fun writeNotes(list: List<NoteInfo>) = atomicWrite(notesIndex, list.joinToString("\n") {
        "${it.id}\t${it.folderId.orEmpty()}\t${it.coverColor}\t${it.coverIcon}\t${it.created}\t${it.modified}\t${clean(it.title)}"
    })

    private fun writeFolders(list: List<FolderInfo>) = atomicWrite(foldersIndex, list.joinToString("\n") { "${it.id}\t${it.color}\t${clean(it.name)}" })

    private fun atomicWrite(f: File, text: String) {
        val tmp = File(dir, f.name + ".tmp")
        tmp.writeText(text)
        tmp.renameTo(f)
    }

    private fun newId(prefix: String) = prefix + System.currentTimeMillis().toString(36) + (Math.random() * 1e6).toInt().toString(36)

    /** Neue Notiz mit dem Inhalt [doc]. */
    fun create(title: String, folderId: String?, doc: SketchDocument, now: Long = System.currentTimeMillis()): NoteInfo {
        val n = NoteInfo(newId("n"), clean(title).ifEmpty { "Notiz" }, folderId, 0, 0, now, now)
        file(n.id).outputStream().use { doc.writeTo(it) }
        writeNotes(notes() + n)
        return n
    }

    fun update(id: String, f: (NoteInfo) -> NoteInfo) = writeNotes(notes().map { if (it.id == id) f(it) else it })

    fun touch(id: String, now: Long = System.currentTimeMillis()) = update(id) { it.copy(modified = now) }

    fun delete(id: String) {
        file(id).delete(); thumbnail(id).delete()
        writeNotes(notes().filter { it.id != id })
    }

    fun createFolder(name: String, color: Int): FolderInfo {
        val f = FolderInfo(newId("o"), clean(name).ifEmpty { "Ordner" }, color)
        writeFolders(folders() + f)
        return f
    }

    fun updateFolder(id: String, f: (FolderInfo) -> FolderInfo) = writeFolders(folders().map { if (it.id == id) f(it) else it })

    /** Ordner löschen – seine Notizen bleiben erhalten (ohne Ordner). */
    fun deleteFolder(id: String) {
        writeFolders(folders().filter { it.id != id })
        writeNotes(notes().map { if (it.folderId == id) it.copy(folderId = null) else it })
    }
}
