package de.nachhilfemanager.skizze.export

import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.RKind
import de.nachhilfemanager.skizze.model.RStroke

/**
 * Seitenvorlage als Hilfslinien-Striche für Samsung Notes. Das Dateiformat kennt keine Vorlagen, die wir setzen
 * können; also werden die Linien als wenige, sehr dünne helle Striche an den Seitenanfang gelegt: je Richtung
 * **ein** Strich (Schlangenlinie), damit sie sich in Samsung Notes als ein Objekt auswählen und löschen lassen.
 * Punktraster und Checkliste lassen sich so nicht sinnvoll darstellen und entfallen.
 */
object TemplateStrokes {

    private const val CELL = 18f
    private const val WIDTH = 0.5f
    private const val GRID = 0xFFDCE3EE.toInt()
    private const val MARGIN = 0xFFF2A7A7.toInt()
    private const val CORNELL = 0xFF9DB4D6.toInt()
    private const val MUSIC = 0xFFA9B3C2.toInt()
    private const val MM_MID = 0xFFEDB79A.toInt()
    private const val MM_STRONG = 0xFFE0906A.toInt()

    /** Kann die Vorlage als Striche übertragen werden? */
    fun supported(bg: PageBackground): Boolean = when (bg) {
        PageBackground.PLAIN, PageBackground.DOTS, PageBackground.ISO_DOTS, PageBackground.TODO -> false
        else -> true
    }

    fun strokes(bg: PageBackground, w: Float, h: Float): List<RStroke> {
        val out = ArrayList<RStroke>()
        fun add(color: Int, pts: FloatArray) { if (pts.size >= 4) out += RStroke(pts, WIDTH, color, RKind.PEN) }
        when (bg) {
            PageBackground.GRID -> { add(GRID, horizontal(CELL, w, h)); add(GRID, vertical(CELL, w, h)) }
            PageBackground.GRID_SMALL -> { add(GRID, horizontal(CELL / 2, w, h)); add(GRID, vertical(CELL / 2, w, h)) }
            PageBackground.LINES -> add(GRID, horizontal(CELL * 1.5f, w, h))
            PageBackground.LINES_NARROW -> add(GRID, horizontal(CELL * 1.2f, w, h))
            PageBackground.LINES_MARGIN -> {
                add(GRID, horizontal(CELL * 1.5f, w, h, y0 = CELL * 5))
                add(MARGIN, floatArrayOf(CELL * 5, 0f, CELL * 5, h))
            }
            PageBackground.MILLIMETER -> {
                add(MM_MID, horizontal(CELL, w, h)); add(MM_MID, vertical(CELL, w, h))
                add(MM_STRONG, horizontal(CELL * 2, w, h)); add(MM_STRONG, vertical(CELL * 2, w, h))
            }
            PageBackground.CORNELL -> {
                val head = CELL * 4; val summary = h - CELL * 11; val cue = w * 0.28f
                add(GRID, horizontal(CELL * 1.5f, w, h, y0 = head, y1 = summary, x0 = cue))
                add(CORNELL, floatArrayOf(0f, head, w, head, w, summary, 0f, summary))
                add(CORNELL, floatArrayOf(cue, head, cue, summary))
            }
            PageBackground.MUSIC -> {
                val line = CELL * 0.4f
                var staff = CELL * 4
                while (staff + 4 * line < h - CELL * 2) {
                    add(MUSIC, horizontal(line, w, h, y0 = staff, y1 = staff + 4 * line, x0 = CELL * 2, x1 = w - CELL * 2))
                    staff += CELL * 4.5f
                }
            }
            else -> Unit
        }
        return out
    }

    /** Waagerechte Linien als eine Schlangenlinie von y0 bis y1 (an den Enden verbunden). */
    private fun horizontal(gap: Float, w: Float, h: Float, y0: Float = gap, y1: Float = h, x0: Float = 0f, x1: Float = w): FloatArray {
        val l = ArrayList<Float>()
        var y = y0; var left = true
        while (y <= y1 + 0.01f) {
            if (left) { l += x0; l += y; l += x1; l += y } else { l += x1; l += y; l += x0; l += y }
            left = !left; y += gap
        }
        return l.toFloatArray()
    }

    private fun vertical(gap: Float, w: Float, h: Float): FloatArray {
        val l = ArrayList<Float>()
        var x = gap; var top = true
        while (x < w - 0.01f) {
            if (top) { l += x; l += 0f; l += x; l += h } else { l += x; l += h; l += x; l += 0f }
            top = !top; x += gap
        }
        return l.toFloatArray()
    }
}
