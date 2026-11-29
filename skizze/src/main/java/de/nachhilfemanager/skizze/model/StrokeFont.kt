package de.nachhilfemanager.skizze.model

import java.io.InputStream
import kotlin.math.max

/**
 * Einstrichige Schrift „EMS Readability“ (SIL OFL, siehe assets/licenses). Jede Glyphe besteht aus Linienzügen –
 * Text wird so als echte Stiftstriche gezeichnet und kommt in Samsung Notes genauso an.
 */
object StrokeFont {

    class Glyph(val advance: Float, val polys: List<FloatArray>)

    private var glyphs: Map<Int, Glyph> = emptyMap()
    private var unitsPerEm = 1000f
    private var ascent = 800f

    val isLoaded: Boolean get() = glyphs.isNotEmpty()

    /** Zeilenabstand als Vielfaches der Schriftgröße. */
    const val LINE_SPACING = 1.3f

    /** Strichstärke im Verhältnis zur Schriftgröße. */
    const val WEIGHT = 0.075f

    @Synchronized
    fun load(input: InputStream) {
        if (isLoaded) return
        val lines = input.bufferedReader(Charsets.UTF_8).readLines()
        val head = lines.first().split('|')
        unitsPerEm = head[1].toFloat()
        ascent = head[2].toFloat()
        val map = HashMap<Int, Glyph>(lines.size)
        for (line in lines.drop(1)) {
            if (line.isBlank()) continue
            val semi = line.indexOf(';')
            val (cp, adv) = line.substring(0, semi).split(' ')
            val body = line.substring(semi + 1)
            val polys = if (body.isEmpty()) emptyList() else body.split('|').map { poly ->
                val pts = poly.split(' ')
                FloatArray(pts.size * 2) { i ->
                    val xy = pts[i / 2].split(',')
                    xy[i % 2].toFloat()
                }
            }
            map[cp.toInt()] = Glyph(adv.toFloat(), polys)
        }
        glyphs = map
    }

    private fun glyph(cp: Int): Glyph? = glyphs[cp] ?: glyphs['?'.code]

    /** Breite einer Zeile in Einheiten bei Schriftgröße [size]. */
    fun lineWidth(line: String, size: Float): Float {
        var w = 0f
        line.codePoints().forEach { w += (glyph(it)?.advance ?: 0f) / unitsPerEm * size }
        return w
    }

    /** Breite und Höhe des Textes (mehrzeilig) in Einheiten. */
    fun measure(text: String, size: Float): Pair<Float, Float> {
        val lines = text.split('\n')
        val w = lines.maxOf { lineWidth(it, size) }
        return w to max(1, lines.size) * size * LINE_SPACING
    }

    /** Linienzüge des Textes im Textraum: Ursprung oben links, y nach unten. */
    fun layout(text: String, size: Float): List<FloatArray> {
        if (!isLoaded) return emptyList()
        val k = size / unitsPerEm
        val out = ArrayList<FloatArray>()
        text.split('\n').forEachIndexed { row, line ->
            val baseline = row * size * LINE_SPACING + ascent * k
            var x = 0f
            line.codePoints().forEach { cp ->
                val g = glyph(cp) ?: return@forEach
                for (p in g.polys) {
                    out += FloatArray(p.size) { i -> if (i % 2 == 0) x + p[i] * k else baseline - p[i] * k }
                }
                x += g.advance * k
            }
        }
        return out
    }
}
