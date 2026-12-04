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

    /** Abweichung in Seiteneinheiten, ab der ein Punkt behalten wird (bei 600 % Zoom etwa 1–2 px). */
    const val SIMPLIFY_TOLERANCE = 0.08f

    /** [paperName]/[paper]: Samsungs Papier-Datei (PDF/Bild) – wird zur eigenen Vorlage der Notiz. */
    class Result(val document: SketchDocument, val strokes: Int, val pages: Int, val paperName: String? = null, val paper: ByteArray? = null)

    fun read(bytes: ByteArray): Result {
        val note = SdocxReader.readNote(bytes)
        val r = toDocument(note.pages, paperHint(bytes))
        return Result(r.document, r.strokes, r.pages, note.paperName, note.paper)
    }

    /**
     * Breite des Samsung-Stifts (InkPen2) je Punkt als Anteil der Stiftgröße. Gemessen (drawconvert, §8): Druck
     * zählt nicht, aber das Tempo: langsam (≤ 0,1 Einheiten/ms) volle Breite, ab 0,5 Einheiten/ms wird der
     * Strich über rund 100 Einheiten Weg bis auf 0,535 schmaler. Null = überall volle Breite.
     */
    fun inkPenWidths(xy: DoubleArray, dt: IntArray?): FloatArray? {
        val n = xy.size / 2
        if (dt == null || n < 2) return null
        val out = FloatArray(n)
        var f = 1.0
        out[0] = 1f
        var narrow = false
        for (i in 1 until n) {
            val d = Math.hypot(xy[2 * i] - xy[2 * i - 2], xy[2 * i + 1] - xy[2 * i - 1])
            val v = d / maxOf(dt[i], 1)
            val target = when {
                v <= 0.1 -> 1.0
                v >= 0.5 -> 0.535
                else -> 1.0 - (v - 0.1) / 0.4 * 0.465
            }
            val step = 0.0045 * d
            f = if (f > target) maxOf(target, f - step) else minOf(target, f + step)
            out[i] = f.toFloat()
            if (f < 0.985) narrow = true
        }
        return if (narrow) out else null
    }

    /** Punkte, die weniger als [tol] von der Linie ihrer Nachbarn abweichen, weglassen (Samsung tastet sehr dicht ab). */
    fun simplify(pts: FloatArray, tol: Float): IntArray {
        val n = pts.size / 2
        if (n <= 2) return IntArray(n) { it }
        val keep = BooleanArray(n)
        keep[0] = true; keep[n - 1] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to n - 1)
        val tol2 = tol * tol
        while (stack.isNotEmpty()) {
            val (a, b) = stack.removeLast()
            if (b - a < 2) continue
            val ax = pts[2 * a]; val ay = pts[2 * a + 1]
            val dx = pts[2 * b] - ax; val dy = pts[2 * b + 1] - ay
            val len2 = dx * dx + dy * dy
            var worst = -1f; var at = -1
            for (i in a + 1 until b) {
                val px = pts[2 * i] - ax; val py = pts[2 * i + 1] - ay
                val d2 = if (len2 < 1e-9f) px * px + py * py else {
                    val c = px * dy - py * dx
                    c * c / len2
                }
                if (d2 > worst) { worst = d2; at = i }
            }
            if (worst > tol2) { keep[at] = true; stack.addLast(a to at); stack.addLast(at to b) }
        }
        return (0 until n).filter { keep[it] }.toIntArray()
    }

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
                val all = FloatArray(n * 2) { i -> if (i % 2 == 0) (s.xy[i] * scale).toFloat() else (s.xy[i] * scale).toFloat() + top }
                if (all.any { it.isNaN() || it.isInfinite() }) continue
                // Breite je Punkt (vor dem Ausdünnen, das Tempo braucht alle Punkte)
                val widths: FloatArray? = when (s.kind) {
                    SdocxReader.Kind.PEN -> inkPenWidths(s.xy, s.dt)?.let { f -> FloatArray(n) { ((f[it] - 0.3f) / 0.9f).coerceIn(0f, 1f) } }
                    SdocxReader.Kind.BRUSH, SdocxReader.Kind.FOUNTAIN -> s.pressure
                    else -> null
                }
                val pen = when (s.kind) {
                    SdocxReader.Kind.PEN -> if (widths != null) PenType.FUELLER else PenType.STIFT
                    SdocxReader.Kind.PENCIL -> PenType.BLEISTIFT
                    SdocxReader.Kind.MARKER -> PenType.TEXTMARKER
                    SdocxReader.Kind.BRUSH -> if (widths != null) PenType.PINSEL else PenType.STIFT
                    SdocxReader.Kind.FOUNTAIN -> if (widths != null) PenType.FUELLER else PenType.STIFT
                    SdocxReader.Kind.OBLIQUE -> PenType.KALLIGRAFIE
                }
                val keep = simplify(all, SIMPLIFY_TOLERANCE)
                val pts = if (keep.size == n) all else FloatArray(keep.size * 2) { i -> all[2 * keep[i / 2] + (i % 2)] }
                val pressures = widths?.let { w -> if (keep.size == n) w else FloatArray(keep.size) { w[keep[it]] } }
                val size = (s.size * scale).toFloat().coerceIn(0.3f, 200f)
                doc.items += InkItem(doc.newId(), pen, s.color, size, pts, pressures)
                count++
            }
        }
        return Result(doc, count, used.size)
    }
}
