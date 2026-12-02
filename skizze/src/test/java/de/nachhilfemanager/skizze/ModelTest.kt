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
import de.nachhilfemanager.skizze.model.HandwritingCleanup
import de.nachhilfemanager.skizze.model.StrokeFont
import de.nachhilfemanager.skizze.model.TextItem
import java.io.File
import kotlin.math.atan2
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
        assertEquals(1, o.size) // Linie und beide Spitzen in EINEM Strich (ein Objekt in Samsung Notes)
        val xs = (0 until o[0].size / 2).map { o[0][2 * it] }
        // Ausgefüllte Spitzen: der Strich reicht (mit halber Strichbreite) bis an beide Spitzen heran
        assertTrue("Spitze rechts: ${xs.max()}", xs.max() > 100f - 4f && xs.max() <= 100f)
        assertTrue("Spitze links: ${xs.min()}", xs.min() < 4f && xs.min() >= 0f)
        // Spitze proportional zur Strichstärke
        assertTrue(ItemRender.arrowLength(1f) < ItemRender.arrowLength(3f))
        assertEquals(3f, ItemRender.arrowLength(3f) / ItemRender.arrowLength(1.0f).coerceAtLeast(4.8f), 0.6f)
        val axes = ShapeItem(2, ShapeKind.AXES, pts(0f to 100f, 200f to 100f, 100f to 200f, 100f to 0f), -16777216, 1.5f)
        val a = ItemRender.outline(axes)
        assertEquals(2, a.size) // zwei Achsen, jeweils mit Teilstrichen und Pfeilspitze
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
        val hl = ItemRender.strokes(InkItem(2, PenType.TEXTMARKER, 0xFFFFE600.toInt(), 14f, xy)).single()
        assertEquals(RKind.MARKER, hl.kind)
        assertTrue("Textmarker durchsichtig", (hl.color ushr 24) in 40..140)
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

    @Test
    fun translucentFillIsMarkerAndOpaqueFillIsPen() {
        val poly = pts(0f to 0f, 100f to 0f, 100f to 60f, 0f to 60f)
        val translucent = ShapeItem(1, ShapeKind.POLYGON, poly, -16777216, 2f, ItemRender.withAlpha(0xFF0D4B9B.toInt(), 0.35f))
        val ts = ItemRender.strokes(translucent)
        assertTrue(ts.filter { it.exportOnly }.all { it.kind == RKind.MARKER })
        assertEquals(1, ItemRender.fills(translucent).size)
        // In der App: Fläche statt Füllbahnen, Umriss als Form markiert
        assertTrue(ts.filter { !it.exportOnly }.single().shape)
        val opaque = ShapeItem(2, ShapeKind.POLYGON, poly, -16777216, 2f, 0xFF0D4B9B.toInt())
        assertTrue(ItemRender.strokes(opaque).filter { it.exportOnly }.all { it.kind == RKind.PEN })
    }

    @Test
    fun arrowDrawnInOneStrokeIsRecognised() {
        // Schaft von links nach rechts, dann ein Flügel zurück nach links oben
        val shaft = (0..40).flatMap { listOf(100f + it * 6f, 300f + 0.8f * kotlin.math.sin(it.toFloat())) }
        val wing = (1..10).flatMap { listOf(340f - it * 2.2f, 300f - it * 1.6f) }
        val r = ShapeRecognizer.recognize((shaft + wing).toFloatArray())!!
        assertEquals(ShapeKind.LINE, r.kind)
        assertTrue(r.arrowEnd)
        assertEquals(340f, r.pts[2], 3f)
        // „V“ als nachträgliche Pfeilspitze
        val v = ShapeRecognizer.vee(pts(80f to 80f, 90f to 90f, 100f to 100f, 90f to 110f, 80f to 120f))!!
        assertEquals(100f, v.tipX, 1f); assertEquals(100f, v.tipY, 1f)
    }

    @Test
    fun cleanupStraightensSlantedLineAndKeepsShapes() {
        // drei „Wörter“ auf einer um ~8° ansteigenden Linie
        val items = (0 until 12).map { k ->
            val x0 = 50f + k * 25f
            val y0 = 300f - k * 25f * 0.14f
            InkItem(k.toLong(), PenType.STIFT, -16777216, 2f, FloatArray(20) { i -> if (i % 2 == 0) x0 + (i / 2) * 1.6f else y0 - 14f * kotlin.math.abs(kotlin.math.sin(i / 2 * 0.7f)) })
        }
        val out = HandwritingCleanup.straighten(items)
        assertEquals(items.size, out.size)
        val bottoms = out.values.sortedBy { ItemRender.boundsOf(it.points)[0] }.map { ItemRender.boundsOf(it.points)[3] }
        val spreadAfter = bottoms.max() - bottoms.min()
        val spreadBefore = items.map { ItemRender.boundsOf(it.points)[3] }.let { it.max() - it.min() }
        assertTrue("vorher $spreadBefore, nachher $spreadAfter", spreadAfter < spreadBefore * 0.35f)
    }

    @Test
    fun strokeFontLaysOutGermanTextAsStrokes() {
        File("src/main/assets/fonts/ems_readability.txt").inputStream().use { StrokeFont.load(it) }
        val polys = StrokeFont.layout("Größe ändern: 5 €", 20f)
        assertTrue(polys.size > 15)
        val (w, h) = StrokeFont.measure("Größe ändern: 5 €", 20f)
        assertTrue(w in 100f..260f); assertEquals(26f, h, 0.01f)
        val t = TextItem(1, "Hallo\nWelt", 20f, -16777216, 1.5f, de.nachhilfemanager.skizze.model.Affine.translate(100f, 50f))
        val strokes = ItemRender.strokes(t)
        val b = ItemRender.bounds(strokes)
        assertTrue(b[0] >= 98f && b[1] >= 48f && b[3] < 50f + 2 * 20f * StrokeFont.LINE_SPACING + 4f)
        // Drehen mit der Auswahl bleibt exakt (Matrix im Textobjekt)
        val r = t.transformed(de.nachhilfemanager.skizze.model.Affine.rotate(0.5f, 100f, 50f)) as TextItem
        assertEquals(0.5f, atan2(r.m.b, r.m.a), 1e-4f)
    }

    @Test
    fun documentRoundTripWithText() {
        val doc = SketchDocument(items = mutableListOf(TextItem(5, "ÄÖÜ ß", 18f, 0xFF112233.toInt(), 1.3f, de.nachhilfemanager.skizze.model.Affine.translate(3f, 4f))))
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        val back = SketchDocument.readFrom(ByteArrayInputStream(out.toByteArray())).items.single() as TextItem
        assertEquals("ÄÖÜ ß", back.text); assertEquals(4f, back.m.f, 0f); assertEquals(1.3f, back.weight, 0f)
    }

    @Test
    fun pagesRoundTripStyleChangeAndExportSplit() {
        val doc = SketchDocument(pageCount = 3)
        val h = doc.pageHeight.toFloat()
        doc.items += InkItem(doc.newId(), PenType.STIFT, 0xFF000000.toInt(), 2f, pts(100f to 100f, 300f to 120f))
        doc.items += InkItem(doc.newId(), PenType.STIFT, 0xFF000000.toInt(), 2f, pts(100f to doc.pageTop(2) + 50f, 300f to doc.pageTop(2) + 70f))
        assertEquals(3 * h + 2 * SketchDocument.PAGE_GAP, doc.sheetHeight, 0.01f)
        assertEquals(2, doc.pageOf(doc.items[1]))

        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        val back = SketchDocument.readFrom(ByteArrayInputStream(out.toByteArray()))
        assertEquals(3, back.pageCount)
        assertEquals(de.nachhilfemanager.skizze.model.PageStyle.PAGES, back.pageStyle)

        // Export: drei Seiten, die mittlere leer, Striche relativ zur Seite
        val pages = de.nachhilfemanager.skizze.export.NotesExport.toSdocxPages(doc)
        assertEquals(3, pages.size)
        assertTrue(pages[1].isEmpty())
        assertTrue(pages[2].all { s -> (0 until s.pointCount).all { s.y(it) in 40.0..80.0 } })

        // Endlos: Lücken fallen weg, das Element bleibt auf seiner Seite
        doc.changeStyle(de.nachhilfemanager.skizze.model.PageStyle.ENDLESS)
        assertEquals(0f, doc.gap)
        assertEquals(2 * h + 50f, doc.items[1].let { (it as InkItem).points[1] }, 0.01f)
        assertEquals(2, doc.pageOf(doc.items[1]))
    }

    @Test
    fun calligraphyWidthFollowsDirection() {
        // Entlang der 45°-Spitze schmal, quer dazu breit
        val along = ItemRender.calligraphyWidth(4f, 1f, -1f)
        val across = ItemRender.calligraphyWidth(4f, 1f, 1f)
        assertTrue("$along < $across", along < across * 0.4f)
        val wave = FloatArray(120) { i -> if (i % 2 == 0) 50f + i * 3f else 100f + 30f * sin(i * 0.1f) }
        val strokes = ItemRender.strokes(InkItem(1, PenType.KALLIGRAFIE, 0xFF000000.toInt(), 4f, wave))
        assertTrue(strokes.size > 1)
        assertTrue(strokes.all { it.kind == RKind.PEN })
    }
}
