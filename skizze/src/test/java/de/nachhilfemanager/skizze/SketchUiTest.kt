package de.nachhilfemanager.skizze

import android.content.Intent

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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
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
import de.nachhilfemanager.skizze.ui.COVER_COLORS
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

    /** Ordner mit gespeicherten Notizen, Objekten und Vorlagen – zwischen Tests leeren. */
    private val WIPE_DIRS = setOf("notizen", "objekte", "vorlagen")

    private fun wipe() {
        appUsed?.let { a ->
            a.getSharedPreferences("einstellungen", android.content.Context.MODE_PRIVATE).edit().clear().commit()
            a.filesDir.listFiles()?.filter { it.name.startsWith("aktuelle_skizze") || it.name in WIPE_DIRS }?.forEach { it.deleteRecursively() }
        }
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Robolectric gibt der Activity in späteren Tests teils den Datenordner des ersten Tests –
        // daher in allen Robolectric-Ordnern dieser Testklasse aufräumen.
        val dirs = File(System.getProperty("java.io.tmpdir")!!).listFiles { f -> f.name.startsWith("robolectric-SketchUiTest") }.orEmpty()
            .flatMap { it.walkTopDown().filter { f -> f.isDirectory && f.name == "files" }.toList() } + ctx.filesDir
        dirs.forEach { d -> d.listFiles()?.filter { it.name.startsWith("aktuelle_skizze") || it.name in WIPE_DIRS }?.forEach { it.deleteRecursively() } }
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
            if (vm.config.zoomLocked) vm.toggleZoomLock()
            if (vm.config.readMode) vm.toggleReadMode()
            vm.setAutoShape(false); vm.setGuides(false); vm.setAutoAlign(false); vm.setPadActive(false)
            vm.changeMarkShapes(false)
            vm.setHighlighterStraight(false); vm.cancelColorPick(); vm.changeToolbarBottom(false)
            vm.selectPageColor(SketchViewModel.PAPER_COLORS[0])
            vm.selectBackground(de.nachhilfemanager.skizze.model.PageBackground.GRID)
            vm.setRuler(de.nachhilfemanager.skizze.ui.RulerKind.NONE)
            if (vm.showPageBar) vm.togglePageBar()
            vm.closeLibrary()
            vm.clearPageSelection()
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
            scenario.step { vm.selectTool(Tool.SHAPES); vm.setShapeTool(ShapeTool.RECT); vm.setFill(0xFF1E5BD8.toInt(), 0.35f) }
            scenario.step { pen(view, (0..10).map { (80f + it * 20f) to (100f + it * 12f) }) }
            scenario.step { vm.setShapeTool(ShapeTool.ELLIPSE); vm.setFill(0xFFE53935.toInt(), 0.5f) }
            scenario.step { pen(view, (0..10).map { (380f + it * 25f) to (100f + it * 14f) }) }
            scenario.step { vm.setShapeTool(ShapeTool.TRIANGLE); vm.setFill(0xFFFDD835.toInt(), 1f) }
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
            // Stifte sind ein Untermenü: erst „Stiftart wählen“, dann in der Liste den Stift
            // Aktuellen Stift antippen → Untermenü mit allen Stiftarten
            compose.onNodeWithContentDescription("Stiftart wählen").performClick(); settle(6)
            compose.onNodeWithTag("menue_stiftarten").assertExists()
            compose.onRoot().captureRoboImage("build/screens/07b_stiftarten.png")
            compose.onNodeWithContentDescription("Bleistift").performClick(); settle(6)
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
            // Textmarker liegt automatisch ganz hinten
            assertEquals(PenType.TEXTMARKER, (vm.document.items[0] as InkItem).pen)
            assertNotNull((vm.document.items[2] as InkItem).pressures)

            // Bereichs-Radierer quer durch den ersten Strich → zwei Teile
            scenario.step { vm.selectTool(Tool.ERASER); vm.setEraserMode(EraserMode.AREA) }
            scenario.step { pen(view, (0..12).map { 350f to (240f + it * 10f) }) }
            val inks = vm.document.items.filterIsInstance<InkItem>().filter { it.pen == PenType.STIFT }
            assertEquals(2, inks.size)

            // Textmarker wird als durchsichtiger Samsung-Textmarker (Marker3) exportiert
            val strokes = NotesExport.toSdocxStrokes(vm.exportCopy())
            val hl = strokes.single { it.pen == de.nachhilfemanager.skizze.sdocx.SdocxPen.MARKER }
            assertTrue("durchsichtig", (hl.color ushr 24) in 40..140)
            assertEquals(vm.config.highlighterSize.toDouble(), hl.size, 0.01)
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
            compose.onNodeWithContentDescription("In Samsung Notes öffnen").performClick()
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
            scenario.step { vm.selectTool(Tool.SHAPES); vm.setShapeTool(ShapeTool.RECT); vm.setFill(0xFF2E7D32.toInt(), 0.35f) }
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

    /** Regressionstest: Rechteck-Auswahl führte zum Absturz (Lasso wurde vor dem Auswerten geleert). */
    @Test
    fun rectangleSelectionWorks() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, circle(200f, 200f, 50f), hold = true) }
            scenario.step { pen(view, wobblyLine(100f, 400f, 400f, 420f)) }
            scenario.step { vm.selectTool(Tool.SELECT); vm.setSelectMode(de.nachhilfemanager.skizze.ui.SelectMode.RECT) }
            // Rechteck um den Kreis aufziehen
            scenario.step { pen(view, listOf(120f to 120f, 200f to 200f, 290f to 290f)) }
            assertNotNull(vm.selection)
            assertEquals(1, vm.selection!!.count)
            // Rechteck um alles
            scenario.step { pen(view, listOf(60f to 60f, 300f to 300f, 460f to 470f)) }
            assertEquals(2, vm.selection!!.count)
            compose.onRoot().captureRoboImage("build/screens/13_rechteck_auswahl.png")
            // Stil: Farbe und Stärke der Auswahl ändern
            compose.onNodeWithContentDescription("Stil ändern").performClick(); settle()
            scenario.step { view.restyleSelection(5f) }
            assertTrue(vm.document.items.all { (it as? ShapeItem)?.strokeWidth == 5f || (it as? InkItem)?.size == 5f })
        }
    }

    @Test
    fun laserZoomLockAndReadModeDoNotChangeTheNote() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { vm.selectTool(Tool.LASER) }
            scenario.step { pen(view, wobblyLine(100f, 200f, 500f, 260f)) }
            assertEquals(0, vm.document.items.size)
            // Zoom-Sperre: Finger verschiebt die Seite nicht
            scenario.step { vm.selectTool(Tool.PEN); vm.toggleZoomLock() }
            val before = view.pageRect()
            scenario.step { view.fitToScreen() }
            scenario.step { pen(view, (0..10).map { (300f + it * 20f) to (500f + it * 30f) }, stylus = false) }
            assertEquals(before, view.pageRect())
            // Lesemodus: Stift zeichnet nichts
            scenario.step { vm.toggleZoomLock(); vm.toggleReadMode() }
            scenario.step { pen(view, wobblyLine(100f, 300f, 400f, 320f)) }
            assertEquals(0, vm.document.items.size)
            scenario.step { vm.toggleReadMode() }
            scenario.step { pen(view, wobblyLine(100f, 300f, 400f, 320f)) }
            assertEquals(1, vm.document.items.size)
        }
    }

    @Test
    fun veeAtLineEndBecomesArrowAndAutoShape() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, wobblyLine(100f, 300f, 400f, 302f), hold = true) }
            val line = vm.document.items.single() as ShapeItem
            val ex = line.pts[2]; val ey = line.pts[3]
            // „V“ an das rechte Ende zeichnen und halten → Pfeilspitze
            scenario.step { pen(view, listOf((ex - 26f) to (ey - 22f), (ex - 13f) to (ey - 11f), ex to ey, (ex - 13f) to (ey + 11f), (ex - 26f) to (ey + 22f)), hold = true) }
            assertEquals(1, vm.document.items.size)
            assertTrue((vm.document.items.single() as ShapeItem).arrowEnd)
            // Formen automatisch korrigieren: Kreis ohne Halten
            scenario.step { vm.setAutoShape(true) }
            scenario.step { pen(view, circle(300f, 600f, 70f)) }
            assertEquals(ShapeKind.ELLIPSE, (vm.document.items.last() as ShapeItem).kind)
            // kleine Handschrift bleibt Handschrift
            scenario.step { pen(view, circle(100f, 800f, 6f)) }
            assertTrue(vm.document.items.last() is InkItem)
        }
    }

    @Test
    fun writingPad() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, wobblyLine(100f, 200f, 300f, 210f)) }
            // Schreibfeld: Geschriebenes wird verkleinert an die Schreibposition übertragen
            scenario.step { vm.setPadActive(true) }
            settle()
            compose.onNodeWithTag("schreibfeld").assertExists()
            val padStroke = FloatArray(60) { i -> if (i % 2 == 0) 40f + i * 6f else 200f - 60f * kotlin.math.abs(kotlin.math.sin(i * 0.3f)) }
            scenario.step { view.commitPad(listOf(padStroke), listOf(FloatArray(30) { 0.6f }), 150f, 200f) }
            val added = vm.document.items.last() as InkItem
            val b = de.nachhilfemanager.skizze.model.ItemRender.boundsOf(added.points)
            assertEquals(view.padLineHeight * 60f / 150f, b[3] - b[1], 3f)
            compose.onRoot().captureRoboImage("build/screens/14_schreibfeld_text.png")
        }
    }

    @Test
    fun toolbarMenusLookLikeSamsungNotes() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, wobblyLine(100f, 200f, 400f, 215f)) }
            scenario.step { vm.selectTool(Tool.HIGHLIGHTER) }
            scenario.step { pen(view, wobblyLine(95f, 210f, 405f, 212f)) }
            scenario.step { vm.selectTool(Tool.SHAPES); vm.setShapeTool(ShapeTool.ELLIPSE); vm.setFill(0xFF0D4B9B.toInt(), 0.3f) }
            scenario.step { pen(view, (0..10).map { (140f + it * 20f) to (160f + it * 12f) }) }
            scenario.step { vm.selectTool(Tool.PEN) }
            compose.onRoot().captureRoboImage("build/screens/15_leiste.png")
            // Weitere Werkzeuge liegen hinter dem ⊕
            compose.onNodeWithTag("mehrWerkzeuge").performClick(); settle(6)
            compose.onNodeWithTag("menue_mehr_werkzeuge").assertExists()
            compose.onRoot().captureRoboImage("build/screens/16_mehr_werkzeuge.png")
            compose.onNodeWithContentDescription("Schrift-Assistent").performClick(); settle(6)
            compose.onNodeWithTag("menue_assistent").assertExists()
            compose.onRoot().captureRoboImage("build/screens/16_menue_assistent.png")
            compose.onNodeWithTag("mehrWerkzeuge").performClick(); settle(6)
            compose.onNodeWithTag("mehrWerkzeuge").performClick(); settle(6)
            // Lineal: Einstellungsleiste mit Wechsel und Sperre
            compose.onNodeWithContentDescription("Lineal").performClick(); settle(6)
            compose.onNodeWithTag("linealWechsel").assertExists()
            compose.onNodeWithContentDescription("Position sperren").performClick(); settle(4)
            assertTrue(vm.config.rulerLocked)
            compose.onNodeWithContentDescription("Geodreieck").performClick(); settle(4)
            assertEquals(de.nachhilfemanager.skizze.ui.RulerKind.SET_SQUARE, vm.config.ruler)
            compose.onRoot().captureRoboImage("build/screens/37_lineal_leiste.png")
            compose.onNodeWithContentDescription("Ausblenden").performClick(); settle(4)
            scenario.step { vm.setRulerLocked(false) }
            compose.onNodeWithContentDescription("Mehr").performClick(); settle()
            compose.onRoot().captureRoboImage("build/screens/17_menue_mehr.png")
        }
    }

    @Test
    fun pagesPipetteStraightHighlighterCalligraphyAndSettings() {
        val (scenario, view, vm) = launch()
        scenario.use {
            // Kalligrafie: Breite hängt von der Richtung ab
            scenario.step { vm.selectPenType(PenType.KALLIGRAFIE); vm.setPenColor(0xFFE00000.toInt()) }
            scenario.step { pen(view, (0..40).map { i -> (120f + i * 6f) to (160f + 40f * sin(i * 0.25f)) }) }
            val cal = vm.document.items.last() as InkItem
            assertEquals(PenType.KALLIGRAFIE, cal.pen)
            val widths = de.nachhilfemanager.skizze.model.ItemRender.strokes(cal).map { it.width }
            assertTrue("Kalligrafie ändert die Breite: $widths", widths.size > 1 && widths.max() > widths.min() * 1.5f)

            // Pipette: Farbe des roten Strichs übernehmen
            scenario.step { vm.selectPenType(PenType.STIFT); vm.setPenColor(0xFF000000.toInt()) }
            scenario.step { vm.startColorPick() }
            compose.onRoot().captureRoboImage("build/screens/18_pipette.png")
            scenario.step { pen(view, listOf(cal.points[0] to cal.points[1])) }
            assertEquals(0xFFE00000.toInt(), vm.config.penColor)
            assertTrue(!vm.config.pickColor)

            // Textmarker „Gerade Linien“
            scenario.step { vm.selectTool(Tool.HIGHLIGHTER); vm.setHighlighterStraight(true) }
            scenario.step { pen(view, wobblyLine(100f, 300f, 520f, 312f)) }
            val hl = vm.document.items.filterIsInstance<InkItem>().single { it.pen == PenType.TEXTMARKER }
            assertEquals(2, hl.pointCount)
            assertEquals(hl.points[1], hl.points[3], 0.01f)

            // Seiten: Vorlage, Papierfarbe, Seite hinzufügen
            scenario.step { vm.selectTool(Tool.PEN); vm.selectBackground(de.nachhilfemanager.skizze.model.PageBackground.CORNELL); vm.selectPageColor(SketchViewModel.PAPER_COLORS[1]) }
            compose.onNodeWithContentDescription("Seitenleiste").performClick(); settle(6)
            compose.onNodeWithTag("seitenleiste").assertExists()
            compose.onNodeWithContentDescription("Seitenvorlage").performClick(); settle(6)
            compose.onNodeWithTag("menue_seite").assertExists()
            compose.onRoot().captureRoboImage("build/screens/19_menue_seite.png")
            compose.onNodeWithContentDescription("+ Seite").performScrollTo().performClick(); settle()
            assertEquals(2, vm.pageCount)
            compose.onRoot().captureRoboImage("build/screens/20_zwei_seiten.png")
            scenario.step { vm.undo() }
            assertEquals(1, vm.pageCount)
            scenario.step { vm.redo() }
            assertEquals(2, vm.pageCount)

            // Endlos scrollen: keine Lücke, Seite wächst beim Weiterschreiben
            scenario.step { vm.changePageStyle(de.nachhilfemanager.skizze.model.PageStyle.ENDLESS) }
            assertEquals(0f, vm.document.gap)

            // Einstellungen über das Menü ⋮
            compose.onNodeWithContentDescription("Mehr").performClick(); settle()
            compose.onNodeWithText("Einstellungen").performClick(); settle(6)
            compose.onNodeWithTag("einstellungen").assertExists()
            compose.onRoot().captureRoboImage("build/screens/21_einstellungen.png")
            compose.onNodeWithContentDescription("Zurück").performClick(); settle(6)

            // Werkzeugleiste unten: Stift-Menü öffnet sich darüber
            scenario.step { vm.changePageStyle(de.nachhilfemanager.skizze.model.PageStyle.PAGES); vm.changeToolbarBottom(true) }
            settle()
            compose.onNodeWithTag("werkzeug_PEN").performClick(); settle(6)
            compose.onNodeWithTag("menue_stift").assertExists()
            compose.onRoot().captureRoboImage("build/screens/22_leiste_unten.png")
            scenario.step { vm.changeToolbarBottom(false) }
        }
    }

    private fun touch(action: Int, down: Long, pts: List<Pair<Float, Float>>, ids: List<Int>, actionIndex: Int = 0): MotionEvent {
        val props = Array(pts.size) { i -> MotionEvent.PointerProperties().apply { id = ids[i]; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(pts.size) { i -> MotionEvent.PointerCoords().apply { x = pts[i].first; y = pts[i].second; pressure = 0.5f; size = 0.1f } }
        val act = if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP) action or (actionIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT) else action
        return MotionEvent.obtain(down, SystemClock.uptimeMillis(), act, pts.size, props, coords, 0, 0, 1f, 1f, 0, 0, 0x1002, 0)
    }

    @Test
    fun pinchAndPanTogetherThenOneFingerKeepsMovingAndFlings() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { view.fitToScreen() }
            val r0 = view.pageRect()
            val cx = r0.centerX(); val cy = r0.centerY()
            val down = SystemClock.uptimeMillis()
            var a = (cx - 60f) to cy; var b = (cx + 60f) to cy
            scenario.step {
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, down, listOf(a), listOf(0)))
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_POINTER_DOWN, down, listOf(a, b), listOf(0, 1), 1))
                // Auseinanderziehen (Zoom) und gleichzeitig nach rechts schieben, ohne abzusetzen
                for (i in 1..12) {
                    a = (cx - 60f - i * 8f + i * 3f) to cy; b = (cx + 60f + i * 8f + i * 3f) to cy
                    view.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, down, listOf(a, b), listOf(0, 1)))
                }
            }
            val zoomed = view.pageRect()
            assertTrue("gezoomt: ${zoomed.width()} > ${r0.width()}", zoomed.width() > r0.width() * 1.3f)
            // Ein Finger hebt ab, der andere bewegt weiter – ohne neu aufzusetzen
            scenario.step {
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_POINTER_UP, down, listOf(a, b), listOf(0, 1), 0))
                var f = b
                for (i in 1..10) {
                    f = (b.first) to (b.second + i * 12f)
                    view.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, down, listOf(f), listOf(1)))
                }
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_UP, down, listOf(f), listOf(1)))
            }
            val moved = view.pageRect()
            assertTrue("Seite folgt dem einen Finger: ${moved.top} vs ${zoomed.top}", moved.top > zoomed.top + 40f)
        }
    }

    @Test
    fun fingerTapOutsideEndsSelection() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, wobblyLine(200f, 300f, 400f, 310f)) }
            scenario.step { vm.selectTool(Tool.SELECT) }
            scenario.step { view.selectAll() }
            assertNotNull(vm.selection)
            val (sx, sy) = view.pageToScreen(650f, 900f) // weit weg von der Auswahl
            val down = SystemClock.uptimeMillis()
            scenario.step {
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, down, listOf(sx to sy), listOf(0)))
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_UP, down, listOf(sx to sy), listOf(0)))
            }
            assertEquals(null, vm.selection)
        }
    }

    @Test
    fun eraseOnlyHighlighterKeepsInkAndMarkerStaysBehind() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, wobblyLine(100f, 300f, 600f, 300f)) }
            scenario.step { vm.selectTool(Tool.HIGHLIGHTER) }
            scenario.step { pen(view, wobblyLine(100f, 300f, 600f, 300f)) }
            assertEquals(PenType.TEXTMARKER, (vm.document.items[0] as InkItem).pen)
            assertEquals(PenType.STIFT, (vm.document.items[1] as InkItem).pen)
            scenario.step { vm.selectTool(Tool.ERASER); vm.setEraseHighlighterOnly(true) }
            scenario.step { pen(view, (0..30).map { (80f + it * 18f) to 300f }) }
            val left = vm.document.items.filterIsInstance<InkItem>()
            assertEquals(1, left.size)
            assertEquals(PenType.STIFT, left[0].pen)
            // Ohne den Schalter geht alles weg
            scenario.step { vm.setEraseHighlighterOnly(false) }
            scenario.step { pen(view, (0..30).map { (80f + it * 18f) to 300f }) }
            assertEquals(0, vm.document.items.size)
        }
    }

    @Test
    fun sizeZeroToHundredPresetsAndFixedColorsStick() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { vm.selectPenType(PenType.STIFT); vm.selectTool(Tool.PEN) }
            scenario.step { vm.setPercent(0) }
            assertEquals(SketchViewModel.sizeRangeFor(PenType.STIFT).start, vm.config.penSize, 0.001f)
            scenario.step { vm.setPercent(100) }
            assertEquals(SketchViewModel.sizeRangeFor(PenType.STIFT).endInclusive, vm.config.penSize, 0.001f)
            assertEquals(100, vm.currentPercent())
            // Stufe 2 festlegen: bleibt gespeichert und wird angewendet
            scenario.step { vm.setPreset(1, 40) }
            assertEquals(40, vm.percentOf(vm.sizePresets()[1]))
            assertEquals(vm.sizePresets()[1], vm.config.penSize, 0.001f)
            // Andere Stufen bleiben
            assertEquals(SketchViewModel.PEN_PRESETS[0], vm.sizePresets()[0], 0.001f)
            // Vier feste Farben: Platz 3 ändern, Reihenfolge der anderen bleibt
            val before = vm.slots()
            assertEquals(4, before.size)
            scenario.step { vm.setSlot(2, 0xFF8E24AA.toInt()) }
            val after = vm.slots()
            assertEquals(before[0], after[0]); assertEquals(before[1], after[1]); assertEquals(before[3], after[3])
            assertEquals(0xFF8E24AA.toInt(), after[2])
            assertEquals(0xFF8E24AA.toInt(), vm.config.penColor)
            // Eine andere Farbe wählen verschiebt die Plätze nicht
            scenario.step { vm.quickColor(before[0]) }
            assertEquals(after, vm.slots())
            scenario.step { vm.addCustomColor(0xFF123456.toInt()) }
            assertTrue(0xFF123456.toInt() in vm.customColors)
            // Leiste: Dropdown „Mehr Farben“ und Stärke-Menü
            compose.onNodeWithTag("farbMenue").performClick(); settle(6)
            compose.onNodeWithTag("menue_farben").assertExists()
            compose.onRoot().captureRoboImage("build/screens/23_farben.png")
            compose.onNodeWithTag("farbMenue").performClick(); settle(6)
            // Einstellungsleiste mit Stiftarten, Farben, Größe und Stufen
            compose.onNodeWithTag("menue_stift").assertExists()
            compose.onRoot().captureRoboImage("build/screens/24_einstellungsleiste.png")
        }
    }

    @Test
    fun customTemplateFromImageAndColorMenu() {
        val (scenario, view, vm) = launch()
        scenario.use {
            // Eine „Samsung-Vorlage“ als Bild: liniert mit rotem Rand
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val png = File(ctx.cacheDir, "vorlage_test.png")
            val bmp = android.graphics.Bitmap.createBitmap(720, 1018, android.graphics.Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(bmp).apply {
                drawColor(0xFFFFFDF5.toInt())
                val p = android.graphics.Paint().apply { color = 0xFF9DB4D6.toInt(); strokeWidth = 2f }
                var y = 80f; while (y < 1018f) { drawLine(0f, y, 720f, y, p); y += 30f }
                p.color = 0xFFE57373.toInt(); drawLine(70f, 0f, 70f, 1018f, p)
            }
            png.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            var ok = false
            scenario.onActivity { kotlinx.coroutines.runBlocking { ok = vm.importTemplate(android.net.Uri.fromFile(png)) } }
            settle(4)
            assertTrue("Vorlage importiert", ok)
            assertEquals(1, vm.customTemplates.size)
            assertNotNull(vm.customTemplate)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300)); settle(4)
            compose.onRoot().captureRoboImage("build/screens/25_eigene_vorlage.png")
            compose.onNodeWithContentDescription("Seitenleiste").performClick(); settle(6)
            compose.onNodeWithContentDescription("Seitenvorlage").performClick(); settle(6)
            compose.onRoot().captureRoboImage("build/screens/26_menue_seite_eigene.png")
            compose.onNodeWithContentDescription("Seitenvorlage").performClick(); settle(6)
            scenario.step { vm.togglePageBar() }
            // Eingebaute Vorlage wählen hebt die eigene auf
            scenario.step { vm.selectBackground(de.nachhilfemanager.skizze.model.PageBackground.LINES) }
            assertEquals(null, vm.customTemplate)
            // Farb-Menü: Spektrum-Reiter
            compose.onNodeWithTag("farbMenue").performClick(); settle(6)
            compose.onRoot().captureRoboImage("build/screens/27_farbmenue.png")
            compose.onNodeWithContentDescription("Spektrum").performClick(); settle(6)
            compose.onRoot().captureRoboImage("build/screens/28_farbmenue_spektrum.png")
            scenario.step { vm.deleteCustomTemplate(vm.customTemplates.single()) }
            assertEquals(0, vm.customTemplates.size)
        }
    }

    private fun hover(action: Int, x: Float, y: Float, button: Boolean): MotionEvent {
        val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_STYLUS })
        val coords = arrayOf(MotionEvent.PointerCoords().apply { this.x = x; this.y = y })
        val t = SystemClock.uptimeMillis()
        return MotionEvent.obtain(
            t, t, action, 1, props, coords, 0, if (button) MotionEvent.BUTTON_STYLUS_PRIMARY else 0, 1f, 1f, 0, 0, 0x4002, 0,
        )
    }

    @Test
    fun penButtonWhileHoveringOpensPenPopup() {
        val (scenario, view, vm) = launch()
        scenario.use {
            val (x, y) = view.pageToScreen(360f, 600f)
            scenario.step {
                view.dispatchGenericMotionEvent(hover(MotionEvent.ACTION_HOVER_ENTER, x, y, false))
                view.dispatchGenericMotionEvent(hover(MotionEvent.ACTION_HOVER_MOVE, x, y, true))
                view.dispatchGenericMotionEvent(hover(MotionEvent.ACTION_HOVER_MOVE, x + 1f, y, false))
            }
            settle(6)
            compose.onNodeWithTag("stiftPopup").assertExists()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1500)); settle(10)
            compose.onRoot().captureRoboImage("build/screens/29_stift_popup.png")
            compose.onNodeWithContentDescription("Stift Bleistift").performClick(); settle(6)
            assertEquals(PenType.BLEISTIFT, vm.config.penType)
            compose.onNodeWithTag("stiftPopup").assertDoesNotExist()
            // Abgeschaltet: kein Pop-up
            scenario.step { vm.setPenPopup(false) }
            scenario.step {
                view.dispatchGenericMotionEvent(hover(MotionEvent.ACTION_HOVER_MOVE, x, y, true))
                view.dispatchGenericMotionEvent(hover(MotionEvent.ACTION_HOVER_MOVE, x, y, false))
            }
            settle(6)
            compose.onNodeWithTag("stiftPopup").assertDoesNotExist()
            scenario.step { vm.setPenPopup(true) }
        }
    }

    @Test
    fun rulerSnapsStrokesAndRotatesWithTwoFingers() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { vm.setRuler(de.nachhilfemanager.skizze.ui.RulerKind.RULER) }
            val r = view.ruler
            assertEquals(0f, r.angle, 0.001f)
            // Wackeliger Strich knapp über der oberen Kante → liegt genau auf einer Geraden an der Kante
            val edgeY = r.cy - de.nachhilfemanager.skizze.ui.Ruler.RULER_W / 2
            scenario.step { pen(view, wobblyLine(r.cx - 200f, edgeY - 6f, r.cx + 200f, edgeY - 2f)) }
            val ink = vm.document.items.single() as InkItem
            val ys = (0 until ink.pointCount).map { ink.y(it) }
            assertTrue("gerade an der Kante: ${ys.min()}..${ys.max()}", ys.max() - ys.min() < 0.05f)
            assertTrue("außen an der Kante", ys.first() < edgeY && ys.first() > edgeY - 3f)
            // Zwei Finger auf dem Lineal drehen es (ca. 28° → rastet bei 30° ein)
            val (ax, ay) = view.pageToScreen(r.cx - 100f, r.cy)
            val (bx, by) = view.pageToScreen(r.cx + 100f, r.cy)
            val mx = (ax + bx) / 2; val my = (ay + by) / 2; val half = (bx - ax) / 2
            val down = SystemClock.uptimeMillis()
            scenario.step {
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, down, listOf(ax to ay), listOf(0)))
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_POINTER_DOWN, down, listOf(ax to ay, bx to by), listOf(0, 1), 1))
                for (k in 1..14) {
                    val a = Math.toRadians(2.0 * k)
                    val c = cos(a).toFloat(); val sn = sin(a).toFloat()
                    view.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, down, listOf((mx - half * c) to (my - half * sn), (mx + half * c) to (my + half * sn)), listOf(0, 1)))
                }
            }
            assertEquals(30, r.degrees())
            scenario.step { vm.setRuler(de.nachhilfemanager.skizze.ui.RulerKind.SET_SQUARE) }
            compose.onRoot().captureRoboImage("build/screens/30_geodreieck.png")
            scenario.step { vm.setRuler(de.nachhilfemanager.skizze.ui.RulerKind.RULER) }
            compose.onRoot().captureRoboImage("build/screens/31_lineal.png")
            scenario.step { vm.setRuler(de.nachhilfemanager.skizze.ui.RulerKind.NONE) }
        }
    }

    @Test
    fun objectLibrarySavesAndInsertsAgain() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { pen(view, circle(300f, 300f, 60f)) }
            scenario.step { pen(view, wobblyLine(240f, 400f, 360f, 405f)) }
            scenario.step { vm.selectTool(Tool.SELECT) }
            scenario.step { view.selectAll() }
            compose.onNodeWithContentDescription("Als Objekt speichern").performScrollTo().performClick(); settle(4)
            compose.onNodeWithText("Speichern").performClick(); settle(6)
            assertEquals(1, vm.objects.size)
            assertEquals("Objekt 1", vm.objects.single().name)
            // Seite leeren, Objekt aus der Leiste wieder einfügen
            scenario.step { vm.clear() }
            assertEquals(0, vm.document.items.size)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300)); settle(4)
            compose.onNodeWithTag("objekte").performClick(); settle(6)
            compose.onNodeWithTag("menue_objekte").assertExists()
            compose.onRoot().captureRoboImage("build/screens/32_objekte.png")
            compose.onNodeWithContentDescription("Objekt Objekt 1").performClick(); settle(6)
            assertEquals(2, vm.document.items.size)
            assertEquals(2, vm.selection?.count)
            // In die Mitte des sichtbaren Ausschnitts eingefügt
            val b = de.nachhilfemanager.skizze.model.ItemRender.bounds(vm.document.items.flatMap { de.nachhilfemanager.skizze.model.ItemRender.strokes(it) })
            assertTrue("eingefügt auf der Seite", b[0] >= 0f && b[2] <= 720f)
            compose.onRoot().captureRoboImage("build/screens/33_objekt_eingefuegt.png")
            // Umbenennen und löschen
            scenario.step { vm.renameObject(vm.objects.single().id, "Atom") }
            assertEquals("Atom", vm.objects.single().name)
            scenario.step { vm.deleteObject(vm.objects.single().id) }
            assertEquals(0, vm.objects.size)
        }
    }

    @Test
    fun stickyNoteWithTextAndHandwritingMovesTogether() {
        val (scenario, view, vm) = launch()
        scenario.use {
            compose.onNodeWithTag("notizzettel").performClick(); settle(6)
            compose.onNodeWithTag("zettelText").performTextInput("Elektronegativität: F > O > N")
            compose.onNodeWithText("Fertig").performClick(); settle(6)
            val note = vm.document.items.single() as de.nachhilfemanager.skizze.model.StickyItem
            assertEquals("Elektronegativität: F > O > N", note.text)
            // Mit dem Stift auf den Zettel schreiben
            val c = note.corners()
            scenario.step { vm.selectTool(Tool.PEN) }
            scenario.step { pen(view, wobblyLine(c[0] + 30f, c[1] + 150f, c[0] + 170f, c[1] + 155f)) }
            assertEquals(2, vm.document.items.size)
            compose.onRoot().captureRoboImage("build/screens/34_notizzettel.png")
            // Zettel antippen (Auswahl): die Handschrift darauf gehört dazu
            scenario.step { vm.selectTool(Tool.SELECT) }
            scenario.step { pen(view, listOf((c[0] + 180f) to (c[1] + 20f))) }
            assertEquals(2, vm.selection?.count)
            assertNotNull(vm.selection?.stickyId)
            // Export: Zettel (Fläche, Rahmen, Text) und Handschrift kommen als Striche an
            val strokes = NotesExport.toSdocxStrokes(vm.exportCopy())
            assertTrue("Zettel + Text + Handschrift: ${strokes.size}", strokes.size > 20)
            // Speichern/Laden
            val out = java.io.ByteArrayOutputStream(); vm.exportCopy().writeTo(out)
            val back = de.nachhilfemanager.skizze.model.SketchDocument.readFrom(ByteArrayInputStream(out.toByteArray()))
            assertEquals(note.text, (back.items[0] as de.nachhilfemanager.skizze.model.StickyItem).text)
        }
    }

    @Test
    fun pageDoesNotJumpWhenCanvasSizeChanges() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { vm.addPage() }
            // Mit dem Finger ein Stück nach unten scrollen (Seite wandert nach oben)
            val down = SystemClock.uptimeMillis()
            val x = view.width / 2f; val y0 = view.height * 0.8f
            scenario.step {
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_DOWN, down, listOf(x to y0), listOf(0)))
                for (k in 1..10) view.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, down, listOf(x to (y0 - k * 40f)), listOf(0)))
                // langsam loslassen (kein Nachlauf)
                for (k in 1..5) view.dispatchTouchEvent(touch(MotionEvent.ACTION_MOVE, down, listOf(x to (y0 - 400f)), listOf(0)))
                view.dispatchTouchEvent(touch(MotionEvent.ACTION_UP, down, listOf(x to (y0 - 400f)), listOf(0)))
            }
            val before = view.pageRect()
            assertTrue("gescrollt", before.top < 0f)
            // Zeichenfläche wird kleiner (Tastatur, Systemleisten) und wieder größer: Seite bleibt stehen
            scenario.step { view.layout(view.left, view.top, view.right, view.bottom - 300) }
            assertEquals(before.top, view.pageRect().top, 1f)
            assertEquals(before.width(), view.pageRect().width(), 1f)
            scenario.step { view.layout(view.left, view.top, view.right, view.bottom + 300) }
            assertEquals(before.top, view.pageRect().top, 1f)
            // Füller: fließende Breite ohne Sprünge zwischen Nachbarpunkten
            scenario.step { vm.selectPenType(PenType.FUELLER) }
            scenario.step { pen(view, (0..60).map { i -> (150f + i * 6f) to (300f + 30f * sin(i * 0.15f)) }) }
            val ink = vm.document.items.last() as InkItem
            val w = de.nachhilfemanager.skizze.model.ItemRender.widthProfile(ink)!!
            val maxStep = (1 until w.size).maxOf { kotlin.math.abs(w[it] - w[it - 1]) }
            assertTrue("Breite ändert sich fließend: $maxStep", maxStep < 0.05f * ink.size)
            compose.onRoot().captureRoboImage("build/screens/35_fueller_glatt.png")
        }
    }

    @Test
    fun pageSidebarTemplatePerPageMoveAndDelete() {
        val (scenario, view, vm) = launch()
        scenario.use {
            scenario.step { vm.clearPageSelection(); vm.selectBackground(de.nachhilfemanager.skizze.model.PageBackground.GRID) }
            scenario.step { vm.addPage(); vm.addPage() }
            assertEquals(3, vm.pageCount)
            // Etwas auf Seite 1 schreiben
            scenario.step { pen(view, wobblyLine(100f, 200f, 400f, 210f)) }
            compose.onNodeWithContentDescription("Seitenleiste").performClick(); settle(6)
            compose.onNodeWithTag("seitenleiste").assertExists()
            // Seite 2 wählen und nur ihr „Liniert“ geben
            compose.onNodeWithContentDescription("Seite 2").performClick(); settle(6)
            assertEquals(setOf(1), vm.selectedPages)
            scenario.step { vm.selectBackground(de.nachhilfemanager.skizze.model.PageBackground.LINES) }
            assertEquals(de.nachhilfemanager.skizze.model.PageBackground.GRID, vm.document.templateOf(0).background)
            assertEquals(de.nachhilfemanager.skizze.model.PageBackground.LINES, vm.document.templateOf(1).background)
            assertEquals(de.nachhilfemanager.skizze.model.PageBackground.GRID, vm.document.templateOf(2).background)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600)); settle(6)
            compose.onRoot().captureRoboImage("build/screens/36_seitenleiste.png")
            // Seite 1 (mit der Linie) nach unten schieben → Linie liegt jetzt auf Seite 2, Vorlagen wandern mit
            compose.onNodeWithContentDescription("Seite 1").performClick(); settle(4)
            compose.onNodeWithContentDescription("Seite nach unten").performClick(); settle(4)
            assertEquals(1, vm.document.pageOf(vm.document.items.single()))
            assertEquals(de.nachhilfemanager.skizze.model.PageBackground.LINES, vm.document.templateOf(0).background)
            assertEquals(de.nachhilfemanager.skizze.model.PageBackground.GRID, vm.document.templateOf(1).background)
            // Seite 2 (mit der Linie) löschen → Rückfrage
            compose.onNodeWithContentDescription("Seite löschen").performClick(); settle(4)
            compose.onNodeWithText("Löschen").performClick(); settle(4)
            assertEquals(2, vm.pageCount)
            assertEquals(0, vm.document.items.size)
            scenario.step { vm.undo() }
            assertEquals(3, vm.pageCount)
            assertEquals(1, vm.document.items.size)
            // Speichern/Laden behält die Vorlage je Seite
            val out = java.io.ByteArrayOutputStream(); vm.exportCopy().writeTo(out)
            val back = de.nachhilfemanager.skizze.model.SketchDocument.readFrom(ByteArrayInputStream(out.toByteArray()))
            assertEquals(de.nachhilfemanager.skizze.model.PageBackground.LINES, back.templateOf(0).background)
            assertEquals(de.nachhilfemanager.skizze.model.PageBackground.GRID, back.templateOf(1).background)
            scenario.step { vm.togglePageBar() }
        }
    }

    @Test
    fun notesFoldersCoversAndSwitching() {
        val (scenario, view, vm) = launch()
        scenario.use {
            // In der ersten Notiz schreiben
            scenario.step { pen(view, wobblyLine(100f, 200f, 400f, 210f)) }
            val first = vm.currentNoteId
            // Zur Startseite, Ordner anlegen, neue Notiz darin
            compose.onNodeWithTag("zurNotizliste").performClick(); settle(6)
            compose.onNodeWithTag("startseite").assertExists()
            val chemie = vm.createFolder("Chemie", COVER_COLORS[1])
            scenario.step { vm.selectLibraryFolder(chemie.id) }
            compose.onNodeWithContentDescription("Neue Notiz").performClick(); settle(6)
            val second = vm.currentNoteId
            assertTrue(second != first)
            assertEquals(chemie.id, vm.currentNote?.folderId)
            assertEquals(0, vm.document.items.size)
            scenario.step { pen(view, circle(300f, 400f, 50f)) }
            scenario.step { vm.renameNote(second, "Redoxreaktionen"); vm.setCover(second, COVER_COLORS[1], 1) }
            // Zurück zur ersten Notiz: ihr Inhalt ist wieder da
            scenario.step { vm.openLibrary(); vm.selectLibraryFolder(null) }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400)); settle(6)
            compose.onRoot().captureRoboImage("build/screens/38_startseite.png")
            compose.onNodeWithContentDescription("Notiz Redoxreaktionen").assertExists()
            scenario.step { vm.openNote(first) }
            assertEquals(1, vm.document.items.size)
            assertTrue(vm.document.items.single() is InkItem)
            // und wieder zur zweiten
            scenario.step { vm.openNote(second) }
            assertEquals(1, vm.document.items.size)
            assertEquals("Redoxreaktionen", vm.currentNote?.title)
            // Ordner löschen: Notiz bleibt (ohne Ordner)
            scenario.step { vm.deleteFolder(chemie.id) }
            assertEquals(null, vm.currentNote?.folderId)
            // Notiz löschen
            scenario.step { vm.deleteNote(second) }
            assertEquals(first, vm.currentNoteId)
            assertEquals(1, vm.notes.size)
            scenario.step { vm.closeLibrary() }
        }
    }

    /** „Öffnen mit“ und „Teilen“ von außen: die Datei muss als neue Notiz ankommen (auch bei laufender App). */
    @Test
    fun openWithAndShareImportSdocx() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        fun sample(name: String, x: Float): File {
            val doc = de.nachhilfemanager.skizze.model.SketchDocument()
            doc.items += InkItem(1, PenType.STIFT, 0xFF1E5BD8.toInt(), 2f, floatArrayOf(x, 100f, x + 200f, 140f, x + 300f, 300f))
            return File(ctx.cacheDir, name).apply { writeBytes(NotesExport.buildSdocx(doc, name)) }
        }
        // 1) Kaltstart über „Öffnen mit“
        val view = Intent(Intent.ACTION_VIEW).setClass(ctx, MainActivity::class.java)
            .setDataAndType(android.net.Uri.fromFile(sample("Physik.sdocx", 50f)), "application/octet-stream")
        ActivityScenario.launch<MainActivity>(view).use { scenario ->
            lateinit var vm: SketchViewModel
            scenario.onActivity { vm = ViewModelProvider(it)[SketchViewModel::class.java] }
            repeat(10) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); settle(1) }
            assertEquals("Physik", vm.currentNote?.title)
            assertEquals(1, vm.document.items.size)
            assertTrue(!vm.showLibrary)
            // 2) App läuft schon: „Teilen“ an Skizzenblock
            val send = Intent(Intent.ACTION_SEND).setClass(ctx, MainActivity::class.java).setType("application/sdocx")
                .putExtra(Intent.EXTRA_STREAM, android.net.Uri.fromFile(sample("Chemie.sdocx", 80f)))
            scenario.onActivity { act -> act.javaClass.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(act, send) }
            repeat(10) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); settle(1) }
            assertEquals("Chemie", vm.currentNote?.title)
            assertEquals(1, vm.document.items.size)
            compose.onRoot().captureRoboImage("build/screens/45_geteilt_importiert.png")
            // 3) Teilen ohne Datei: Hinweis-Dialog statt stillem Nichts
            val empty = Intent(Intent.ACTION_SEND).setClass(ctx, MainActivity::class.java).setType("application/sdocx")
            scenario.onActivity { act -> act.javaClass.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(act, empty) }
            settle(6)
            compose.onNodeWithTag("importFehler").assertExists()
            compose.onRoot().captureRoboImage("build/screens/46_import_fehler.png")
            compose.onNodeWithText("OK").performClick(); settle(3)
            compose.onNodeWithTag("importFehler").assertDoesNotExist()
        }
    }

    /** Samsung-Notes-Datei importieren (Rundlauf) und einzelne Seiten weitergeben. */
    @Test
    fun importSdocxAndSendSinglePages() {
        val (scenario, view, vm) = launch()
        scenario.use {
            // Zwei Seiten beschreiben
            scenario.step { pen(view, wobblyLine(100f, 200f, 400f, 210f)) }
            scenario.step { vm.addPageAfter(0) }
            val top1 = vm.document.pageTop(1)
            scenario.step { pen(view, circle(300f, top1 + 300f, 60f)) }
            assertEquals(2, vm.document.items.size)
            // Nur Seite 2: eine Seite, Kreis rutscht nach oben
            val only2 = vm.pagesCopy(setOf(1))
            assertEquals(1, only2.pageCount)
            assertEquals(1, only2.items.size)
            assertEquals(0, only2.pageOf(only2.items.single()))
            assertTrue(vm.pagesEmpty(emptySet()))
            // In der Seitenleiste erscheint nach Antippen die Weitergabe
            scenario.step { vm.togglePageBar() }
            compose.onNodeWithContentDescription("Seite 2").performClick(); settle(6)
            compose.onNodeWithContentDescription("Seite an Samsung Notes").assertExists()
            compose.onNodeWithContentDescription("Als Bild kopieren").assertExists()
            compose.onRoot().captureRoboImage("build/screens/42_seiten_weitergeben.png")
            scenario.step { vm.togglePageBar(); vm.clearPageSelection() }

            // Export der ganzen Notiz wieder einlesen → neue Notiz mit denselben Strichen
            val bytes = NotesExport.buildSdocx(vm.exportCopy(), "Rundlauf")
            val file = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "Rundlauf.sdocx").apply { writeBytes(bytes) }
            val before = vm.currentNoteId
            var message = ""
            scenario.onActivity { kotlinx.coroutines.runBlocking { message = vm.importSdocx(android.net.Uri.fromFile(file)) } }
            settle(6)
            assertTrue(message, message.contains("importiert"))
            assertTrue(vm.currentNoteId != before)
            assertEquals("Rundlauf", vm.currentNote?.title)
            assertEquals(2, vm.document.pageCount)
            assertTrue(vm.document.items.all { it is InkItem })
            assertEquals(setOf(0, 1), vm.document.items.map { vm.document.pageOf(it) }.toSet())
            compose.onRoot().captureRoboImage("build/screens/43_import.png")
            // Startseite zeigt den Import-Knopf
            scenario.step { vm.openLibrary() }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400)); settle(6)
            compose.onNodeWithContentDescription("Samsung-Notes-Datei öffnen").assertExists()
            compose.onRoot().captureRoboImage("build/screens/44_startseite_import.png")
            compose.onNodeWithContentDescription("Samsung-Notes-Datei öffnen").performClick(); settle(4)
            compose.onNodeWithTag("importDateiWaehlen").assertExists()
            compose.onRoot().captureRoboImage("build/screens/44b_import_hinweis.png")
            compose.onNodeWithText("Abbrechen").performClick(); settle(3)
            // Kaputte Datei: freundliche Meldung, keine neue Notiz
            val count = vm.notes.size
            val bad = File(file.parentFile, "kaputt.sdocx").apply { writeBytes("nichts".toByteArray()) }
            scenario.onActivity { kotlinx.coroutines.runBlocking { message = vm.importSdocx(android.net.Uri.fromFile(bad)) } }
            assertTrue(message, message.startsWith("Datei konnte nicht geöffnet werden"))
            assertEquals(count, vm.notes.size)
            scenario.step { vm.closeLibrary() }
        }
    }

    /** Zwei Testnotizen für das Tablet: normale Striche und mit „Samsung-Form“-Markierung (experimentell). */
    @Test
    fun writeSampleNotes() {
        if (!de.nachhilfemanager.skizze.model.StrokeFont.isLoaded) {
            File("src/main/assets/fonts/ems_readability.txt").inputStream().use { de.nachhilfemanager.skizze.model.StrokeFont.load(it) }
        }
        val A = de.nachhilfemanager.skizze.model.Affine
        val doc = de.nachhilfemanager.skizze.model.SketchDocument()
        fun id() = doc.newId()
        val wave = FloatArray(160) { i -> if (i % 2 == 0) 60f + i * 1.6f else 120f + 12f * sin(i * 0.12f) }
        doc.items += InkItem(id(), PenType.STIFT, 0xFF000000.toInt(), 2f, wave)
        doc.items += InkItem(id(), PenType.FUELLER, 0xFF0D4B9B.toInt(), 3f, wave.mapIndexed { i, v -> if (i % 2 == 1) v + 40f else v }.toFloatArray(), FloatArray(80) { 0.2f + 0.8f * it / 79f })
        doc.items += InkItem(id(), PenType.BLEISTIFT, 0xFF545454.toInt(), 2.5f, wave.mapIndexed { i, v -> if (i % 2 == 1) v + 80f else v }.toFloatArray())
        doc.items += InkItem(id(), PenType.TEXTMARKER, de.nachhilfemanager.skizze.model.ItemRender.withAlpha(0xFFFFE600.toInt(), 0.4f), 16f, floatArrayOf(50f, 120f, 320f, 120f))
        doc.items += de.nachhilfemanager.skizze.model.TextItem(id(), "Text unter\ndurchsichtiger Füllung", 18f, 0xFF000000.toInt(), 1.35f, A.translate(395f, 110f))
        doc.items += ShapeItem(id(), ShapeKind.POLYGON, floatArrayOf(380f, 80f, 640f, 80f, 640f, 220f, 380f, 220f), 0xFF000000.toInt(), 2f, de.nachhilfemanager.skizze.model.ItemRender.withAlpha(0xFF0D4B9B.toInt(), 0.3f))
        doc.items += ShapeItem(id(), ShapeKind.ELLIPSE, floatArrayOf(200f, 400f, 300f, 400f, 200f, 460f), 0xFFE00000.toInt(), 2.5f, de.nachhilfemanager.skizze.model.ItemRender.withAlpha(0xFFE00000.toInt(), 0.25f))
        doc.items += ShapeItem(id(), ShapeKind.POLYGON, floatArrayOf(420f, 500f, 520f, 330f, 620f, 500f), 0xFF077D55.toInt(), 2f, 0xFF077D55.toInt())
        doc.items += ShapeItem(id(), ShapeKind.LINE, floatArrayOf(80f, 600f, 600f, 600f), 0xFF000000.toInt(), 2f, arrowEnd = true)
        doc.items += ShapeItem(id(), ShapeKind.LINE, floatArrayOf(80f, 650f, 600f, 650f), 0xFF0D4B9B.toInt(), 2f, arrowStart = true, arrowEnd = true)
        doc.items += ShapeItem(id(), ShapeKind.CURVE, floatArrayOf(80f, 800f, 220f, 700f, 360f, 820f, 600f, 720f), 0xFFE00000.toInt(), 2.5f, arrowEnd = true)
        doc.items += ShapeItem(id(), ShapeKind.AXES, floatArrayOf(60f, 930f, 360f, 930f, 210f, 1000f, 210f, 840f), 0xFF000000.toInt(), 1.5f)
        doc.items += de.nachhilfemanager.skizze.model.TextItem(id(), "Skizzenblock – Größe, Maß, 5 €", 20f, 0xFF000000.toInt(), 1.5f, A.translate(400f, 880f))
        File("build/screens").mkdirs()
        val plain = NotesExport.buildSdocx(doc, "Test – Striche")
        val marked = NotesExport.buildSdocx(doc, "Test – Formobjekte", markShapes = true)
        File("build/screens/Test-Striche.sdocx").writeBytes(plain)
        File("build/screens/Test-Formobjekte.sdocx").writeBytes(marked)
        listOf(plain, marked).forEach { bytes ->
            val names = mutableListOf<String>()
            ZipInputStream(ByteArrayInputStream(bytes)).use { z -> while (true) names += (z.nextEntry ?: break).name }
            assertEquals(6, names.size)
        }
        NotesExport.renderItems(doc.items)?.let { bmp -> File("build/screens/Test-Vorschau.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
