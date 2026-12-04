package de.nachhilfemanager.skizze.export

import de.nachhilfemanager.skizze.model.InkItem
import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.PageFormat
import de.nachhilfemanager.skizze.model.PageTemplate
import de.nachhilfemanager.skizze.model.PenType
import de.nachhilfemanager.skizze.model.SketchDocument
import de.nachhilfemanager.skizze.sdocx.SdocxReader

/**
 * Macht aus einer Samsung-Notes-Datei eine bearbeitbare Skizze: jede Samsung-Seite wird eine Seite,
 * jeder Strich ein Stiftstrich (Stift → Kugelschreiber, Bleistift → Bleistift, Textmarker → Textmarker,
 * Pinsel/Füller mit Druck → Füller). Getippter Text, Bilder und Samsung-Formen werden nicht übernommen.
 */
object SdocxImport {

    class Result(val document: SketchDocument, val strokes: Int, val pages: Int)

    fun read(bytes: ByteArray): Result = toDocument(SdocxReader.read(bytes), paperHint(bytes))

    /**
     * Samsung legt das Papier als PDF in `media/` ab (z. B. „0@Kariert_Papier.pdf“). Aus dem Namen wird die
     * passende eingebaute Vorlage geraten; sonst leeres Papier.
     */
    fun paperHint(bytes: ByteArray): PageBackground {
        val names = runCatching {
            val out = ArrayList<String>()
            java.util.zip.ZipInputStream(bytes.inputStream()).use { z -> while (true) { out += (z.nextEntry ?: break).name } }
            out
        }.getOrDefault(emptyList()).filter { it.startsWith("media/") }.map { it.lowercase() }
        return when {
            names.any { "millimeter" in it } -> PageBackground.MILLIMETER
            names.any { "kariert" in it || "grid" in it || "squared" in it } -> PageBackground.GRID
            names.any { "punkt" in it || "dot" in it } -> PageBackground.DOTS
            names.any { "liniert" in it || "lined" in it || "line" in it } -> PageBackground.LINES
            names.any { "noten" in it || "music" in it } -> PageBackground.MUSIC
            else -> PageBackground.PLAIN
        }
    }

    fun toDocument(pages: List<SdocxReader.Page>, paper: PageBackground = PageBackground.PLAIN): Result {
        // Leere Seiten am Ende weglassen (Samsung Notes hängt immer eine leere Seite an)
        val used = pages.take((pages.indexOfLast { it.strokes.isNotEmpty() } + 1).coerceAtLeast(1))
            .take(SketchDocument.MAX_PAGES)
        val first = used.first()
        val format = if (first.width > first.height && first.height > 0) PageFormat.LANDSCAPE else PageFormat.PORTRAIT
        val doc = SketchDocument(format, pageCount = used.size)
        doc.templates.clear()
        repeat(used.size) { doc.templates += PageTemplate(paper) }
        var count = 0
        used.forEachIndexed { k, page ->
            val scale = if (page.width > 0) format.width.toFloat() / page.width else 1f
            val top = doc.pageTop(k)
            for (s in page.strokes) {
                val n = s.xy.size / 2
                if (n < 1) continue
                val pts = FloatArray(n * 2) { i -> if (i % 2 == 0) (s.xy[i] * scale).toFloat() else (s.xy[i] * scale).toFloat() + top }
                if (pts.any { it.isNaN() || it.isInfinite() }) continue
                val pen = when (s.kind) {
                    SdocxReader.Kind.PEN -> PenType.STIFT
                    SdocxReader.Kind.PENCIL -> PenType.BLEISTIFT
                    SdocxReader.Kind.MARKER -> PenType.TEXTMARKER
                    SdocxReader.Kind.BRUSH -> if (s.pressure != null) PenType.FUELLER else PenType.STIFT
                }
                val size = (s.size * scale).toFloat().coerceIn(0.3f, 200f)
                val pressures = if (pen == PenType.FUELLER) s.pressure else null
                doc.items += InkItem(doc.newId(), pen, s.color, size, pts, pressures)
                count++
            }
        }
        return Result(doc, count, used.size)
    }
}
