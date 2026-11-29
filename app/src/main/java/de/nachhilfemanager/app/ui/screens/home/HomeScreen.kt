package de.nachhilfemanager.app.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.data.db.StudentEntity
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.AppTextField
import de.nachhilfemanager.app.ui.components.Avatar
import de.nachhilfemanager.app.ui.components.BottomBarSpace
import de.nachhilfemanager.app.ui.components.CardShape
import de.nachhilfemanager.app.ui.components.CardShapeSmall
import de.nachhilfemanager.app.ui.components.ConfirmDialog
import de.nachhilfemanager.app.ui.components.CountUpText
import de.nachhilfemanager.app.ui.components.EmptyState
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassCard
import de.nachhilfemanager.app.ui.components.GlassIconButton
import de.nachhilfemanager.app.ui.components.GlassKind
import de.nachhilfemanager.app.ui.components.GlassSheet
import de.nachhilfemanager.app.ui.components.IconTile
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.SectionTitle
import de.nachhilfemanager.app.ui.components.TextAction
import de.nachhilfemanager.app.ui.components.glass
import de.nachhilfemanager.app.ui.components.pagePadding
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.screens.lessons.LessonRow
import de.nachhilfemanager.app.ui.screens.lessons.subjectColor
import de.nachhilfemanager.app.ui.screens.lessons.toggledDone
import de.nachhilfemanager.app.ui.theme.AppIcons
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.contentColor
import de.nachhilfemanager.app.ui.theme.readableOn
import de.nachhilfemanager.app.ui.theme.softFill
import de.nachhilfemanager.app.ui.util.PdfThumbnail
import de.nachhilfemanager.app.ui.util.WidthClass
import de.nachhilfemanager.app.ui.util.appContainer
import de.nachhilfemanager.app.ui.util.appViewModel
import de.nachhilfemanager.app.ui.util.dateValue
import de.nachhilfemanager.app.ui.util.formatLong
import de.nachhilfemanager.app.ui.util.formatShort
import de.nachhilfemanager.app.ui.util.greeting
import de.nachhilfemanager.app.ui.util.minutesToTime
import de.nachhilfemanager.app.ui.util.pagesText
import de.nachhilfemanager.app.ui.util.relativeDay
import de.nachhilfemanager.app.ui.util.studentsText
import de.nachhilfemanager.app.ui.util.timeRange
import de.nachhilfemanager.app.ui.util.widthClassOf
import java.time.LocalDate
import java.util.Locale

@Composable
fun HomeScreen(currentCourse: CourseEntity?, ready: Boolean) {
    if (!ready) return
    val container = appContainer()
    val courses by container.courses.courses.collectAsStateWithLifecycle(initialValue = emptyList())
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = widthClassOf(maxWidth.value)
        val pad = pagePadding(width)
        val showRail = width == WidthClass.Expanded && maxWidth > 1100.dp
        if (currentCourse == null) {
            WelcomeState(pad)
            return@BoxWithConstraints
        }
        Row(Modifier.fillMaxSize()) {
            if (showRail) {
                CourseRail(
                    courses = courses,
                    selectedId = currentCourse.id,
                    modifier = Modifier.width(300.dp).fillMaxHeight().padding(start = pad),
                )
            }
            AnimatedContent(
                targetState = currentCourse.id,
                transitionSpec = {
                    (fadeIn(tween(320)) + slideInVertically(spring(0.85f, Spring.StiffnessLow)) { it / 10 } + scaleIn(tween(320), initialScale = 0.98f)) togetherWith
                        (fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 14 })
                },
                label = "course",
                modifier = Modifier.weight(1f),
            ) { id ->
                CourseDashboard(id, width, pad, showSwitcher = !showRail, courses = courses)
            }
        }
    }
}

@Composable
private fun WelcomeState(pad: androidx.compose.ui.unit.Dp) {
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = pad, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(LocalDate.now().formatLong(), style = AppTheme.type.body, color = colors.textSecondary, modifier = Modifier.fillMaxWidth())
        Text(greeting(), style = AppTheme.type.display, color = colors.textPrimary, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(40.dp))
        EmptyState(
            icon = Icons.Rounded.School,
            title = "Willkommen in deinem Kursheft",
            message = "Lege deinen ersten Nachhilfe- oder Förderkurs an. Danach kannst du Schüler, Fächer, Termine und PDFs verwalten – alles lokal auf deinem Gerät.",
            action = { AccentButton("Ersten Kurs erstellen", { actions.newCourse() }, icon = Icons.Rounded.Add) },
        )
        Spacer(Modifier.height(28.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HintChip(Icons.Rounded.Groups, "Kurse & Schüler")
            HintChip(Icons.Rounded.EventNote, "Stunden dokumentieren")
            HintChip(Icons.Rounded.UploadFile, "PDFs mit S Pen bearbeiten")
            HintChip(Icons.Rounded.TaskAlt, "Offline & privat")
        }
        Spacer(Modifier.height(BottomBarSpace))
    }
}

@Composable
private fun HintChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        Modifier.glass(PillShape, GlassKind.Chip).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = AppTheme.accent.readableOn(AppTheme.colors), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = AppTheme.type.label, color = AppTheme.colors.textPrimary)
    }
}

// ---------------------------------------------------------------------------------------------
// Kursliste links (breite Tablets im Querformat)
// ---------------------------------------------------------------------------------------------

@Composable
private fun CourseRail(courses: List<CourseEntity>, selectedId: Long, modifier: Modifier = Modifier) {
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    Column(modifier.statusBarsPadding().padding(top = 26.dp)) {
        Text("Meine Kurse", style = AppTheme.type.title, color = colors.textPrimary, modifier = Modifier.padding(start = 6.dp, bottom = 14.dp))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            courses.forEach { c -> CourseRailItem(c, c.id == selectedId) { actions.selectCourse(c.id) } }
            Spacer(Modifier.height(4.dp))
            GlassButton("Neuer Kurs", { actions.newCourse() }, icon = Icons.Rounded.Add, modifier = Modifier.fillMaxWidth())
            TextAction("Kurse verwalten", { actions.openManageCourses() }, Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(BottomBarSpace))
        }
    }
}

@Composable
private fun CourseRailItem(course: CourseEntity, selected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val color = Color(course.colorArgb)
    Row(
        Modifier
            .fillMaxWidth()
            .springClick(onClick = onClick)
            .glass(CardShapeSmall, GlassKind.Card, tint = if (selected) color else Color.Unspecified, shadow = selected)
            .then(if (selected) Modifier.border(2.dp, color.copy(alpha = 0.55f), CardShapeSmall) else Modifier)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(AppIcons.forKey(course.iconKey), color, size = 44.dp, solid = selected)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(course.name, style = AppTheme.type.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (course.description.isNotBlank()) {
                Text(course.description, style = AppTheme.type.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Dashboard
// ---------------------------------------------------------------------------------------------

@Composable
private fun CourseDashboard(
    courseId: Long,
    width: WidthClass,
    pad: androidx.compose.ui.unit.Dp,
    showSwitcher: Boolean,
    courses: List<CourseEntity>,
) {
    val vm = appViewModel(key = "dashboard-$courseId") { CourseDashboardViewModel(it, courseId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val course = state.course ?: return
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    var switcher by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = pad),
    ) {
        Spacer(Modifier.height(18.dp))
        // Kopfbereich
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (width == WidthClass.Compact) "${LocalDate.now().formatShort()}  ·  ${greeting()}" else "${LocalDate.now().formatLong()}  ·  ${greeting()}",
                    style = AppTheme.type.body, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(AppIcons.forKey(course.iconKey), Color(course.colorArgb), size = if (width == WidthClass.Compact) 48.dp else 60.dp, solid = true)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(course.name, style = AppTheme.type.display, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (course.description.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(course.description, style = AppTheme.type.body, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(12.dp))
            if (showSwitcher && width != WidthClass.Compact) {
                CourseSwitchPill(course) { switcher = true }
                Spacer(Modifier.width(10.dp))
            }
            GlassIconButton(Icons.Rounded.Edit, "Kurs bearbeiten", { actions.editCourse(course) })
        }
        if (showSwitcher && width == WidthClass.Compact) {
            Spacer(Modifier.height(14.dp))
            CourseSwitchPill(course) { switcher = true }
        }
        Spacer(Modifier.height(24.dp))

        val gap = 18.dp
        if (width == WidthClass.Compact) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                NextLessonHero(state, course, compact = true)
                StatsRow(state)
                LastLessonCard(state)
                StudentsCard(state, vm)
                SubjectsCard(state, course)
                MaterialsCard(state, course)
                UpcomingCard(state, vm, course)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(gap)) {
                    NextLessonHero(state, course)
                    LastLessonCard(state)
                    UpcomingCard(state, vm, course)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                    StatsRow(state)
                    StudentsCard(state, vm)
                    SubjectsCard(state, course)
                    MaterialsCard(state, course)
                }
            }
        }
        Spacer(Modifier.height(BottomBarSpace))
    }

    if (switcher) {
        CourseSwitcherSheet(courses, course.id, onDismiss = { switcher = false })
    }
}

@Composable
private fun CourseSwitchPill(course: CourseEntity, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Row(
        Modifier
            .springClick(onClick = onClick)
            .glass(PillShape, GlassKind.Chip)
            .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(course.colorArgb)), contentAlignment = Alignment.Center) {
            Icon(AppIcons.forKey(course.iconKey), null, tint = Color(course.colorArgb).contentColor(), modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text("Kurs wechseln", style = AppTheme.type.label, color = colors.textPrimary)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.ExpandMore, null, tint = colors.textSecondary)
    }
}

@Composable
fun CourseSwitcherSheet(courses: List<CourseEntity>, selectedId: Long, onDismiss: () -> Unit) {
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    GlassSheet(onDismiss = onDismiss, title = "Kurs wählen", maxWidth = 560.dp) { ctl ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            courses.forEach { c ->
                val color = Color(c.colorArgb)
                val sel = c.id == selectedId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .springClick {
                            actions.selectCourse(c.id)
                            ctl.dismiss()
                        }
                        .clip(CardShapeSmall)
                        .background(if (sel) color.softFill(colors, 1.3f) else colors.chipFill)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconTile(AppIcons.forKey(c.iconKey), color, size = 46.dp, solid = true)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = AppTheme.type.titleSmall, color = colors.textPrimary)
                        if (c.description.isNotBlank()) Text(c.description, style = AppTheme.type.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (sel) Icon(Icons.Rounded.Check, null, tint = color.readableOn(colors))
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccentButton("Neuer Kurs", { ctl.dismiss(); actions.newCourse() }, icon = Icons.Rounded.Add)
                GlassButton("Verwalten", { ctl.dismiss(); actions.openManageCourses() })
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Karten
// ---------------------------------------------------------------------------------------------

/** Farbige Hero-Karte mit dem nächsten Termin (dekorative Kreise wie im Referenzdesign). */
@Composable
private fun NextLessonHero(state: DashboardState, course: CourseEntity, compact: Boolean = false) {
    val actions = LocalAppActions.current
    val next = state.next
    val base = next?.subjectColor(Color(course.colorArgb)) ?: Color(course.colorArgb)
    val c1 = lerp(base, Color(0xFF4A3BD6), 0.25f)
    val c2 = lerp(base, Color.White, 0.10f)
    val fg = Color.White
    Box(
        Modifier
            .fillMaxWidth()
            .springClick(pressedScale = 0.985f) { if (next != null) actions.openLesson(next.lesson.id) else actions.newLesson(course.id) }
            .dropShadow(CardShape, Shadow(radius = 30.dp, color = base.copy(alpha = 0.40f), offset = DpOffset(0.dp, 14.dp)))
            .clip(CardShape)
            .background(Brush.linearGradient(listOf(c1, c2), start = Offset.Zero, end = Offset.Infinite))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f))), CardShape),
    ) {
        // Dekor
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Color.White.copy(alpha = 0.10f), radius = size.height * 0.75f, center = Offset(size.width * 0.92f, size.height * 0.05f))
            drawCircle(Color.White.copy(alpha = 0.08f), radius = size.height * 0.45f, center = Offset(size.width * 0.70f, size.height * 1.05f))
            drawCircle(Color.White.copy(alpha = 0.12f), radius = size.height * 0.12f, center = Offset(size.width * 0.58f, size.height * 0.22f))
        }
        Column(Modifier.padding(26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (next != null) "NÄCHSTER TERMIN  ·  ${relativeDay(next.lesson.dateValue()).uppercase(Locale.GERMAN)}" else "NÄCHSTER TERMIN",
                    style = AppTheme.type.labelSmall, color = fg.copy(alpha = 0.85f), modifier = Modifier.weight(1f),
                )
                if (next != null) {
                    Text(
                        minutesToTime(next.lesson.startMinute),
                        style = AppTheme.type.label, color = fg,
                        modifier = Modifier.clip(PillShape).background(Color.White.copy(alpha = 0.22f)).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            if (next == null) {
                Text("Noch kein Termin geplant", style = AppTheme.type.headline, color = fg)
                Spacer(Modifier.height(6.dp))
                Text("Plane die nächste Stunde – in wenigen Sekunden.", style = AppTheme.type.body, color = fg.copy(alpha = 0.85f))
                Spacer(Modifier.height(18.dp))
                HeroButton("Termin planen", Icons.Rounded.Add) { actions.newLesson(course.id) }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.forKey(next.subject?.iconKey ?: course.iconKey), null, tint = fg, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(next.lesson.topic.ifBlank { next.subject?.name ?: "Unterrichtsstunde" }, style = AppTheme.type.headline, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(next.subject?.name.takeIf { next.lesson.topic.isNotBlank() }, next.lesson.dateValue().formatLong()).joinToString("  ·  "),
                            style = AppTheme.type.body, color = fg.copy(alpha = 0.88f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, null, tint = fg.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(next.lesson.timeRange(), style = AppTheme.type.label, color = fg)
                    if (!compact) {
                        Spacer(Modifier.width(16.dp))
                        StudentAvatarsRow(next.students, Color.White.copy(alpha = 0.3f))
                    }
                    Spacer(Modifier.weight(1f))
                    HeroButton("Öffnen", Icons.AutoMirrored.Rounded.ArrowForward) { actions.openLesson(next.lesson.id) }
                }
            }
        }
    }
}

@Composable
private fun HeroButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .springClick(onClick = onClick)
            .clip(PillShape)
            .background(Color.White.copy(alpha = 0.92f))
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = AppTheme.type.label, color = Color(0xFF1B1F3B))
        Spacer(Modifier.width(6.dp))
        Icon(icon, null, tint = Color(0xFF1B1F3B), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StudentAvatarsRow(students: List<StudentEntity>, ring: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
        students.take(4).forEachIndexed { i, s ->
            Avatar(s.name, avatarColor(i), size = 32.dp)
        }
        if (students.size > 4) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(ring), contentAlignment = Alignment.Center) {
                Text("+${students.size - 4}", style = AppTheme.type.labelSmall, color = Color.White)
            }
        }
    }
}

fun avatarColor(i: Int): Color = listOf(
    Color(0xFF5B8DEF), Color(0xFFF29C50), Color(0xFF4FBF8F), Color(0xFFB074E8), Color(0xFFEF6C8F), Color(0xFF38B2C9),
)[i % 6]

@Composable
private fun StatsRow(state: DashboardState) {
    val colors = AppTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        StatTile(Icons.Rounded.EventNote, state.total, "Termine", AppTheme.accent, Modifier.weight(1f))
        StatTile(Icons.Rounded.TaskAlt, state.done, "Erledigt", colors.success, Modifier.weight(1f))
        StatTile(Icons.Rounded.HourglassTop, (state.doneMinutes + 30) / 60, "Stunden", colors.warning, Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(icon: androidx.compose.ui.graphics.vector.ImageVector, value: Int, label: String, color: Color, modifier: Modifier) {
    val colors = AppTheme.colors
    GlassCard(modifier, shape = CardShapeSmall, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        IconTile(icon, color, size = 38.dp)
        Spacer(Modifier.height(10.dp))
        CountUpText(value, AppTheme.type.number, colors.textPrimary)
        Text(label, style = AppTheme.type.labelSmall, color = colors.textSecondary)
    }
}

@Composable
private fun LastLessonCard(state: DashboardState) {
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    val last = state.last
    GlassCard(Modifier.fillMaxWidth(), onClick = last?.let { { actions.openLesson(it.lesson.id) } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("LETZTE STUNDE", style = AppTheme.type.labelSmall, color = colors.textTertiary, modifier = Modifier.weight(1f))
            if (last != null) {
                Text(relativeDay(last.lesson.dateValue()), style = AppTheme.type.labelSmall, color = colors.textSecondary)
                Spacer(Modifier.width(10.dp))
                de.nachhilfemanager.app.ui.components.StatusBadge(last.lesson.status)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (last == null) {
            Text("Noch keine Stunde dokumentiert", style = AppTheme.type.titleSmall, color = colors.textSecondary)
        } else {
            val color = last.subjectColor(AppTheme.accent)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(AppIcons.forKey(last.subject?.iconKey), color, size = 46.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(last.lesson.topic.ifBlank { last.subject?.name ?: "Unterrichtsstunde" }, style = AppTheme.type.title, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(last.lesson.dateValue().formatLong(), style = AppTheme.type.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(last.lesson.timeRange(), style = AppTheme.type.bodySmall, color = colors.textTertiary, maxLines = 1)
                }
            }
            if (last.lesson.content.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    last.lesson.content,
                    style = AppTheme.type.body, color = colors.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(colors.chipFill).padding(14.dp).fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun StudentsCard(state: DashboardState, vm: CourseDashboardViewModel) {
    val colors = AppTheme.colors
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<StudentEntity?>(null) }
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Schüler") {
            Text(studentsText(state.students.size), style = AppTheme.type.labelSmall, color = colors.textTertiary)
            Spacer(Modifier.width(8.dp))
            GlassIconButton(Icons.Rounded.PersonAdd, "Schüler hinzufügen", { adding = !adding }, size = 42.dp)
        }
        Spacer(Modifier.height(14.dp))
        AnimatedVisibility(adding, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                AppTextField(name, { name = it }, Modifier.weight(1f), placeholder = "Name", capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words)
                Spacer(Modifier.width(10.dp))
                AccentButton("Hinzufügen", {
                    vm.addStudent(name)
                    name = ""
                    adding = false
                }, enabled = name.isNotBlank(), compact = true)
            }
        }
        if (state.students.isEmpty()) {
            Text("Noch keine Schüler in diesem Kurs.", style = AppTheme.type.body, color = colors.textSecondary)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.students.forEachIndexed { i, s ->
                    Row(
                        Modifier
                            .springClick { editing = s }
                            .clip(PillShape)
                            .background(colors.chipFill)
                            .padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(s.name, avatarColor(i), size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(s.name, style = AppTheme.type.label, color = colors.textPrimary)
                            if (s.note.isNotBlank()) Text(s.note, style = AppTheme.type.labelSmall, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    editing?.let { st ->
        StudentSheet(st, onSave = { vm.updateStudent(it) }, onDelete = { vm.deleteStudent(st.id) }, onDismiss = { editing = null })
    }
}

@Composable
fun StudentSheet(student: StudentEntity, onSave: (StudentEntity) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(student.name) }
    var note by remember { mutableStateOf(student.note) }
    var confirm by remember { mutableStateOf(false) }
    val colors = AppTheme.colors
    GlassSheet(onDismiss = {
        if (name.isNotBlank() && (name != student.name || note != student.note)) onSave(student.copy(name = name.trim(), note = note.trim()))
        onDismiss()
    }, title = "Schüler", maxWidth = 520.dp) { ctl ->
        AppTextField(name, { name = it }, label = "Name", capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words)
        Spacer(Modifier.height(14.dp))
        AppTextField(note, { note = it }, label = "Kurzbeschreibung (optional)", placeholder = "z. B. Klasse 8, Schwerpunkt Bruchrechnung", singleLine = false, minLines = 2)
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton("Entfernen", { confirm = true }, icon = Icons.Rounded.DeleteOutline, contentColor = colors.danger)
            AccentButton("Fertig", { ctl.dismiss() }, icon = Icons.Rounded.Check)
        }
    }
    if (confirm) {
        ConfirmDialog(
            title = "Schüler entfernen?",
            message = "${student.name} wird aus dem Kurs entfernt. Die Termine bleiben erhalten.",
            confirmText = "Entfernen",
            danger = true,
            icon = Icons.Rounded.DeleteOutline,
            onConfirm = { confirm = false; onDelete(); onDismiss() },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun SubjectsCard(state: DashboardState, course: CourseEntity) {
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Fächer") {
            TextAction("Bearbeiten", { actions.editCourse(course) })
        }
        Spacer(Modifier.height(12.dp))
        if (state.subjects.isEmpty()) {
            Text("Diesem Kurs sind noch keine Fächer zugeordnet.", style = AppTheme.type.body, color = colors.textSecondary)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.subjects.forEach { s ->
                    val color = Color(s.colorArgb)
                    Row(
                        Modifier
                            .springClick { actions.openSubject(s.id) }
                            .clip(PillShape)
                            .background(color.softFill(colors))
                            .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconTile(AppIcons.forKey(s.iconKey), color, size = 32.dp, solid = true)
                        Spacer(Modifier.width(10.dp))
                        Text(s.name, style = AppTheme.type.label, color = color.readableOn(colors))
                    }
                }
            }
        }
    }
}

@Composable
private fun MaterialsCard(state: DashboardState, course: CourseEntity) {
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    GlassCard(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 24.dp)) {
        Box(Modifier.padding(horizontal = 24.dp)) {
            SectionTitle("Materialien") {
                GlassIconButton(Icons.Rounded.UploadFile, "PDF hinzufügen", { actions.importPdfs(course.id, null) }, size = 42.dp)
                Spacer(Modifier.width(4.dp))
                TextAction("Alle", { actions.goToTab(de.nachhilfemanager.app.ui.navigation.Tab.Materials) })
            }
        }
        Spacer(Modifier.height(14.dp))
        if (state.materials.isEmpty()) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.FolderOpen, AppTheme.accent, size = 44.dp)
                Spacer(Modifier.width(14.dp))
                Text("Noch keine PDFs. Füge Arbeitsblätter oder Übungshefte hinzu.", style = AppTheme.type.body, color = colors.textSecondary)
            }
        } else {
            LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(state.materials, key = { it.id }) { doc ->
                    DocumentMiniCard(doc) { actions.openReader(state.materials.map { it.id }, state.materials.indexOf(doc)) }
                }
            }
        }
    }
}

@Composable
fun DocumentMiniCard(doc: DocumentEntity, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Column(Modifier.width(124.dp).springClick(onClick = onClick)) {
        PdfThumbnail(
            doc,
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.74f)
                .dropShadow(RoundedCornerShape(16.dp), Shadow(radius = 12.dp, color = colors.shadow, offset = DpOffset(0.dp, 5.dp)))
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, colors.divider, RoundedCornerShape(16.dp)),
            widthPx = 300,
        )
        Spacer(Modifier.height(8.dp))
        Text(doc.displayName.removeSuffix(".pdf"), style = AppTheme.type.labelSmall, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(pagesText(doc.pageCount), style = AppTheme.type.labelSmall, color = colors.textTertiary)
    }
}

@Composable
private fun UpcomingCard(state: DashboardState, vm: CourseDashboardViewModel, course: CourseEntity) {
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Demnächst") {
            TextAction("Alle Termine", { actions.openCourseLessons(course.id) }, icon = Icons.AutoMirrored.Rounded.ArrowForward)
        }
        Spacer(Modifier.height(12.dp))
        if (state.upcoming.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (state.next == null) "Keine geplanten Termine." else "Keine weiteren Termine geplant.",
                    style = AppTheme.type.body, color = colors.textSecondary, modifier = Modifier.weight(1f),
                )
                GlassButton("Termin", { actions.newLesson(course.id) }, icon = Icons.Rounded.EventAvailable, compact = true)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.upcoming.forEach { item ->
                    LessonRow(
                        item,
                        onClick = { actions.openLesson(item.lesson.id) },
                        onToggleDone = { vm.setStatus(item.lesson.id, item.lesson.status.toggledDone()) },
                    )
                }
            }
        }
    }
}
