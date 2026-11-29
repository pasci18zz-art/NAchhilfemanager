package de.nachhilfemanager.skizze.model

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.min

/**
 * Handschrift bereinigen: schräge Zeilen begradigen und Wörter auf eine gemeinsame Grundlinie setzen.
 * Die Striche selbst bleiben erhalten (keine Umwandlung in Text) – sie werden nur gedreht und verschoben.
 */
object HandwritingCleanup {

    class Line(val items: List<InkItem>, val left: Float, val top: Float, val right: Float, val bottom: Float)

    private fun box(i: InkItem): FloatArray = ItemRender.boundsOf(i.points)

    /** Teilt Handschrift in Zeilen (nach senkrechter Überlappung), von oben nach unten, je Zeile von links nach rechts. */
    fun lines(items: List<InkItem>): List<Line> {
        val ink = items.filter { it.pen != PenType.TEXTMARKER && it.pointCount > 0 }
        if (ink.isEmpty()) return emptyList()
        val boxes = ink.associateWith { box(it) }
        val heights = boxes.values.map { it[3] - it[1] }.sorted()
        val typical = max(4f, heights[heights.size / 2])
        val sorted = ink.sortedBy { (boxes.getValue(it)[1] + boxes.getValue(it)[3]) / 2 }
        val groups = ArrayList<MutableList<InkItem>>()
        val bands = ArrayList<FloatArray>() // [top, bottom] je Zeile
        for (it in sorted) {
            val b = boxes.getValue(it)
            val cy = (b[1] + b[3]) / 2
            // in eine Zeile, deren Band die Mitte enthält (etwas großzügiger)
            val idx = bands.indexOfFirst { band -> cy >= band[0] - 0.25f * typical && cy <= band[1] + 0.25f * typical }
            if (idx >= 0) {
                groups[idx] += it
                // Band wächst nur mit „normal hohen“ Strichen (Unterlängen/Striche über mehrere Zeilen verzerren sonst)
                if (b[3] - b[1] < 2.2f * typical) { bands[idx][0] = min(bands[idx][0], b[1]); bands[idx][1] = max(bands[idx][1], b[3]) }
            } else {
                groups += mutableListOf(it)
                bands += floatArrayOf(b[1], b[3])
            }
        }
        return groups.map { g ->
            val bs = g.map { boxes.getValue(it) }
            Line(
                g.sortedBy { boxes.getValue(it)[0] },
                bs.minOf { it[0] }, bs.minOf { it[1] }, bs.maxOf { it[2] }, bs.maxOf { it[3] },
            )
        }.sortedBy { it.top }
    }

    /** Wörter einer Zeile: Gruppen mit Lücken größer als ~0,45 × Zeilenhöhe. */
    private fun words(line: Line): List<List<InkItem>> {
        val h = line.bottom - line.top
        val out = ArrayList<MutableList<InkItem>>()
        var right = Float.NEGATIVE_INFINITY
        for (it in line.items) {
            val b = box(it)
            if (out.isEmpty() || b[0] - right > 0.45f * h) out += mutableListOf(it) else out.last() += it
            right = max(right, b[2])
        }
        return out
    }

    /**
     * Begradigt jede Zeile (Drehung um ihre Mitte, höchstens ±20°) und setzt die Wörter auf die gemeinsame
     * Grundlinie. Liefert die geänderten Striche (gleiche IDs).
     */
    fun straighten(items: List<InkItem>, alignWords: Boolean = true): Map<Long, InkItem> {
        val result = HashMap<Long, InkItem>()
        for (line in lines(items)) {
            // Neigung aus den Unterkanten der Striche (Grundlinie), Ausreißer (Unterlängen) gedämpft
            val pts = line.items.map { val b = box(it); ((b[0] + b[2]) / 2) to b[3] }
            var angle = 0f
            if (pts.size >= 2 && line.right - line.left > 2 * (line.bottom - line.top)) {
                val slope = robustSlope(pts)
                angle = atan(slope).coerceIn(-0.35f, 0.35f)
            }
            val cx = (line.left + line.right) / 2; val cy = (line.top + line.bottom) / 2
            val rot = Affine.rotate(-angle, cx, cy)
            var rotated = line.items.map { it.transformed(rot) as InkItem }
            if (alignWords) {
                val ws = words(Line(rotated, line.left, line.top, line.right, line.bottom))
                val baselines = ws.map { w -> wordBaseline(w) }
                val target = baselines.sorted()[baselines.size / 2]
                val shifted = ArrayList<InkItem>()
                ws.forEachIndexed { i, w ->
                    val dy = (target - baselines[i]).coerceIn(-0.6f * (line.bottom - line.top), 0.6f * (line.bottom - line.top))
                    val t = Affine.translate(0f, dy)
                    w.forEach { shifted += it.transformed(t) as InkItem }
                }
                rotated = shifted
            }
            rotated.forEach { result[it.id] = it }
        }
        return result
    }

    /** Grundlinie eines Worts: Median der Unterkanten seiner normal hohen Striche (Unterlängen zählen nicht). */
    private fun wordBaseline(word: List<InkItem>): Float {
        val boxes = word.map { box(it) }
        val hs = boxes.map { it[3] - it[1] }.sorted()
        val typical = hs[hs.size / 2]
        val bottoms = boxes.filter { it[3] - it[1] <= 1.4f * typical + 1f }.map { it[3] }.sorted()
        return if (bottoms.isEmpty()) boxes.map { it[3] }.sorted()[boxes.size / 2] else bottoms[bottoms.size / 2]
    }

    /** Steigung nach Theil-Sen (Median der paarweisen Steigungen) – unempfindlich gegen Unterlängen. */
    private fun robustSlope(pts: List<Pair<Float, Float>>): Float {
        val slopes = ArrayList<Float>()
        for (i in pts.indices) for (j in i + 1 until pts.size) {
            val dx = pts[j].first - pts[i].first
            if (abs(dx) > 1f) slopes += (pts[j].second - pts[i].second) / dx
        }
        if (slopes.isEmpty()) return 0f
        slopes.sort()
        return slopes[slopes.size / 2]
    }
}
