package de.nachhilfemanager.app

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import de.nachhilfemanager.app.data.db.LessonStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Bedienablauf über die echte Oberfläche: Kurs anlegen, Termin anlegen, Stunde dokumentieren. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-xhdpi")
class UiFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun settle(times: Int = 4) = repeat(times) {
        Thread.sleep(250)
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
    }

    @Test
    fun createCourseLessonAndDocument() {
        val app = ApplicationProvider.getApplicationContext<NachhilfeApp>()
        val c = app.container
        runBlocking { c.subjects.seedDefaultsIfEmpty(); c.settings.setSeeded(true) }
        ActivityScenario.launch(MainActivity::class.java).use {
            settle()
            // Kurs über den Willkommensbildschirm anlegen
            compose.onNodeWithText("Ersten Kurs erstellen").performClick()
            settle()
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Physik AG")
            compose.onNodeWithText("Kurs anlegen").performScrollTo().performClick()
            settle(6)
            assertEquals(listOf("Physik AG"), runBlocking { c.courses.all().map { it.name } })
            compose.onRoot().captureRoboImage("build/screens/flow_1_new_course.png")

            // Termin über das Plus-Menü anlegen
            compose.onNodeWithTag("nav_plus").performClick()
            settle()
            compose.onNodeWithText("Neuer Termin").performClick()
            settle()
            compose.onNodeWithText("Termin anlegen").performScrollTo().performClick()
            settle(6)
            compose.onNodeWithText("Unterrichtsprotokoll").assertExists()

            // Dokumentation tippen – ohne Speichern-Knopf
            val fields = compose.onAllNodes(hasSetTextAction())
            fields[0].performTextInput("Kräfte und Bewegung")
            fields[1].performTextInput("Newtonsche Gesetze, Versuch mit Federwaage")
            fields[2].performTextInput("Nächstes Mal Übungsblatt 2")
            compose.onNodeWithText("Abgeschlossen").performClick()
            settle(8)
            compose.onRoot().captureRoboImage("build/screens/flow_2_lesson_protocol.png")

            val lesson = runBlocking { c.lessons.all.first().single().lesson }
            assertEquals("Kräfte und Bewegung", lesson.topic)
            assertEquals("Newtonsche Gesetze, Versuch mit Federwaage", lesson.content)
            assertEquals("Nächstes Mal Übungsblatt 2", lesson.notes)
            assertEquals(LessonStatus.DONE, lesson.status)
        }
    }
}
