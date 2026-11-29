package de.nachhilfemanager.app.ui.screens.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.Avatar
import de.nachhilfemanager.app.ui.components.BottomBarSpace
import de.nachhilfemanager.app.ui.components.CardShape
import de.nachhilfemanager.app.ui.components.EmptyState
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassCard
import de.nachhilfemanager.app.ui.components.GlassIconButton
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.ScreenHeader
import de.nachhilfemanager.app.ui.components.pagePadding
import de.nachhilfemanager.app.ui.navigation.Tab
import de.nachhilfemanager.app.ui.screens.home.avatarColor
import de.nachhilfemanager.app.ui.theme.AppIcons
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.contentColor
import de.nachhilfemanager.app.ui.util.appContainer
import de.nachhilfemanager.app.ui.util.lessonsText
import de.nachhilfemanager.app.ui.util.studentsText
import de.nachhilfemanager.app.ui.util.widthClassOf

@Composable
fun ManageCoursesScreen(currentCourseId: Long?) {
    val container = appContainer()
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    val courses by container.courses.courses.collectAsStateWithLifecycle(initialValue = emptyList())
    val students by container.courses.allStudents.collectAsStateWithLifecycle(initialValue = emptyList())
    val lessons by container.lessons.all.collectAsStateWithLifecycle(initialValue = emptyList())
    val studentsByCourse = students.groupBy { it.courseId }
    val lessonCount = lessons.groupingBy { it.lesson.courseId }.eachCount()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pad = pagePadding(widthClassOf(maxWidth.value))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(330.dp),
            contentPadding = PaddingValues(start = pad, end = pad, bottom = BottomBarSpace),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ScreenHeader("Kurse & Schüler", showBack = true, overline = "${courses.size} Kurse") {
                    AccentButton("Neuer Kurs", { actions.newCourse() }, icon = Icons.Rounded.Add)
                }
            }
            if (courses.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(Icons.Rounded.Add, "Noch keine Kurse", "Lege deinen ersten Kurs an.")
                }
            }
            items(courses, key = { it.id }) { course ->
                val color = Color(course.colorArgb)
                val st = studentsByCourse[course.id].orEmpty()
                GlassCard(contentPadding = PaddingValues(0.dp), onClick = { actions.editCourse(course) }) {
                    Box(Modifier.fillMaxWidth().height(96.dp)) {
                        CoverPattern(course.coverStyle, color, Modifier.matchParentSize())
                        if (course.id == currentCourseId) {
                            Text(
                                "AKTIV", style = AppTheme.type.labelSmall, color = Color.White,
                                modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).clip(PillShape).background(Color.White.copy(alpha = 0.25f)).padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                        Box(
                            Modifier
                                .offset(y = (-28).dp)
                                .size(56.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(color),
                            contentAlignment = Alignment.Center,
                        ) { Icon(AppIcons.forKey(course.iconKey), null, tint = color.contentColor(), modifier = Modifier.size(30.dp)) }
                        Column(Modifier.offset(y = (-16).dp)) {
                            Text(course.name, style = AppTheme.type.title, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (course.description.isNotBlank()) {
                                Text(course.description, style = AppTheme.type.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("${studentsText(st.size)}  ·  ${lessonsText(lessonCount[course.id] ?: 0)}", style = AppTheme.type.labelSmall, color = colors.textTertiary)
                            if (st.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    st.forEachIndexed { i, s ->
                                        Row(
                                            Modifier.clip(PillShape).background(colors.chipFill).padding(start = 3.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Avatar(s.name, avatarColor(i), size = 26.dp)
                                            Spacer(Modifier.width(6.dp))
                                            Text(s.name, style = AppTheme.type.labelSmall, color = colors.textPrimary)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                AccentButton("Öffnen", {
                                    actions.selectCourse(course.id)
                                    actions.goToTab(Tab.Courses)
                                }, icon = Icons.AutoMirrored.Rounded.ArrowForward, color = color, compact = true)
                                GlassButton("Bearbeiten", { actions.editCourse(course) }, icon = Icons.Rounded.Edit, compact = true)
                            }
                        }
                    }
                }
            }
        }
    }
}


