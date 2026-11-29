package de.nachhilfemanager.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import de.nachhilfemanager.app.data.settings.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Rendert die echte App (MainActivity) mit Beispieldaten und speichert Bildschirmfotos
 * nach app/build/screens/. Dient der visuellen Kontrolle des Designs.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-xhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun launch(theme: ThemeMode, seed: Boolean = true): ActivityScenario<MainActivity> {
        val app = ApplicationProvider.getApplicationContext<NachhilfeApp>()
        runBlocking {
            if (seed) TestData.seed(app.container, app.cacheDir) else {
                app.container.subjects.seedDefaultsIfEmpty(); app.container.settings.setSeeded(true)
            }
            app.container.settings.setThemeMode(theme)
        }
        val s = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        return s
    }

    /** Room liefert Daten auf echten Hintergrund-Threads – kurz echte Zeit vergehen lassen. */
    private fun settle() {
        repeat(4) {
            Thread.sleep(250)
            compose.mainClock.advanceTimeBy(400)
            compose.waitForIdle()
        }
    }

    private fun shot(name: String) {
        settle()
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private fun tab(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    @Test
    fun tabletLight() {
        launch(ThemeMode.LIGHT).use {
            shot("tablet_light_1_dashboard")
            tab("nav_Calendar"); shot("tablet_light_2_calendar")
            tab("nav_Subjects"); shot("tablet_light_3_subjects")
            tab("nav_Materials"); shot("tablet_light_4_materials")
            tab("nav_Settings"); shot("tablet_light_5_settings")
            tab("nav_plus"); shot("tablet_light_6_plus_menu")
        }
    }

    @Test
    fun tabletDark() {
        launch(ThemeMode.DARK).use {
            shot("tablet_dark_1_dashboard")
            tab("nav_Calendar"); shot("tablet_dark_2_calendar")
            tab("nav_Subjects"); shot("tablet_dark_3_subjects")
            tab("nav_Materials"); shot("tablet_dark_4_materials")
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
    fun tabletPortrait() {
        launch(ThemeMode.LIGHT).use {
            shot("portrait_1_dashboard")
            tab("nav_Calendar"); shot("portrait_2_calendar")
        }
    }

    @Test
    @Config(qualifiers = "w400dp-h880dp-port-xxhdpi")
    fun phone() {
        launch(ThemeMode.LIGHT).use {
            shot("phone_1_dashboard")
            tab("nav_Calendar"); shot("phone_2_calendar")
        }
    }

    @Test
    fun emptyWelcome() {
        launch(ThemeMode.LIGHT, seed = false).use { shot("welcome_empty") }
    }
}
