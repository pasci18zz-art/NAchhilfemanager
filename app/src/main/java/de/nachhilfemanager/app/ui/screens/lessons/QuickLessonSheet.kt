package de.nachhilfemanager.app.ui.screens.lessons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.data.db.LessonEntity
import de.nachhilfemanager.app.data.db.StudentEntity
import de.nachhilfemanager.app.data.db.SubjectEntity
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.AppTextField
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassSheet
import de.nachhilfemanager.app.ui.components.SelectChip
import de.nachhilfemanager.app.ui.components.showDatePicker
import de.nachhilfemanager.app.ui.components.showTimePicker
import de.nachhilfemanager.app.ui.theme.AppIcons
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.util.appContainer
import de.nachhilfemanager.app.ui.util.durationText
import de.nachhilfemanager.app.ui.util.formatShort
import de.nachhilfemanager.app.ui.util.minutesToLocalTime
import de.nachhilfemanager.app.ui.util.minutesToTime
import de.nachhilfemanager.app.ui.util.toMinutes
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

data class NewLessonRequest(val courseId: Long? = null, val date: LocalDate? = null, val startMinute: Int? = null)

/** Schnelles Anlegen eines Termins mit möglichst wenigen Schritten. */
@Composable
fun QuickLessonSheet(
    request: NewLessonRequest,
    defaultCourseId: Long?,
    defaultDuration: Int,
    onDismiss: () -> Unit,
    onCreated: (Long) -> Unit,
) {
    val container = appContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val courses by container.courses.courses.collectAsStateWithLifecycle(initialValue = emptyList())
    val allSubjects by container.subjects.subjects.collectAsStateWithLifecycle(initialValue = emptyList())

    var courseId by remember { mutableStateOf(request.courseId ?: defaultCourseId) }
    LaunchedEffect(courses) { if (courseId == null || courses.none { it.id == courseId }) courseId = courses.firstOrNull()?.id }
    var date by remember { mutableStateOf(request.date ?: LocalDate.now()) }
    var start by remember {
        mutableIntStateOf(request.startMinute ?: ((LocalTime.now().hour + 1).coerceIn(7, 20) * 60))
    }
    var duration by remember { mutableIntStateOf(defaultDuration) }
    var subjectId by remember { mutableStateOf<Long?>(null) }
    val studentIds = remember { mutableStateListOf<Long>() }
    var topic by remember { mutableStateOf("") }
    var courseSubjects by remember { mutableStateOf<List<SubjectEntity>>(emptyList()) }
    var students by remember { mutableStateOf<List<StudentEntity>>(emptyList()) }
    var showAllSubjects by remember { mutableStateOf(false) }

    LaunchedEffect(courseId) {
        val id = courseId ?: return@LaunchedEffect
        val subjectIds = container.courses.subjectIds(id).toSet()
        courseSubjects = container.subjects.all().filter { it.id in subjectIds }
        students = container.courses.studentsOf(id)
        subjectId = courseSubjects.firstOrNull()?.id
        studentIds.clear()
        studentIds.addAll(students.map { it.id })
    }

    GlassSheet(onDismiss = onDismiss, title = "Neuer Termin", icon = Icons.Rounded.EventAvailable, maxWidth = 720.dp) { ctl ->
        if (courses.size > 1) {
            Label("Kurs")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                courses.forEach { c ->
                    SelectChip(c.name, c.id == courseId, { courseId = c.id }, color = Color(c.colorArgb), icon = AppIcons.forKey(c.iconKey))
                }
            }
        }
        Label("Datum & Uhrzeit")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(date.formatShort(), { showDatePicker(context, date) { date = it } }, icon = Icons.Rounded.CalendarMonth)
            GlassButton("Beginn ${minutesToTime(start)}", { showTimePicker(context, minutesToLocalTime(start)) { start = it.toMinutes() } }, icon = Icons.Rounded.Schedule)
            GlassButton("Ende ${minutesToTime((start + duration).coerceAtMost(24 * 60 - 1))}", {
                showTimePicker(context, minutesToLocalTime((start + duration).coerceAtMost(23 * 60 + 59))) {
                    val end = it.toMinutes()
                    if (end > start) duration = end - start
                }
            }, icon = Icons.Rounded.SportsScore)
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(45, 60, 90, 120).forEach { d -> SelectChip(durationText(d), duration == d, { duration = d }) }
        }

        Label("Fach")
        val shownSubjects = if (showAllSubjects || courseSubjects.isEmpty()) allSubjects else courseSubjects
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            shownSubjects.forEach { s ->
                SelectChip(s.name, s.id == subjectId, { subjectId = if (subjectId == s.id) null else s.id }, color = Color(s.colorArgb), icon = AppIcons.forKey(s.iconKey))
            }
            if (!showAllSubjects && courseSubjects.isNotEmpty() && allSubjects.size > courseSubjects.size) {
                SelectChip("Weitere …", false, { showAllSubjects = true }, icon = Icons.Rounded.Add)
            }
        }

        if (students.isNotEmpty()) {
            Label("Schüler")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                students.forEach { s ->
                    val sel = s.id in studentIds
                    SelectChip(s.name, sel, { if (sel) studentIds.remove(s.id) else studentIds.add(s.id) })
                }
            }
        }

        Label("Thema (optional)")
        AppTextField(topic, { topic = it }, placeholder = "z. B. Bruchrechnung wiederholen")

        Spacer(Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AccentButton(
                "Termin anlegen",
                {
                    val cid = courseId ?: return@AccentButton
                    scope.launch {
                        val id = container.lessons.create(
                            LessonEntity(
                                courseId = cid,
                                subjectId = subjectId,
                                date = date.toEpochDay(),
                                startMinute = start,
                                endMinute = (start + duration).coerceAtMost(24 * 60 - 1),
                                topic = topic.trim(),
                            ),
                            studentIds.toList(),
                        )
                        onCreated(id)
                    }
                },
                icon = Icons.Rounded.Check,
                enabled = courseId != null,
            )
            GlassButton("Abbrechen", { ctl.dismiss() })
        }
        if (courses.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Bitte lege zuerst einen Kurs an.", style = AppTheme.type.body, color = colors.danger)
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text.uppercase(), style = AppTheme.type.labelSmall, color = AppTheme.colors.textTertiary,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp),
    )
}

@Composable
internal fun SheetLabel(text: String) = Label(text)

