package de.nachhilfemanager.skizze

import de.nachhilfemanager.skizze.export.SdocxImport
import de.nachhilfemanager.skizze.model.InkItem
import de.nachhilfemanager.skizze.model.PenType
import de.nachhilfemanager.skizze.sdocx.SdocxPen
import de.nachhilfemanager.skizze.sdocx.SdocxReader
import de.nachhilfemanager.skizze.sdocx.SdocxStroke
import de.nachhilfemanager.skizze.sdocx.SdocxWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Samsung-Notes-Dateien einlesen: Rundlauf mit dem eigenen Writer und (falls vorhanden) echte Beispieldateien. */
class SdocxReaderTest {

    private fun line(x0: Double, y0: Double, x1: Double, y1: Double, n: Int = 40) =
        DoubleArray(n * 2) { i -> val t = (i / 2) / (n - 1.0); if (i % 2 == 0) x0 + (x1 - x0) * t else y0 + (y1 - y0) * t }

    private val red = 0xFFE53935.toInt()
    private val yellow = 0x80FFD54F.toInt()

    private fun sample(): ByteArray = SdocxWriter.buildPages(
        title = "Test",
        pageWidth = 720, pageHeight = 1018, background = -1,
        pages = listOf(
            listOf(
                SdocxStroke(line(50.0, 60.0, 300.0, 200.0), 2.5, red, SdocxPen.PEN),
                SdocxStroke(line(80.0, 400.0, 500.0, 410.0), 3.0, 0xFF333333.toInt(), SdocxPen.PENCIL),
            ),
            listOf(SdocxStroke(line(100.0, 100.0, 600.0, 100.0), 14.0, yellow, SdocxPen.MARKER)),
        ),
    ).deflatedBytes()

    @Test
    fun readsOwnFileBack() {
        val pages = SdocxReader.read(sample())
        // zwei Seiten mit Strichen plus die leere Seite, die Samsung Notes immer anhängt
        assertEquals(3, pages.size)
        assertEquals(720, pages[0].width)
        assertEquals(1018, pages[0].height)
        assertEquals(2, pages[0].strokes.size)
        assertEquals(1, pages[1].strokes.size)
        assertEquals(0, pages[2].strokes.size)

        val pen = pages[0].strokes[0]
        assertEquals(SdocxReader.Kind.PEN, pen.kind)
        assertEquals(red, pen.color)
        assertEquals(2.5, pen.size, 1e-4)
        // Punkte stimmen bis auf die 1/32-Rasterung (Writer verdichtet auf ≤ 2 Einheiten Abstand nicht – hier genau 40)
        assertEquals(50.0, pen.xy[0], 1e-9)
        assertEquals(60.0, pen.xy[1], 1e-9)
        assertTrue(abs(pen.xy[pen.xy.size - 2] - 300.0) < 0.1)
        assertTrue(abs(pen.xy[pen.xy.size - 1] - 200.0) < 0.1)

        assertEquals(SdocxReader.Kind.PENCIL, pages[0].strokes[1].kind)
        val marker = pages[1].strokes[0]
        assertEquals(SdocxReader.Kind.MARKER, marker.kind)
        assertEquals(yellow, marker.color)
        assertEquals(14.0, marker.size, 1e-4)
    }

    @Test
    fun importBecomesEditableNote() {
        val r = SdocxImport.read(sample())
        val doc = r.document
        assertEquals(2, r.pages) // leere Schlussseite fällt weg
        assertEquals(2, doc.pageCount)
        assertEquals(3, r.strokes)
        val inks = doc.items.filterIsInstance<InkItem>()
        assertEquals(listOf(PenType.STIFT, PenType.BLEISTIFT, PenType.TEXTMARKER), inks.map { it.pen })
        assertEquals(listOf(0, 0, 1), inks.map { doc.pageOf(it) })
        // Textmarker auf Seite 2 sitzt um eine Seite (plus Abstand) nach unten verschoben
        assertEquals(doc.pageTop(1) + 100f, inks[2].points[1], 0.05f)
        assertEquals(inks.map { it.id }.toSet().size, inks.size)
    }

    @Test
    fun paperFromSamsungMediaName() {
        val zip = java.io.ByteArrayOutputStream().also { bo ->
            java.util.zip.ZipOutputStream(bo).use { z -> z.putNextEntry(java.util.zip.ZipEntry("media/0@Kariert_Papier.pdf")); z.closeEntry() }
        }.toByteArray()
        assertEquals(de.nachhilfemanager.skizze.model.PageBackground.GRID, SdocxImport.paperHint(zip))
        assertEquals(de.nachhilfemanager.skizze.model.PageBackground.PLAIN, SdocxImport.paperHint(sample()))
    }

    @Test
    fun samsungPenNarrowsWhenFastAndDensePointsAreThinned() {
        // 400 Punkte im Abstand 0,6 bei 2 ms (0,3 Einheiten/ms, wie Handschrift) → schmaler als die Stiftgröße
        val n = 400
        val xy = DoubleArray(n * 2) { i -> if (i % 2 == 0) (i / 2) * 0.6 else 100.0 }
        val fast = SdocxImport.inkPenWidths(xy, IntArray(n) { if (it == 0) 0 else 2 })!!
        assertEquals(1f, fast[0], 1e-6f)
        assertTrue(fast.last() < 0.8f && fast.last() > 0.7f)
        // langsam (0,05 Einheiten/ms): volle Breite → kein Breitenverlauf nötig
        assertEquals(null, SdocxImport.inkPenWidths(xy, IntArray(n) { if (it == 0) 0 else 12 }))
        // Gerade aus 400 Punkten → 2 Punkte
        val pts = FloatArray(n * 2) { xy[it].toFloat() }
        assertEquals(2, SdocxImport.simplify(pts, SdocxImport.SIMPLIFY_TOLERANCE).size)
        // Bleistift: deckend wie in der App, halb durchsichtig deutlich heller (Samsungs Körnung)
        assertEquals(de.nachhilfemanager.skizze.model.ItemRender.PENCIL_VIEW_ALPHA, de.nachhilfemanager.skizze.model.ItemRender.pencilAlpha(-0x1000000), 1e-3f)
        assertTrue(de.nachhilfemanager.skizze.model.ItemRender.pencilAlpha(0x80000000.toInt()) < 0.45f)
    }

    @Test
    fun rejectsOtherFiles() {
        val zipWithoutPages = java.io.ByteArrayOutputStream().also { bo ->
            java.util.zip.ZipOutputStream(bo).use { z -> z.putNextEntry(java.util.zip.ZipEntry("hallo.txt")); z.write("x".toByteArray()); z.closeEntry() }
        }.toByteArray()
        assertTrue(runCatching { SdocxReader.read(zipWithoutPages) }.isFailure)
        assertTrue(runCatching { SdocxReader.read("kein zip".toByteArray()) }.isFailure)
    }

    /** Echte Samsung-Notes-Dateien (nicht im Repository): Pfad per Umgebungsvariable SDOCX_SAMPLES (Ordner). */
    @Test
    fun readsRealSamsungFilesIfAvailable() {
        val dir = System.getenv("SDOCX_SAMPLES")?.let(::File) ?: return
        val files = dir.listFiles { f -> f.name.endsWith(".sdocx") }.orEmpty()
        for (f in files) {
            val pages = SdocxReader.read(f.readBytes())
            val r = SdocxImport.read(f.readBytes())
            println("${f.name}: ${pages.size} Seiten, ${pages.sumOf { it.strokes.size }} Striche, Seite 1 ${pages[0].width}×${pages[0].height}, " +
                "Stifte ${pages.flatMap { it.strokes }.groupingBy { it.kind }.eachCount()} → ${r.pages} Seiten")
            assertTrue(pages.isNotEmpty())
            if ("Chemie" in f.name) assertEquals(de.nachhilfemanager.skizze.model.PageBackground.GRID, r.document.templateOf(0).background)
        }
    }
}
