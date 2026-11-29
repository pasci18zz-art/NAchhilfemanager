package de.nachhilfemanager.app.ui.screens.lessons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.BottomBarSpace
import de.nachhilfemanager.app.ui.components.EmptyState
import de.nachhilfemanager.app.ui.components.ScreenHeader
import de.nachhilfemanager.app.ui.components.SegmentedControl
import de.nachhilfemanager.app.ui.components.pagePadding
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.util.appContainer
import de.nachhilfemanager.app.ui.util.dateValue
import de.nachhilfemanager.app.ui.util.formatMonthYear
import de.nachhilfemanager.app.ui.util.lessonsText
import de.nachhilfemanager.app.ui.util.startDateTime
import de.nachhilfemanager.app.ui.util.widthClassOf
import kotlinx.coroutines.launch
import java.time.LocalDateTime

enum class LessonFilter(val label: String) {
    All("Alle"), Planned("Geplant"), Done("Erledigt"), Cancelled("Ausgefallen");

    fun matches(s: LessonStatus) = when (this) {
        All -> true
        Planned -> s == LessonStatus.PLANNED
        Done -> s == LessonStatus.DONE
        Cancelled -> s == LessonStatus.CANCELLED
    }
}

/** Chronologische Terminliste, nach Monaten gruppiert. Kommende Termine oben, danach vergangene. */
fun LazyListScope.lessonGroups(
    lessons: List<LessonWithDetails>,
    showCourse: Boolean,
    onOpen: (Long) -> Unit,
    onToggle: (LessonWithDetails) -> Unit,
) {
    val now = LocalDateTime.now()
    val (future, past) = lessons.partition { !it.lesson.startDateTime().isBefore(now.minusHours(2)) }
    val sections = buildList {
        if (future.isNotEmpty()) add("Anstehend" to future.sortedBy { it.lesson.startDateTime() })
        if (past.isNotEmpty()) add("Vergangen" to past.sortedByDescending { it.lesson.startDateTime() })
    }
    sections.forEach { (title, list) ->
        item(key = "h-$title") {
            Text(title, style = AppTheme.type.headline, color = AppTheme.colors.textPrimary, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
        }
        list.groupBy { it.lesson.dateValue().withDayOfMonth(1) }.forEach { (month, items) ->
            item(key = "m-$title-$month") {
                Text(
                    "${month.formatMonthYear()}  ·  ${lessonsText(items.size)}",
                    style = AppTheme.type.labelSmall,
                    color = AppTheme.colors.textTertiary,
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 8.dp),
                )
            }
            items(items, key = { "l-${it.lesson.id}" }) { item ->
                LessonRow(
                    item,
                    onClick = { onOpen(item.lesson.id) },
                    onToggleDone = { onToggle(item) },
                    showCourse = showCourse,
                    modifier = Modifier.padding(bottom = 10.dp).animateItem(),
                )
            }
        }
    }
}

@Composable
fun CourseLessonsScreen(courseId: Long) {
    val container = appContainer()
    val actions = LocalAppActions.current
    val scope = rememberCoroutineScope()
    val course by container.courses.course(courseId).collectAsStateWithLifecycle(initialValue = null)
    val lessons by container.lessons.forCourse(courseId).collectAsStateWithLifecycle(initialValue = emptyList())
    var filter by rememberSaveable { mutableStateOf(LessonFilter.All) }
    val filtered = remember(lessons, filter) { lessons.filter { filter.matches(it.lesson.status) } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pad = pagePadding(widthClassOf(maxWidth.value))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = pad, end = pad, bottom = BottomBarSpace),
        ) {
            item {
                ScreenHeader("Alle Termine", overline = course?.name, showBack = true) {
                    AccentButton("Neuer Termin", { actions.newLesson(courseId) }, icon = Icons.Rounded.Add)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.Start) {
                    SegmentedControl(
                        LessonFilter.entries.toList(), filter, { filter = it }, { it.label },
                        Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    )
                }
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Rounded.EventNote,
                        if (lessons.isEmpty()) "Noch keine Termine" else "Keine passenden Termine",
                        if (lessons.isEmpty()) "Lege den ersten Termin für diesen Kurs an." else "Ändere den Filter, um weitere Termine zu sehen.",
                        Modifier.fillMaxWidth().padding(top = 30.dp),
                        action = if (lessons.isEmpty()) ({ AccentButton("Termin anlegen", { actions.newLesson(courseId) }, icon = Icons.Rounded.Add) }) else null,
                    )
                }
            }
            lessonGroups(filtered, showCourse = false, onOpen = actions::openLesson) { item ->
                scope.launch { container.lessons.setStatus(item.lesson.id, item.lesson.status.toggledDone()) }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}
