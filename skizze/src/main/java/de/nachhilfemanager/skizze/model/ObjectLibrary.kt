package de.nachhilfemanager.skizze.model

import java.io.File

/** Ein gespeichertes Objekt der Bibliothek (wie die „Elemente“ in GoodNotes). */
data class SavedObject(val id: String, val name: String, val created: Long, val used: Long)

/**
 * Objekte-Bibliothek: Ausgewähltes (Handschrift, Formen, Pfeile, Graphen …) wird als Objekt gespeichert und lässt
 * sich jederzeit wieder einfügen – auch in anderen Skizzen. Jedes Objekt ist eine kleine Skizzendatei mit
 * Elementen, deren linke obere Ecke bei (0, 0) liegt; dazu ein Verzeichnis mit Name und Zeitstempeln.
 */
class ObjectLibrary(private val dir: File) {

    init { dir.mkdirs() }

    private val index get() = File(dir, "verzeichnis.tsv")

    fun list(): List<SavedObject> {
        val f = index
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 4) null else runCatching { SavedObject(p[0], p[3], p[1].toLong(), p[2].toLong()) }.getOrNull()
        }.filter { File(dir, it.id + ".bin").exists() }.sortedByDescending { it.used }
    }

    private fun write(list: List<SavedObject>) {
        val tmp = File(dir, "verzeichnis.tmp")
        tmp.writeText(list.joinToString("\n") { "${it.id}\t${it.created}\t${it.used}\t${clean(it.name)}" })
        tmp.renameTo(index)
    }

    private fun clean(name: String) = name.replace('\t', ' ').replace('\n', ' ').trim().take(60)

    /** Speichert [items] als neues Objekt. */
    fun save(name: String, items: List<Item>, now: Long = System.currentTimeMillis()): SavedObject {
        require(items.isNotEmpty()) { "Nichts ausgewählt" }
        val b = ItemRender.bounds(items.flatMap { ItemRender.strokes(it) })
        val shift = Affine.translate(-b[0], -b[1])
        val doc = SketchDocument(items = items.mapIndexed { i, it -> it.transformed(shift).withId(i + 1L) }.toMutableList())
        val id = "obj_" + now.toString(36) + "_" + (Math.random() * 1e6).toInt().toString(36)
        File(dir, "$id.bin").outputStream().use { doc.writeTo(it) }
        val obj = SavedObject(id, clean(name).ifEmpty { "Objekt" }, now, now)
        write(list() + obj)
        return obj
    }

    /** Elemente eines Objekts (linke obere Ecke bei 0, 0). */
    fun load(id: String): List<Item> =
        runCatching { File(dir, "$id.bin").inputStream().use { SketchDocument.readFrom(it).items.toList() } }.getOrDefault(emptyList())

    /** Zuletzt benutzt (nach vorne sortieren). */
    fun touch(id: String, now: Long = System.currentTimeMillis()) =
        write(list().map { if (it.id == id) it.copy(used = now) else it })

    fun rename(id: String, name: String) = write(list().map { if (it.id == id) it.copy(name = clean(name).ifEmpty { it.name }) else it })

    fun delete(id: String) {
        File(dir, "$id.bin").delete()
        File(dir, "$id.png").delete()
        write(list().filter { it.id != id })
    }

    fun thumbnailFile(id: String) = File(dir, "$id.png")
}
