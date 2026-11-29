package de.nachhilfemanager.skizze

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import de.nachhilfemanager.skizze.export.NotesExport
import de.nachhilfemanager.skizze.ui.SketchView
import de.nachhilfemanager.skizze.ui.Tool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bedienablauf mit simuliertem S Pen: schreiben, Finger verschiebt nur, Seitentaste radiert,
 * Rückgängig, Export als Samsung-Notes-Datei. Bildschirmfotos landen in skizze/build/screens/.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-xhdpi")
class SketchUiTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    /** Jeder Test beginnt mit leerer Skizze und Standardeinstellungen. */
    @Before
    fun reset() = wipe()

    /** Das Sichern beim Schließen läuft im Hintergrund – erst danach aufräumen. */
    @After
    fun cleanUp() {
        Thread.sleep(500)
        wipe()
    }

    private fun wipe() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Robolectric gibt der Activity in späteren Tests teils den Datenordner des ersten Tests –
        // daher in allen Robolectric-Ordnern dieser Testklasse aufräumen.
        val dirs = File(System.getProperty("java.io.tmpdir")!!).listFiles { f -> f.name.startsWith("robolectric-SketchUiTest") }.orEmpty()
            .flatMap { it.walkTopDown().filter { f -> f.isDirectory && f.name == "files" }.toList() } + ctx.filesDir
        dirs.forEach { d -> d.listFiles()?.filter { it.name.startsWith("aktuelle_skizze") }?.forEach { it.delete() } }
        ctx.getSharedPreferences("einstellungen", android.content.Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun settle(times: Int = 3) = repeat(times) {
        Thread.sleep(150)
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
    }

    private fun findSketch(v: View): SketchView? = when (v) {
        is SketchView -> v
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { findSketch(v.getChildAt(it)) }
        else -> null
    }

    private fun event(action: Int, x: Float, y: Float, stylus: Boolean, button: Boolean, down: Long): MotionEvent {
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = if (stylus) MotionEvent.TOOL_TYPE_STYLUS else MotionEvent.TOOL_TYPE_FINGER
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 0.7f; size = 0.1f })
        return MotionEvent.obtain(
            down, SystemClock.uptimeMillis(), action, 1, props, coords, 0,
            if (button) MotionEvent.BUTTON_STYLUS_PRIMARY else 0, 1f, 1f, 0, 0, 0x1002, 0,
        )
    }

    /** Ein Strich in Seitenkoordinaten (Einheiten), umgerechnet in Bildschirmpunkte. */
    private fun penStroke(view: SketchView, page: List<Pair<Float, Float>>, stylus: Boolean = true, button: Boolean = false) {
        val pts = page.map { (x, y) -> view.pageToScreen(x, y) }
        val down = SystemClock.uptimeMillis()
        view.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second, stylus, button, down))
        pts.drop(1).forEach { (x, y) -> view.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, x, y, stylus, button, down)) }
        view.dispatchTouchEvent(event(MotionEvent.ACTION_UP, pts.last().first, pts.last().second, stylus, button, down))
    }

    /** Handschrift-ähnliche Schleifen („llll“) ab (x0, y0). */
    private fun loops(x0: Float, y0: Float, count: Int, h: Float = 34f): List<Pair<Float, Float>> =
        (0..count * 24).map { i ->
            val t = i / 24f * 2 * Math.PI.toFloat()
            (x0 + i * 1.15f + 9f * sin(t)) to (y0 - h / 2 + h / 2 * cos(t))
        }

    private fun circle(cx: Float, cy: Float, r: Float) = (0..72).map { i ->
        val a = i / 72.0 * 2 * Math.PI
        (cx + r * cos(a).toFloat()) to (cy + r * sin(a).toFloat())
    }

    /** Schreibt eine Beispielseite. Zwischen den Schritten aktualisiert sich die Oberfläche (wie bei echter Bedienung). */
    private fun drawSample(scenario: ActivityScenario<MainActivity>) {
        lateinit var view: SketchView
        lateinit var vm: SketchViewModel
        scenario.onActivity {
            view = findSketch(it.window.decorView)!!
            vm = ViewModelProvider(it)[SketchViewModel::class.java]
        }
        fun step(block: () -> Unit) { scenario.onActivity { block() }; settle(1) }
        step { penStroke(view, loops(90f, 150f, 6)) }
        step { penStroke(view, loops(300f, 150f, 4, 26f)) }
        step { vm.selectColor(SketchViewModel.PEN_COLORS[2]) }
        step { penStroke(view, circle(220f, 380f, 90f)) }
        step { vm.selectColor(SketchViewModel.PEN_COLORS[6]); vm.selectSize(SketchViewModel.PEN_SIZES[3]) }
        step { penStroke(view, (0..40).map { i -> (130f + i * 5.5f) to (380f + 40f * sin(i / 6.0).toFloat()) }) }
        step { vm.selectTool(Tool.LINE); vm.selectColor(SketchViewModel.PEN_COLORS[0]); vm.selectSize(SketchViewModel.PEN_SIZES[1]) }
        step { penStroke(view, (0..20).map { i -> (90f + i * 25f) to (560f + i * 0.3f) }) }
        step { vm.selectTool(Tool.PEN) }
    }

    @Test
    fun drawEraseUndoAndExport() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle()
            compose.onRoot().captureRoboImage("build/screens/1_leer.png")

            lateinit var view: SketchView
            lateinit var vm: SketchViewModel
            scenario.onActivity {
                view = findSketch(it.window.decorView)!!
                vm = ViewModelProvider(it)[SketchViewModel::class.java]
            }
            // Seite liegt vollständig unter der Werkzeugleiste und über der Aktionsleiste
            val page = view.pageRect()
            assertTrue("Seite sichtbar: $page", page.top > 0 && page.bottom < view.height && page.height() > 300)

            // 1) S Pen schreibt
            drawSample(scenario)
            settle()
            assertEquals(5, vm.document.strokes.size)
            // gerade Linie besteht aus genau zwei Punkten
            assertEquals(2, vm.document.strokes.last().pointCount)

            // 2) Finger verschiebt nur, zeichnet nicht
            scenario.onActivity { penStroke(view, (0..12).map { (500f + it * 10f) to (800f) }, stylus = false) }
            settle()
            assertEquals(5, vm.document.strokes.size)
            compose.onRoot().captureRoboImage("build/screens/2_gezeichnet.png")

            // 3) Seitentaste gedrückt = Radierer: über den Kreis wischen
            scenario.onActivity { view.fitToScreen(); penStroke(view, (0..20).map { (190f + it * 3f) to 290f }, button = true) }
            settle()
            assertEquals(4, vm.document.strokes.size)

            // 4) Rückgängig holt ihn zurück, Wiederholen entfernt ihn wieder, nochmal Rückgängig
            compose.onNodeWithContentDescription("Rückgängig").performClick(); settle()
            assertEquals(5, vm.document.strokes.size)
            compose.onNodeWithContentDescription("Wiederholen").performClick(); settle()
            assertEquals(4, vm.document.strokes.size)
            compose.onNodeWithContentDescription("Rückgängig").performClick(); settle()
            assertEquals(5, vm.document.strokes.size)

            // 5) Export als Samsung-Notes-Datei: gültiges ZIP mit allen Einträgen und Strichen
            val bytes = NotesExport.buildSdocx(vm.exportCopy(), "Testskizze")
            val names = mutableListOf<String>()
            ZipInputStream(ByteArrayInputStream(bytes)).use { z -> while (true) names += (z.nextEntry ?: break).name }
            assertEquals(6, names.size)
            assertTrue(names.containsAll(listOf("pageIdInfo.dat", "media/mediaInfo.dat", "note.note", "end_tag.bin")))
            File("build/screens").mkdirs()
            File("build/screens/Testskizze.sdocx").writeBytes(bytes)

            // 6) Export über die Oberfläche: legt Datei an (Samsung Notes gibt es hier nicht → Hinweisdialog)
            compose.onNodeWithText("In Samsung Notes öffnen").performClick()
            settle(6)
            compose.onRoot().captureRoboImage("build/screens/3_ohne_samsung_notes.png")
            compose.onNodeWithText("Samsung Notes ließ sich nicht direkt öffnen").assertExists()
            compose.onNodeWithText("OK").performClick(); settle()

            // 7) Menü
            compose.onNodeWithContentDescription("Mehr").performClick(); settle()
            compose.onRoot().captureRoboImage("build/screens/4_menue.png")
        }
    }

    @Test
    fun drawingSurvivesRestart() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle()
            scenario.onActivity {
                val view = findSketch(it.window.decorView)!!
                penStroke(view, loops(100f, 200f, 3))
            }
            settle()
            Thread.sleep(600); settle()
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle()
            scenario.onActivity {
                val vm = ViewModelProvider(it)[SketchViewModel::class.java]
                assertEquals(1, vm.document.strokes.size)
            }
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-xhdpi")
    fun darkTablet() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle()
            drawSample(scenario)
            settle()
            compose.onRoot().captureRoboImage("build/screens/5_dunkel.png")
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
    fun portraitTablet() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle()
            drawSample(scenario)
            settle()
            compose.onRoot().captureRoboImage("build/screens/6_hochkant.png")
        }
    }

    @Test
    @Config(qualifiers = "w393dp-h852dp-port-xxhdpi")
    fun phone() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle()
            drawSample(scenario)
            settle()
            compose.onRoot().captureRoboImage("build/screens/7_smartphone.png")
        }
    }
}
