package de.nachhilfemanager.skizze

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import de.nachhilfemanager.skizze.export.NotesExport
import de.nachhilfemanager.skizze.model.InkItem
import de.nachhilfemanager.skizze.model.PenType
import de.nachhilfemanager.skizze.model.ShapeItem
import de.nachhilfemanager.skizze.model.ShapeKind
import de.nachhilfemanager.skizze.ui.EraserMode
import de.nachhilfemanager.skizze.ui.ShapeTool
import de.nachhilfemanager.skizze.ui.SketchView
import de.nachhilfemanager.skizze.ui.Tool
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.File
import java.time.Duration
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Bedienabläufe mit simuliertem S Pen: Zeichnen und halten (gerade Linie, Kreis, Kurve), Kontrollpunkte ziehen,
 * Formen mit Füllung und Pfeilen, Auswahl verschieben/löschen, Bereichs-Radierer, Export. Bildschirmfotos landen in
 * skizze/build/screens/.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-xhdpi")
class SketchUiTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Before
    fun reset() = wipe()

    /** Das Sichern beim Schließen läuft im Hintergrund – erst danach aufräumen. */
    @After
    fun cleanUp() {
        // ausstehendes Speichern (onStop → Hauptthread → IO) erst ausführen, dann aufräumen
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(500)
        shadowOf(Looper.getMainLooper()).idle()
        wipe()
    }

    /** Die Application, die die Activity tatsächlich benutzt (Robolectric kann hier eine ältere liefern). */
    private var appUsed: android.content.Context? = null

    private fun wipe() {
        appUsed?.let { a ->
            a.getSharedPreferences("einstellungen", android.content.Context.MODE_PRIVATE).edit().clear().commit()
            a.filesDir.listFiles()?.filter { it.name.startsWith("aktuelle_skizze") }?.forEach { it.delete() }
        }
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Robolectric gibt der Activity in späteren Tests teils den Datenordner des ersten Tests –
        // daher in allen Robolectric-Ordnern dieser Testklasse aufräumen.
        val dirs = File(System.getProperty("java.io.tmpdir")!!).listFiles { f -> f.name.startsWith("robolectric-SketchUiTest") }.orEmpty()
            .flatMap { it.walkTopDown().filter { f -> f.isDirectory && f.name == "files" }.toList() } + ctx.filesDir
        dirs.forEach { d -> d.listFiles()?.filter { it.name.startsWith("aktuelle_skizze") }?.forEach { it.delete() } }
        ctx.getSharedPreferences("einstellungen", android.content.Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun settle(times: Int = 3) = repeat(times) {
        Thread.sleep(120)
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
    }

    private fun findSketch(v: View): SketchView? = when (v) {
        is SketchView -> v
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { findSketch(v.getChildAt(it)) }
        else -> null
    }

    private fun event(action: Int, x: Float, y: Float, stylus: Boolean, button: Boolean, down: Long, pressure: Float = 0.7f): MotionEvent {
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = if (stylus) MotionEvent.TOOL_TYPE_STYLUS else MotionEvent.TOOL_TYPE_FINGER
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply { this.x = x; this.y = y; this.pressure = pressure; size = 0.1f })
        return MotionEvent.obtain(
            down, SystemClock.uptimeMillis(), action, 1, props, coords, 0,
            if (button) MotionEvent.BUTTON_STYLUS_PRIMARY else 0, 1f, 1f, 0, 0, 0x1002, 0,
        )
    }

    /** Ein Strich in Seitenkoordinaten. [hold]: am Ende 0,7 s ruhig halten („Zeichnen und halten“). */
    private fun pen(
        view: SketchView,
        page: List<Pair<Float, Float>>,
        stylus: Boolean = true,
        button: Boolean = false,
        hold: Boolean = false,
        afterHold: List<Pair<Float, Float>> = emptyList(),
    ) {
        val pts = page.map { (x, y) -> view.pageToScreen(x, y) }
        val down = SystemClock.uptimeMillis()
        view.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second, stylus, button, down))
        pts.drop(1).forEachIndexed { i, (x, y) ->
            view.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, x, y, stylus, button, down, pressure = 0.3f + 0.6f * i / pts.size))
        }
        var last = pts.last()
        if (hold) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700))
            afterHold.map { (x, y) -> view.pageToScreen(x, y) }.forEach { (x, y) ->
                view.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, x, y, stylus, button, down)); last = x to y
            }
        }
        view.dispatchTouchEvent(event(MotionEvent.ACTION_UP, last.first, last.second, stylus, button, down))
    }

    private fun wobblyLine(x0: Float, y0: Float, x1: Float, y1: Float) = (0..40).map { i ->
        val t = i / 40f
        (x0 + (x1 - x0) * t + 1.2f * sin(i * 1.7f)) to (y0 + (y1 - y0) * t + 1.5f * cos(i * 2.3f))
    }

    private fun circle(cx: Float, cy: Float, r: Float, wobble: Float = 2f) = (0..80).map { i ->
        val a = i / 80.0 * 2 * Math.PI
        (cx + (r + wobble * sin(i * 0.9).toFloat()) * cos(a).toFloat()) to (cy + (r + wobble * cos(i * 1.3).toFloat()) * sin(a).toFloat())
    }

    private fun parabola(x0: Float, y0: Float) = (0..60).map { i ->
        val t = (i - 30) / 30f
        (x0 + i * 4f) to (y0 + 110f * t * t + 1.2f * sin(i * 1.1f))
    }

    private fun rectPath(l: Float, t: Float, r: Float, b: Float) =
        listOf(l to t, r to t, r to b, l to b, l to t + 2f).let { corners ->
            corners.zipWithNext().flatMap { (a, c) -> (0 until 15).map { k -> (a.first + (c.first - a.first) * k / 15f + 0.8f * sin(k * 2f)) to (a.second + (c.second - a.second) * k / 15f) } } + corners.last()
        }

    private fun launch(): Triple<ActivityScenario<MainActivity>, SketchView, SketchViewModel> {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        settle()
        lateinit var view: SketchView
        lateinit var vm: SketchViewModel
        scenario.onActivity {
            view = findSketch(it.window.decorView)!!
            vm = ViewModelProvider(it)[SketchViewModel::class.java]
            appUsed = it.application
            // Robolectric behält Einstellungen teils über Tests hinweg – Werkzeuge auf Standard setzen
            vm.selectPenType(PenType.STIFT)
            vm.setPenColor(0xFF000000.toInt())
            vm.setEraserMode(EraserMode.STROKE)
            vm.setFill(0)
            vm.selectTool(Tool.PEN)
        }
        settle(1)
        return Triple(scenario, view, vm)
    }

    private fun ActivityScenario<MainActivity>.step(block: () -> Unit) { onActivity { block() }; settle(1) }

    @Test
    fun drawAndHoldMakesStraightLineWithDraggablePoints() {
        val (scenario, view, vm) = launch()
        scenario.use {
            compose.onRoot().captureRoboImage("build/screens/01_leer.png")
            // wackelige Linie + Halten → gerade Linie
            scenario.step { pen(view, wobblyLine(100f, 200f, 500f, 207f), hold = true) }
            val line = vm.document.items.single() as ShapeItem
            assertEquals(ShapeKind.LINE, line.kind)
            // fast waagerecht → rastet bei 0° ein
            assertEquals(line.pts[1], line.pts[3], 0.01f)
            // Endpunkt ziehen (Kontrollpunkt) mit dem Stift
            scenario.step { pen(view, listOf(line.pts[2] to line.pts[3], 450f to 300f, 420f to 340f)) }
            val moved = vm.document.items.single() as ShapeItem
            assertEquals(420f, moved.pts[2], 0.5f); assertEquals(340f, moved.pts[3], 0.5f)
            assertEquals(1, vm.document.items.size)
            compose.onRoot().captureRoboImage("build/screens/02_linie_bearbeitet.png")
        }
    }

    @Test
    fun holdRecognisesCircleRectangleAndEditableCurve() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, circle(200f, 250f, 80f), hold = true) }
            scenario.step { pen(view, rectPath(380f, 170f, 620f, 330f), hold = true) }
            scenario.step { pen(view, parabola(110f, 480f), hold = true) }
            val items = vm.document.items
            assertEquals(3, items.size)
            val circle = items[0] as ShapeItem
            assertEquals(ShapeKind.ELLIPSE, circle.kind)
            assertEquals(200f, circle.pts[0], 6f); assertEquals(250f, circle.pts[1], 6f)
            val rect = items[1] as ShapeItem
            assertEquals(ShapeKind.POLYGON, rect.kind)
            assertEquals(4, rect.pts.size / 2)
            val curve = items[2] as ShapeItem
            assertEquals(ShapeKind.CURVE, curve.kind)
            val n = curve.pts.size / 2
            assertTrue("Kurve mit Kontrollpunkten: $n", n in 3..10)
            compose.onRoot().captureRoboImage("build/screens/03_formen_erkannt.png")

            // „Graph“ verändern: mittleren Kontrollpunkt nach oben ziehen
            val mid = n / 2
            val mx = curve.pts[2 * mid]; val my = curve.pts[2 * mid + 1]
            scenario.step { pen(view, listOf(mx to my, mx to my - 60f, mx to my - 120f)) }
            val edited = vm.document.items[2] as ShapeItem
            assertEquals(my - 120f, edited.pts[2 * mid + 1], 0.5f)
            compose.onRoot().captureRoboImage("build/screens/04_graph_veraendert.png")

            // Rückgängig stellt die Kurve wieder her
            compose.onNodeWithContentDescription("Rückgängig").performClick(); settle()
            assertEquals(my, (vm.document.items[2] as ShapeItem).pts[2 * mid + 1], 0.01f)
        }
    }

    @Test
    fun shapesToolWithFillArrowsAndAxes() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { vm.selectTool(Tool.SHAPES); vm.setShapeTool(ShapeTool.RECT); vm.setFill(0xFF1E5BD8.toInt(), 2) }
            scenario.step { pen(view, (0..10).map { (80f + it * 20f) to (100f + it * 12f) }) }
            scenario.step { vm.setShapeTool(ShapeTool.ELLIPSE); vm.setFill(0xFFE53935.toInt(), 1) }
            scenario.step { pen(view, (0..10).map { (380f + it * 25f) to (100f + it * 14f) }) }
            scenario.step { vm.setShapeTool(ShapeTool.TRIANGLE); vm.setFill(0xFFFDD835.toInt(), 0) }
            scenario.step { pen(view, (0..10).map { (100f + it * 18f) to (300f + it * 15f) }) }
            scenario.step { vm.setShapeTool(ShapeTool.ARROW); vm.setShapeColor(0xFFE53935.toInt()); vm.setShapeWidth(3f) }
            scenario.step { pen(view, (0..10).map { (360f + it * 25f) to (330f + it * 8f) }) }
            scenario.step { vm.setShapeTool(ShapeTool.DOUBLE_ARROW); vm.setShapeColor(0xFF000000.toInt()); vm.setShapeWidth(2f) }
            scenario.step { pen(view, (0..10).map { (360f + it * 25f) to (440f) }) }
            scenario.step { vm.setShapeTool(ShapeTool.AXES); vm.setShapeWidth(1.5f) }
            scenario.step { pen(view, (0..10).map { (90f + it * 30f) to (540f + it * 30f) }) }
            scenario.step { vm.selectTool(Tool.PEN); vm.setPenColor(0xFF1E5BD8.toInt()) }
            // Funktionsgraph ins Koordinatensystem freihand + halten → bearbeitbare Kurve
            scenario.step { pen(view, (0..50).map { i -> (110f + i * 5.2f) to (820f - 0.11f * (i * 5.2f - 130f) * (i * 5.2f - 130f) * 0.25f) }, hold = true) }

            val items = vm.document.items
            assertEquals(7, items.size)
            val rect = items[0] as ShapeItem
            assertTrue(rect.hasFill)
            val arrow = items[3] as ShapeItem
            assertTrue(arrow.arrowEnd && !arrow.arrowStart)
            val dbl = items[4] as ShapeItem
            assertTrue(dbl.arrowEnd && dbl.arrowStart)
            assertEquals(ShapeKind.AXES, (items[5] as ShapeItem).kind)
            assertEquals(ShapeKind.CURVE, (items[6] as ShapeItem).kind)
            compose.onRoot().captureRoboImage("build/screens/05_formen_werkzeug.png")

            // Export: alles wird zu Samsung-Notes-Strichen, gültige Datei
            val strokes = NotesExport.toSdocxStrokes(vm.exportCopy())
            assertTrue("Füllungen und Umrisse als Striche: ${strokes.size}", strokes.size >= 10)
            val bytes = NotesExport.buildSdocx(vm.exportCopy(), "Formen")
            val names = mutableListOf<String>()
            ZipInputStream(ByteArrayInputStream(bytes)).use { z -> while (true) names += (z.nextEntry ?: break).name }
            assertEquals(6, names.size)
            File("build/screens").mkdirs()
            File("build/screens/Formen.sdocx").writeBytes(bytes)
        }
    }

    @Test
    fun selectionMovesDeletesAndPanelsOpen() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, circle(200f, 200f, 60f), hold = true) }
            scenario.step { pen(view, wobblyLine(100f, 400f, 400f, 420f)) }
            assertEquals(2, vm.document.items.size)
            val before = (vm.document.items[0] as ShapeItem).pts.copyOf()

            // Auswahl-Werkzeug: Lasso um den Kreis
            compose.onNodeWithTag("werkzeug_SELECT").performClick(); settle()
            scenario.step { pen(view, circle(200f, 200f, 110f, wobble = 0f)) }
            compose.onNodeWithTag("auswahlleiste").assertExists()
            compose.onRoot().captureRoboImage("build/screens/06_auswahl.png")

            // Verschieben (in der Auswahl ziehen)
            scenario.step { pen(view, listOf(200f to 200f, 240f to 230f, 300f to 260f)) }
            val after = (vm.document.items[0] as ShapeItem).pts
            assertEquals(before[0] + 100f, after[0], 0.5f); assertEquals(before[1] + 60f, after[1], 0.5f)

            // Löschen über die Aktionsleiste, dann Rückgängig
            compose.onNodeWithContentDescription("Löschen").performClick(); settle()
            assertEquals(1, vm.document.items.size)
            compose.onNodeWithContentDescription("Rückgängig").performClick(); settle()
            assertEquals(2, vm.document.items.size)

            // Menüs: Werkzeug nochmals antippen öffnet die Einstellungen (wie Samsung Notes)
            compose.onNodeWithTag("werkzeug_PEN").performClick(); settle()
            compose.onNodeWithTag("werkzeug_PEN").performClick(); settle()
            compose.onNodeWithTag("menue_stift").assertExists()
            compose.onRoot().captureRoboImage("build/screens/07_menue_stift.png")
            compose.onNodeWithContentDescription("Bleistift").performClick(); settle()
            assertEquals(PenType.BLEISTIFT, vm.config.penType)

            compose.onNodeWithTag("werkzeug_SHAPES").performClick(); settle()
            compose.onNodeWithTag("werkzeug_SHAPES").performClick(); settle()
            compose.onNodeWithTag("menue_formen").assertExists()
            compose.onRoot().captureRoboImage("build/screens/08_menue_formen.png")
            compose.onNodeWithContentDescription("Pfeil").performClick(); settle()
            assertEquals(ShapeTool.ARROW, vm.config.shapeTool)

            compose.onNodeWithTag("werkzeug_ERASER").performClick(); settle()
            compose.onNodeWithTag("werkzeug_ERASER").performClick(); settle()
            compose.onNodeWithTag("menue_radierer").assertExists()
            compose.onRoot().captureRoboImage("build/screens/09_menue_radierer.png")
        }
    }

    @Test
    fun areaEraserSplitsStrokesAndHighlighterExportsFirst() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, wobblyLine(100f, 300f, 600f, 300f).map { (x, y) -> x to y + 25f * sin(x / 30f) }) }
            scenario.step { vm.selectTool(Tool.HIGHLIGHTER) }
            scenario.step { pen(view, wobblyLine(100f, 500f, 600f, 500f)) }
            scenario.step { vm.selectTool(Tool.PEN); vm.selectPenType(PenType.FUELLER) }
            scenario.step { pen(view, wobblyLine(100f, 600f, 600f, 640f).map { (x, y) -> x to y + 20f * sin(x / 40f) }) }
            assertEquals(3, vm.document.items.size)
            assertEquals(PenType.TEXTMARKER, (vm.document.items[1] as InkItem).pen)
            assertNotNull((vm.document.items[2] as InkItem).pressures)

            // Bereichs-Radierer quer durch den ersten Strich → zwei Teile
            scenario.step { vm.selectTool(Tool.ERASER); vm.setEraserMode(EraserMode.AREA) }
            scenario.step { pen(view, (0..12).map { 350f to (240f + it * 10f) }) }
            val inks = vm.document.items.filterIsInstance<InkItem>().filter { it.pen == PenType.STIFT }
            assertEquals(2, inks.size)

            // Textmarker liegt beim Export zuerst (unter der Schrift)
            val strokes = NotesExport.toSdocxStrokes(vm.exportCopy())
            val hl = strokes.indexOfFirst { abs(it.size - vm.config.highlighterSize) < 0.01 }
            assertEquals(0, hl)
            compose.onRoot().captureRoboImage("build/screens/10_radierer_marker_fueller.png")
        }
    }

    @Test
    fun drawingSurvivesRestart() {
        val (scenario, view, _) = launch()
        scenario.use {
            scenario.step { pen(view, circle(200f, 200f, 50f), hold = true) }
            scenario.step { pen(view, wobblyLine(100f, 400f, 300f, 450f)) }
            // automatisches Speichern (400 ms Verzögerung) ablaufen lassen
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
            Thread.sleep(400); settle()
        }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(400)
        val (scenario2, _, vm2) = launch()
        scenario2.use {
            assertEquals(2, vm2.document.items.size)
            assertTrue(vm2.document.items[0] is ShapeItem)
        }
    }

    @Test
    fun exportWithoutSamsungNotesShowsFallback() {
        val (scenario, view, _) = launch()
        scenario.use {
            scenario.step { pen(view, wobblyLine(100f, 200f, 400f, 260f)) }
            compose.onNodeWithTag("inNotesOeffnen").performClick()
            settle(6)
            compose.onNodeWithText("Samsung Notes ließ sich nicht direkt öffnen").assertExists()
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-xhdpi")
    fun darkTablet() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, circle(200f, 220f, 70f), hold = true) }
            scenario.step { vm.selectTool(Tool.SHAPES); vm.setShapeTool(ShapeTool.RECT); vm.setFill(0xFF2E7D32.toInt(), 2) }
            scenario.step { pen(view, (0..10).map { (360f + it * 22f) to (150f + it * 15f) }) }
            compose.onRoot().captureRoboImage("build/screens/11_dunkel.png")
        }
    }

    @Test
    @Config(qualifiers = "w393dp-h852dp-port-xxhdpi")
    fun phone() {
        val (scenario, view, _) = launch()
        scenario.use {
            scenario.step { pen(view, circle(250f, 250f, 90f), hold = true) }
            scenario.step { pen(view, parabola(150f, 500f), hold = true) }
            compose.onRoot().captureRoboImage("build/screens/12_smartphone.png")
        }
    }

    @Test
    fun recognisedShapesAreClean() {
        val (scenario, view, vm) = launch()
        scenario.use {
            // Dreieck
            val tri = listOf(150f to 400f, 300f to 150f, 450f to 400f, 152f to 398f)
            val path = tri.zipWithNext().flatMap { (a, b) -> (0 until 20).map { k -> (a.first + (b.first - a.first) * k / 20f) to (a.second + (b.second - a.second) * k / 20f + 1.1f * sin(k * 1.9f)) } }
            scenario.step { pen(view, path, hold = true) }
            val t = vm.document.items.single() as ShapeItem
            assertEquals(ShapeKind.POLYGON, t.kind)
            assertEquals(3, t.pts.size / 2)
            // nach dem Halten weiterziehen verlängert eine Linie
            scenario.step { pen(view, wobblyLine(100f, 600f, 300f, 602f), hold = true, afterHold = listOf(400f to 603f, 500f to 604f)) }
            val l = vm.document.items[1] as ShapeItem
            assertEquals(ShapeKind.LINE, l.kind)
            assertTrue(hypot(l.pts[2] - 500f, l.pts[3] - 600f) < 6f)
        }
    }
}
