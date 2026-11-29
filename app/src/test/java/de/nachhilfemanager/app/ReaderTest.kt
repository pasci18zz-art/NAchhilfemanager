package de.nachhilfemanager.app

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import de.nachhilfemanager.app.data.settings.ThemeMode
import de.nachhilfemanager.app.ui.reader.PdfCanvasView
import de.nachhilfemanager.app.ui.reader.ReaderViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Ende-zu-Ende-Test des PDF-Readers: PDF aus den Materialien öffnen, mit simuliertem S Pen
 * schreiben, mit dem Finger scrollen, mit der S-Pen-Taste radieren – und prüfen, dass alles
 * automatisch gespeichert wird.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-xhdpi")
class ReaderTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun settle(times: Int = 4) = repeat(times) {
        Thread.sleep(250)
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
    }

    private fun findCanvas(v: View): PdfCanvasView? = when (v) {
        is PdfCanvasView -> v
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { findCanvas(v.getChildAt(it)) }
        else -> null
    }

    private fun event(action: Int, x: Float, y: Float, stylus: Boolean, button: Boolean = false, down: Long): MotionEvent {
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = if (stylus) MotionEvent.TOOL_TYPE_STYLUS else MotionEvent.TOOL_TYPE_FINGER
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 0.7f; size = 0.1f })
        return MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 1, props, coords, 0,
            if (button) MotionEvent.BUTTON_STYLUS_PRIMARY else 0, 1f, 1f, 0, 0, 0x1002, 0)
    }

    private fun gesture(view: PdfCanvasView, points: List<Pair<Float, Float>>, stylus: Boolean, button: Boolean = false) {
        val down = SystemClock.uptimeMillis()
        view.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, points.first().first, points.first().second, stylus, button, down))
        points.drop(1).forEach { (x, y) -> view.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, x, y, stylus, button, down)) }
        view.dispatchTouchEvent(event(MotionEvent.ACTION_UP, points.last().first, points.last().second, stylus, button, down))
    }

    private fun twoPointer(action: Int, down: Long, palm: Pair<Float, Float>, pen: Pair<Float, Float>): MotionEvent {
        val props = arrayOf(
            MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER },
            MotionEvent.PointerProperties().apply { id = 1; toolType = MotionEvent.TOOL_TYPE_STYLUS },
        )
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply { x = palm.first; y = palm.second; pressure = 1f; size = 0.5f },
            MotionEvent.PointerCoords().apply { x = pen.first; y = pen.second; pressure = 0.6f; size = 0.05f },
        )
        return MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 2, props, coords, 0, 0, 1f, 1f, 0, 0, 0x1002, 0)
    }

    private fun palmThenPen(view: PdfCanvasView) {
        val down = SystemClock.uptimeMillis()
        val palm = 1200f to 900f
        val finger = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER })
        val fc = arrayOf(MotionEvent.PointerCoords().apply { x = palm.first; y = palm.second; pressure = 1f; size = 0.5f })
        view.dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, 1, finger, fc, 0, 0, 1f, 1f, 0, 0, 0x1002, 0))
        val pointerDown = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        view.dispatchTouchEvent(twoPointer(pointerDown, down, palm, 400f to 600f))
        for (i in 1..20) view.dispatchTouchEvent(twoPointer(MotionEvent.ACTION_MOVE, down, palm, (400f + i * 20f) to (600f + i * 4f)))
        val pointerUp = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        view.dispatchTouchEvent(twoPointer(pointerUp, down, palm, 800f to 680f))
        view.dispatchTouchEvent(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, 1, finger, fc, 0, 0, 1f, 1f, 0, 0, 0x1002, 0))
    }

    @Test
    fun drawEraseAndAutosaveWithStylus() {
        val app = ApplicationProvider.getApplicationContext<NachhilfeApp>()
        ReaderViewModel.opener = { PdfBoxPages(it) }
        runBlocking {
            TestData.seed(app.container, app.cacheDir)
            app.container.settings.setThemeMode(ThemeMode.LIGHT)
        }
        val docId = runBlocking { app.container.documents.getMany(listOf(1L, 2L)).first { it.displayName.startsWith("Arbeitsblatt") }.id }
        assertEquals(2, runBlocking { app.container.annotations.load(docId).strokeCount })

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle()
            compose.onNodeWithTag("nav_Materials").performClick()
            settle()
            compose.onNodeWithText("Arbeitsblatt Lineare", substring = true).performClick()
            settle(6)
            compose.onRoot().captureRoboImage("build/screens/reader_1_open.png")

            var canvas: PdfCanvasView? = null
            scenario.onActivity { canvas = findCanvas(it.window.decorView) }
            val view = canvas!!
            assertTrue("Seiten geladen", view.pageCount == 3)

            // 1) S Pen schreibt eine Wellenlinie auf Seite 1
            scenario.onActivity {
                val pts = (0..40).map { i -> (300f + i * 18f) to (420f + if (i % 2 == 0) 0f else 26f) }
                gesture(view, pts, stylus = true)
            }
            settle()
            assertEquals(3, view.ink.strokeCount)

            // 2) Finger scrollt nur – kein neuer Strich (Stift-only-Modus)
            scenario.onActivity { gesture(view, (0..10).map { 900f to (900f - it * 30f) }, stylus = false) }
            settle()
            assertEquals(3, view.ink.strokeCount)
            compose.onRoot().captureRoboImage("build/screens/reader_2_drawn.png")

            // 3) Autosave nach kurzer Zeit
            Thread.sleep(900); settle()
            assertEquals(3, runBlocking { app.container.annotations.load(docId).strokeCount })

            // 4) S-Pen-Seitentaste gedrückt = Radierer: über die neue Linie wischen
            scenario.onActivity { view.scrollToPage(0, animate = false) }
            settle()
            val before = view.ink.strokeCount
            scenario.onActivity {
                val y = view.ink.strokes(0).maxByOrNull { it.id }!!.let { s -> s.y(0) }
                // Seitenkoordinaten -> Bildschirm grob über die gesamte Breite überstreichen
                gesture(view, (0..60).map { i -> (200f + i * 25f) to (420f + 13f) }, stylus = true, button = true)
                y
            }
            settle()
            assertTrue("Radieren entfernt Strich(e)", view.ink.strokeCount < before)

            // 5) Handfläche liegt zuerst auf, dann setzt der S Pen auf -> Stift schreibt trotzdem
            val beforePalm = view.ink.strokeCount
            scenario.onActivity { palmThenPen(view) }
            settle()
            assertEquals(beforePalm + 1, view.ink.strokeCount)

            // 6) Verlassen des Readers speichert sofort
            Thread.sleep(900); settle()
            assertEquals(view.ink.strokeCount, runBlocking { app.container.annotations.load(docId).strokeCount })
        }
    }
}
