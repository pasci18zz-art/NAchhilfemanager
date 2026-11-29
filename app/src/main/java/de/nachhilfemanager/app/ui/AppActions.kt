package de.nachhilfemanager.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.ui.components.GlassKind
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.glass
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.readableOn
import kotlinx.coroutines.delay
import java.time.LocalDate

/** Zentrale Aktionen, die von jedem Screen aus ausgelöst werden können. */
@Stable
interface AppActions {
    fun openLesson(id: Long)
    fun openReader(ids: List<Long>, index: Int = 0)
    fun openSubject(id: Long)
    fun openCourseLessons(courseId: Long)
    fun openManageCourses()
    fun openStorage()
    fun goToTab(tab: de.nachhilfemanager.app.ui.navigation.Tab)
    fun back()

    fun selectCourse(id: Long)
    fun newCourse()
    fun editCourse(course: CourseEntity)
    fun newLesson(courseId: Long? = null, date: LocalDate? = null, startMinute: Int? = null)
    fun newSubject()
    /** Öffnet die Dateiauswahl (Mehrfachauswahl) und importiert PDFs, optional direkt zugeordnet. */
    fun importPdfs(courseId: Long? = null, lessonId: Long? = null)
    fun toast(message: String, error: Boolean = false)
}

val LocalAppActions = staticCompositionLocalOf<AppActions> { error("AppActions fehlen") }

@Stable
class ToastState {
    var message by mutableStateOf<Pair<String, Boolean>?>(null)
        private set
    private var counter by mutableStateOf(0)
    val key: Int get() = counter

    fun show(text: String, error: Boolean = false) {
        message = text to error
        counter++
    }

    fun hide() { message = null }
}

@Composable
fun ToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val msg = state.message
    LaunchedEffect(state.key) {
        if (state.message != null) {
            delay(2600)
            state.hide()
        }
    }
    AnimatedVisibility(
        visible = msg != null,
        modifier = modifier.statusBarsPadding().padding(top = 12.dp),
        enter = fadeIn() + slideInVertically(spring(0.7f, Spring.StiffnessMediumLow)) { -it } + scaleIn(initialScale = 0.9f),
        exit = fadeOut() + slideOutVertically { -it / 2 },
    ) {
        val (text, error) = msg ?: ("" to false)
        val colors = AppTheme.colors
        val c = if (error) colors.danger else AppTheme.accent
        Row(
            Modifier
                .widthIn(max = 560.dp)
                .glass(PillShape, GlassKind.Floating, strong = true)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (error) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle, null, tint = c.readableOn(colors), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = AppTheme.type.label, color = colors.textPrimary)
        }
    }
}
