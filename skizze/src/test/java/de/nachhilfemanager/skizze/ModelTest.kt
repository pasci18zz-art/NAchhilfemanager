package de.nachhilfemanager.skizze

import de.nachhilfemanager.skizze.model.Affine
import de.nachhilfemanager.skizze.model.InkItem
import de.nachhilfemanager.skizze.model.ItemRender
import de.nachhilfemanager.skizze.model.PageFormat
import de.nachhilfemanager.skizze.model.PenType
import de.nachhilfemanager.skizze.model.RKind
import de.nachhilfemanager.skizze.model.ShapeItem
import de.nachhilfemanager.skizze.model.ShapeKind
import de.nachhilfemanager.skizze.model.ShapeRecognizer
import de.nachhilfemanager.skizze.model.SketchDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Geometrie ohne Android: Formerkennung, Kurven, Füllung, Kontrollpunkte, Dateiformat. */
class ModelTest {

    private fun pts(vararg p: Pair<Float, Float>) = FloatArray(p.size * 2) { if (it % 2 == 0) p[it / 2].first else p[it / 2].second }

    private fun circlePts(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 90, wobble: Float = 1.5f) =
        FloatArray((n + 1) * 2) {
            val i = it / 2
            val a = i.toDouble() / n * 2 * PI
            if (it % 2 == 0) cx + (rx + wobble * sin(i * 0.7).toFloat()) * cos(a).toFloat()
            else cy + (ry + wobble * cos(i * 1.1).toFloat()) * sin(a).toFloat()
        }

    private fun polyPath(corners: List<Pair<Float, Float>>, perSide: Int = 20): FloatArray {
        val out = ArrayList<Float>()
        for (k in corners.indices) {
            val a = corners[k]; val b = corners[(k + 1) % corners.size]
            for (j in 0 until perSide) {
                val t = j / perSide.toFloat()
                out += a.first + (b.first - a.first) * t + 0.7f * sin(j * 1.7f)
                out += a.second + (b.second - a.second) * t + 0.7f * cos(j * 2.1f)
            }
        }
        out += corners[0].first + 1f; out += corners[0].second + 1f
        return out.toFloatArray()
    }

    @Test
    fun recognisesStraightLineAndSnapsAngle() {
        val xy = FloatArray(80) { if (it % 2 == 0) 100f + it * 5f else 200f + 2f * sin(it.toFloat()) + it * 0.02f }
        val r = ShapeRecognizer.recognize(xy)!!
        assertEquals(ShapeKind.LINE, r.kind)
        assertEquals(r.pts[1], r.pts[3], 0.01f) // waagerecht eingerastet
    }

    @Test
    fun recognisesCircleAndEllipse() {
        val c = ShapeRecognizer.recognize(circlePts(300f, 300f, 100f, 100f))!!
        assertEquals(ShapeKind.ELLIPSE, c.kind)
        assertEquals(300f, c.pts[0], 3f); assertEquals(300f, c.pts[1], 3f)
        assertEquals(100f, hypot(c.pts[2] - c.pts[0], c.pts[3] - c.pts[1]), 6f)
        val e = ShapeRecognizer.recognize(circlePts(300f, 300f, 160f, 70f))!!
        assertEquals(ShapeKind.ELLIPSE, e.kind)
        // achsparallel eingerastet, große Halbachse waagerecht
        assertEquals(e.pts[1], e.pts[3], 0.01f)
        assertEquals(160f, e.pts[2] - e.pts[0], 10f)
    }

    @Test
    fun recognisesRectangleAndTriangle() {
        val rect = ShapeRecognizer.recognize(polyPath(listOf(100f to 100f, 400f to 100f, 400f to 300f, 100f to 300f)))!!
        assertEquals(ShapeKind.POLYGON, rect.kind)
        assertEquals(4, rect.pts.size / 2)
        val b = ItemRender.boundsOf(rect.pts)
        assertEquals(100f, b[0], 4f); assertEquals(400f, b[2], 4f); assertEquals(100f, b[1], 4f); assertEquals(300f, b[3], 4f)
        // exakt rechtwinklig/achsparallel
        assertEquals(rect.pts[1], rect.pts[3], 0.01f)
        val tri = ShapeRecognizer.recognize(polyPath(listOf(100f to 400f, 250f to 120f, 400f to 400f)))!!
        assertEquals(ShapeKind.POLYGON, tri.kind)
        assertEquals(3, tri.pts.size / 2)
    }

    @Test
    fun openCurveBecomesEditableCurveThroughStroke() {
        val xy = FloatArray(122) { i ->
            val k = i / 2
            val x = 100f + k * 6f
            if (i % 2 == 0) x else 500f - 0.004f * (x - 280f) * (x - 280f) * 3f
        }
        val r = ShapeRecognizer.recognize(xy)!!
        assertEquals(ShapeKind.CURVE, r.kind)
        assertTrue(r.pts.size / 2 in 3..10)
        // Die geglättete Kurve folgt dem Strich
        val spline = ItemRender.catmullRom(r.pts)
        for (k in 0 until xy.size / 2 step 5) {
            assertTrue(ItemRender.polylineDistance(spline, xy[2 * k], xy[2 * k + 1]) < 8f)
        }
    }

    @Test
    fun catmullRomPassesThroughControlPoints() {
        val c = pts(0f to 0f, 50f to 80f, 120f to 20f, 200f to 100f)
        val s = ItemRender.catmullRom(c)
        for (i in 0 until 4) assertTrue(ItemRender.polylineDistance(s, c[2 * i], c[2 * i + 1]) < 0.01f)
    }

    @Test
    fun serpentineFillCoversShapeAndStaysInside() {
        val rect = ShapeItem(1, ShapeKind.POLYGON, pts(100f to 100f, 300f to 100f, 300f to 220f, 100f to 220f), -16777216, 2f, 0xFF88AAFF.toInt())
        val ell = ShapeItem(2, ShapeKind.ELLIPSE, pts(400f to 400f, 500f to 400f, 400f to 460f), -16777216, 2f, 0xFF88AAFF.toInt())
        for (s in listOf(rect, ell)) {
            val strokes = ItemRender.strokes(s)
            val fill = strokes.filter { it.color == s.fillColor }
            val poly = ItemRender.fillPolygon(s)!!
            val w = fill.first().width
            // wenige, lange Striche (Schlangenlinie)
            assertTrue("Striche: ${fill.size}", fill.size <= 4)
            val b = ItemRender.boundsOf(poly)
            var y = b[1] + w
            while (y < b[3] - w) {
                var x = b[0] + w
                while (x < b[2] - w) {
                    if (ItemRender.pointInPolygon(poly, x, y)) {
                        assertTrue("Lücke bei $x,$y", fill.any { ItemRender.polylineDistance(it.pts, x, y) <= w / 2 + 0.01f })
                    }
                    x += 3f
                }
                y += 3f
            }
            // Füllung bleibt innerhalb der Form
            for (f in fill) for (i in 0 until f.pts.size / 2) {
                assertTrue(ItemRender.pointInPolygon(poly, f.pts[2 * i], f.pts[2 * i + 1]) || distToPoly(poly, f.pts[2 * i], f.pts[2 * i + 1]) < 0.6f)
            }
        }
    }

    private fun distToPoly(poly: FloatArray, x: Float, y: Float) = ItemRender.polylineDistance(poly + floatArrayOf(poly[0], poly[1]), x, y)

    @Test
    fun arrowsAndAxesAreSingleStrokes() {
        val arrow = ShapeItem(1, ShapeKind.LINE, pts(0f to 0f, 100f to 0f), -16777216, 2f, arrowEnd = true, arrowStart = true)
        val o = ItemRender.outline(arrow)
        assertEquals(3, o.size) // Linie + zwei Spitzen
        val tip = o[1]
        assertEquals(100f, tip[2], 0.01f); assertEquals(0f, tip[3], 0.01f)
        val axes = ShapeItem(2, ShapeKind.AXES, pts(0f to 100f, 200f to 100f, 100f to 200f, 100f to 0f), -16777216, 1.5f)
        val a = ItemRender.outline(axes)
        assertEquals(4, a.size) // zwei Achsen (mit Teilstrichen) + zwei Pfeilspitzen
        assertTrue(a[0].size > 8)
    }

    @Test
    fun ellipseHandlesAndAffineTransform() {
        val e = ShapeItem(1, ShapeKind.ELLIPSE, pts(100f to 100f, 160f to 100f, 100f to 130f), -16777216, 2f)
        val h = ItemRender.handles(e)
        assertEquals(8, h.size)
        val wider = ItemRender.moveHandle(e, 2, 20f, 100f) // linker Griff → a = 180
        assertEquals(180f, wider.pts[2], 0.01f)
        // gedreht + verzerrt bleibt die Ellipse exakt (konjugierte Halbmesser)
        val m = Affine.rotate(0.6f, 100f, 100f)
        val t = e.transformed(m)
        val before = ItemRender.ellipse(e.pts)
        val after = ItemRender.ellipse(t.pts)
        val mapped = m.apply(before)
        for (i in 0 until after.size / 2 step 7) assertEquals(mapped[2 * i], after[2 * i], 0.01f)
    }

    @Test
    fun fuellerSplitsIntoPiecesByPressure() {
        val n = 60
        val xy = FloatArray(n * 2) { if (it % 2 == 0) it * 2f else 100f }
        val pr = FloatArray(n) { it / (n - 1f) }
        val pieces = ItemRender.strokes(InkItem(1, PenType.FUELLER, -16777216, 4f, xy, pr))
        assertTrue(pieces.size > 3)
        assertTrue(pieces.first().width < pieces.last().width)
        // lückenlos: Endpunkt = Startpunkt des nächsten Stücks
        for (i in 0 until pieces.size - 1) {
            val a = pieces[i].pts; val b = pieces[i + 1].pts
            assertEquals(a[a.size - 2], b[0], 0f)
        }
        assertEquals(RKind.HIGHLIGHT, ItemRender.strokes(InkItem(2, PenType.TEXTMARKER, 0xFFFFE600.toInt(), 14f, xy)).single().kind)
    }

    @Test
    fun documentRoundTripAndVersion1() {
        val doc = SketchDocument(
            PageFormat.LANDSCAPE,
            mutableListOf(
                InkItem(1, PenType.FUELLER, 0xFF123456.toInt(), 3f, pts(1f to 2f, 3f to 4f), floatArrayOf(0.2f, 0.9f)),
                ShapeItem(2, ShapeKind.CURVE, pts(0f to 0f, 5f to 5f, 10f to 0f), -16777216, 2f, 0, false, true),
                ShapeItem(3, ShapeKind.POLYGON, pts(0f to 0f, 5f to 0f, 5f to 5f), -1, 1f, 0xFFAABBCC.toInt()),
            ),
        )
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        val back = SketchDocument.readFrom(ByteArrayInputStream(out.toByteArray()))
        assertEquals(PageFormat.LANDSCAPE, back.format)
        assertEquals(3, back.items.size)
        assertEquals(0.9f, (back.items[0] as InkItem).pressures!![1], 0f)
        assertTrue((back.items[1] as ShapeItem).arrowEnd)
        assertEquals(0xFFAABBCC.toInt(), (back.items[2] as ShapeItem).fillColor)
        assertEquals(4L, back.newId())

        // Version 1 (erste App-Version): nur Stiftstriche
        val v1 = ByteArrayOutputStream()
        DataOutputStream(v1).use { d ->
            d.writeInt(0x534B5A31); d.writeInt(1); d.writeByte(0); d.writeInt(1)
            d.writeLong(7); d.writeInt(-16777216); d.writeFloat(2f); d.writeInt(2)
            floatArrayOf(1f, 1f, 9f, 9f).forEach { d.writeFloat(it) }
        }
        val old = SketchDocument.readFrom(ByteArrayInputStream(v1.toByteArray()))
        assertEquals(PenType.STIFT, (old.items.single() as InkItem).pen)
    }
}
