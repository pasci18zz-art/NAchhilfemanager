package de.nachhilfemanager.app.ui.screens.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.BottomBarSpace
import de.nachhilfemanager.app.ui.components.CardShape
import de.nachhilfemanager.app.ui.components.Dot
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassCard
import de.nachhilfemanager.app.ui.components.GlassIconButton
import de.nachhilfemanager.app.ui.components.GlassKind
import de.nachhilfemanager.app.ui.components.IconTile
import de.nachhilfemanager.app.ui.components.SegmentedControl
import de.nachhilfemanager.app.ui.components.SelectChip
import de.nachhilfemanager.app.ui.components.glass
import de.nachhilfemanager.app.ui.components.pagePadding
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.screens.lessons.LessonFilter
import de.nachhilfemanager.app.ui.screens.lessons.LessonRow
import de.nachhilfemanager.app.ui.screens.lessons.lessonGroups
import de.nachhilfemanager.app.ui.screens.lessons.subjectColor
import de.nachhilfemanager.app.ui.theme.AppIcons
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.contentColor
import de.nachhilfemanager.app.ui.theme.readableOn
import de.nachhilfemanager.app.ui.theme.softFill
import de.nachhilfemanager.app.ui.util.WidthClass
import de.nachhilfemanager.app.ui.util.appViewModel
import de.nachhilfemanager.app.ui.util.dateValue
import de.nachhilfemanager.app.ui.util.formatLong
import de.nachhilfemanager.app.ui.util.formatMonthYear
import de.nachhilfemanager.app.ui.util.minutesToTime
import de.nachhilfemanager.app.ui.util.relativeDay
import de.nachhilfemanager.app.ui.util.timeRange
import de.nachhilfemanager.app.ui.util.weekdayShort
import de.nachhilfemanager.app.ui.util.widthClassOf
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.IsoFields

@Composable
fun CalendarScreen(defaultCourseId: Long?) {
    val vm = appViewModel(key = "calendar") { CalendarViewModel(it, defaultCourseId) }
    val mode by vm.mode.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val courseFilter by vm.courseFilter.collectAsStateWithLifecycle()
    val courses by vm.courses.collectAsStateWithLifecycle()
    val lessons by vm.lessons.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    var direction by remember { mutableIntStateOf(1) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = widthClassOf(maxWidth.value)
        val pad = pagePadding(width)
        val wide = width != WidthClass.Compact
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = pad)) {
            Spacer(Modifier.height(18.dp))
            // Kopfzeile
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(periodLabel(mode, selected), style = AppTheme.type.body, color = colors.textSecondary)
                    Text("Kalender", style = AppTheme.type.display, color = colors.textPrimary)
                }
                if (mode != CalMode.List) {
                    GlassIconButton(Icons.Rounded.ChevronLeft, "Zurück", { direction = -1; vm.shift(-1) }, size = 48.dp, tint = colors.textPrimary)
                    Spacer(Modifier.width(8.dp))
                    GlassIconButton(Icons.Rounded.ChevronRight, "Weiter", { direction = 1; vm.shift(1) }, size = 48.dp, tint = colors.textPrimary)
                    Spacer(Modifier.width(10.dp))
                    if (wide) {
                        GlassButton("Heute", { direction = if (LocalDate.now().isAfter(selected)) 1 else -1; vm.selected.value = LocalDate.now() }, icon = Icons.Rounded.Today)
                        Spacer(Modifier.width(10.dp))
                    }
                }
                AccentButton(if (wide) "Termin" else "Neu", { actions.newLesson(courseFilter, if (mode == CalMode.List) null else selected) }, icon = Icons.Rounded.Add)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SegmentedControl(
                    CalMode.entries.toList(), mode, { vm.mode.value = it }, { it.label },
                    Modifier.widthIn(max = 440.dp).then(if (wide) Modifier.width(420.dp) else Modifier.fillMaxWidth()),
                )
                if (wide) {
                    Spacer(Modifier.width(16.dp))
                    CourseFilterRow(courses, courseFilter, { vm.courseFilter.value = it }, Modifier.weight(1f))
                }
            }
            if (!wide) {
                Spacer(Modifier.height(10.dp))
                CourseFilterRow(courses, courseFilter, { vm.courseFilter.value = it }, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(16.dp))

            AnimatedContent(
                targetState = Triple(mode, periodKey(mode, selected), Unit),
                transitionSpec = {
                    if (initialState.first != targetState.first) {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                    } else {
                        (slideInHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { it / 4 * direction } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(200)) { -it / 4 * direction } + fadeOut(tween(150)))
                    }
                },
                label = "cal",
                modifier = Modifier.weight(1f),
            ) { (m, _, _) ->
                when (m) {
                    CalMode.Month -> MonthMode(vm, selected, lessons, wide)
                    CalMode.Week -> WeekMode(vm, selected, lessons, wide)
                    CalMode.Day -> DayMode(vm, selected, lessons, wide)
                    CalMode.List -> ListMode(vm, lessons, showCourse = courseFilter == null)
                }
            }
        }
    }
}

private fun periodKey(mode: CalMode, d: LocalDate): String = when (mode) {
    CalMode.Month -> "${d.year}-${d.monthValue}"
    CalMode.Week -> "${d.get(IsoFields.WEEK_BASED_YEAR)}-${d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
    CalMode.Day -> d.toString()
    CalMode.List -> "list"
}

private fun periodLabel(mode: CalMode, d: LocalDate): String = when (mode) {
    CalMode.Month -> d.formatMonthYear()
    CalMode.Week -> {
        val s = d.weekStart(); val e = s.plusDays(6)
        "KW ${d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}  ·  ${s.dayOfMonth}.${s.monthValue}. – ${e.dayOfMonth}.${e.monthValue}.${e.year}"
    }
    CalMode.Day -> d.formatLong()
    CalMode.List -> "Alle Termine chronologisch"
}

@Composable
private fun CourseFilterRow(courses: List<de.nachhilfemanager.app.data.db.CourseEntity>, selected: Long?, onSelect: (Long?) -> Unit, modifier: Modifier) {
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { SelectChip("Alle Kurse", selected == null, { onSelect(null) }) }
        items(courses, key = { it.id }) { c ->
            SelectChip(c.name, selected == c.id, { onSelect(if (selected == c.id) null else c.id) }, color = Color(c.colorArgb), icon = AppIcons.forKey(c.iconKey))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Monat
// ---------------------------------------------------------------------------------------------

@Composable
private fun MonthMode(vm: CalendarViewModel, selected: LocalDate, lessons: List<LessonWithDetails>, wide: Boolean) {
    val byDay = remember(lessons) { lessons.groupBy { it.lesson.date } }
    if (wide) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            MonthGrid(selected, byDay, true, { vm.selected.value = it }, Modifier.weight(1.75f).fillMaxHeight().padding(bottom = BottomBarSpace - 20.dp))
            DayAgenda(selected, byDay[selected.toEpochDay()].orEmpty(), vm, Modifier.weight(1f).fillMaxHeight().padding(bottom = BottomBarSpace - 20.dp))
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            MonthGrid(selected, byDay, false, { vm.selected.value = it }, Modifier.fillMaxWidth().height(420.dp))
            Spacer(Modifier.height(16.dp))
            DayAgenda(selected, byDay[selected.toEpochDay()].orEmpty(), vm, Modifier.fillMaxWidth(), scroll = false)
            Spacer(Modifier.height(BottomBarSpace))
        }
    }
}

@Composable
private fun MonthGrid(
    selected: LocalDate,
    byDay: Map<Long, List<LessonWithDetails>>,
    detailed: Boolean,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    val colors = AppTheme.colors
    val actions = LocalAppActions.current
    val accent = AppTheme.accent
    val start = selected.monthGridStart()
    val today = LocalDate.now()
    Column(modifier.glass(CardShape, GlassKind.Card).padding(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach {
                Text(it, style = AppTheme.type.labelSmall, color = colors.textTertiary, modifier = Modifier.weight(1f).padding(start = 8.dp))
            }
        }
        for (week in 0 until 6) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                for (dow in 0 until 7) {
                    val day = start.plusDays((week * 7 + dow).toLong())
                    val inMonth = day.month == selected.month
                    val isSel = day == selected
                    val isToday = day == today
                    val items = byDay[day.toEpochDay()].orEmpty()
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(3.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSel) accent.softFill(colors, 1.1f) else if (inMonth) colors.chipFill.copy(alpha = colors.chipFill.alpha * 0.6f) else Color.Transparent)
                            .then(if (isSel) Modifier.border(1.5.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp)) else Modifier)
                            .pointerInput(day) {
                                detectTapGestures(
                                    onTap = { onSelect(day) },
                                    onDoubleTap = { actions.newLesson(null, day) },
                                    onLongPress = { actions.newLesson(null, day) },
                                )
                            }
                            .padding(6.dp)
                            .alpha(if (inMonth) 1f else 0.4f),
                    ) {
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).background(if (isToday) accent else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                day.dayOfMonth.toString(),
                                style = AppTheme.type.label,
                                color = if (isToday) accent.contentColor() else colors.textPrimary,
                            )
                        }
                        if (detailed) {
                            Spacer(Modifier.height(3.dp))
                            items.take(3).forEach { item ->
                                val c = item.subjectColor(accent)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 3.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(c.softFill(colors, 1.4f))
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.width(3.dp).height(12.dp).clip(RoundedCornerShape(2.dp)).background(c))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "${minutesToTime(item.lesson.startMinute)} ${item.lesson.topic.ifBlank { item.subject?.name ?: "" }}",
                                        style = AppTheme.type.labelSmall,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textDecoration = if (item.lesson.status == LessonStatus.CANCELLED) TextDecoration.LineThrough else null,
                                    )
                                }
                            }
                            if (items.size > 3) Text("+${items.size - 3}", style = AppTheme.type.labelSmall, color = colors.textTertiary, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
                        } else if (items.isNotEmpty()) {
                            Spacer(Modifier.weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                items.take(4).forEach { Dot(it.subjectColor(accent), 6.dp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayAgenda(date: LocalDate, lessons: List<LessonWithDetails>, vm: CalendarViewModel, modifier: Modifier, scroll: Boolean = true) {
    val colors = AppTheme.colors
    val actions = LocalAppActions.current
    val sorted = lessons.sortedBy { it.lesson.startMinute }
    GlassCard(modifier, contentPadding = PaddingValues(20.dp)) {
        Text(relativeDay(date).uppercase(), style = AppTheme.type.labelSmall, color = colors.textTertiary)
        Text(date.formatLong(), style = AppTheme.type.title, color = colors.textPrimary)
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.then(if (scroll) Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (sorted.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Rounded.EventBusy, AppTheme.accent, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Keine Termine an diesem Tag.", style = AppTheme.type.body, color = colors.textSecondary)
                }
            }
            sorted.forEach { item ->
                LessonRow(item, { actions.openLesson(item.lesson.id) }, { vm.toggleDone(item) }, showCourse = true, showDate = false)
            }
            Spacer(Modifier.height(4.dp))
            GlassButton("Termin an diesem Tag", { actions.newLesson(vm.courseFilter.value, date) }, icon = Icons.Rounded.Add, compact = true)

        }
    }
}

// ---------------------------------------------------------------------------------------------
// Woche & Tag (Zeitraster)
// ---------------------------------------------------------------------------------------------

@Composable
private fun WeekMode(vm: CalendarViewModel, selected: LocalDate, lessons: List<LessonWithDetails>, wide: Boolean) {
    val days = (0..6).map { selected.weekStart().plusDays(it.toLong()) }
    TimeGrid(days, lessons, vm, Modifier.fillMaxSize(), compactHeader = !wide)
}

@Composable
private fun DayMode(vm: CalendarViewModel, selected: LocalDate, lessons: List<LessonWithDetails>, wide: Boolean) {
    if (wide) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            TimeGrid(listOf(selected), lessons, vm, Modifier.weight(1.4f).fillMaxHeight(), compactHeader = false)
            DayAgenda(selected, lessons, vm, Modifier.weight(1f).fillMaxHeight().padding(bottom = BottomBarSpace - 20.dp))
        }
    } else {
        TimeGrid(listOf(selected), lessons, vm, Modifier.fillMaxSize(), compactHeader = false)
    }
}

@Composable
private fun TimeGrid(days: List<LocalDate>, lessons: List<LessonWithDetails>, vm: CalendarViewModel, modifier: Modifier, compactHeader: Boolean) {
    val colors = AppTheme.colors
    val accent = AppTheme.accent
    val actions = LocalAppActions.current
    val firstLesson = lessons.minOfOrNull { it.lesson.startMinute } ?: (8 * 60)
    val lastLesson = lessons.maxOfOrNull { it.lesson.endMinute } ?: (18 * 60)
    val startHour = minOf(7, firstLesson / 60)
    val endHour = maxOf(21, (lastLesson + 59) / 60).coerceAtMost(24)
    val hourHeight: Dp = 64.dp
    val labelWidth: Dp = 52.dp
    val today = LocalDate.now()
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(Unit) {
        val target = ((firstLesson / 60 - startHour - 0.5f).coerceAtLeast(0f)) * with(density) { hourHeight.toPx() }
        scroll.scrollTo(target.toInt())
    }
    Column(modifier.glass(CardShape, GlassKind.Card).padding(top = 12.dp, start = 8.dp, end = 8.dp)) {
        // Tageskopf
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Spacer(Modifier.width(labelWidth))
            days.forEach { d ->
                val isToday = d == today
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).springClick { vm.selected.value = d; vm.mode.value = CalMode.Day }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(d.weekdayShort(), style = AppTheme.type.labelSmall, color = colors.textTertiary)
                    Box(Modifier.size(32.dp).clip(CircleShape).background(if (isToday) accent else Color.Transparent), contentAlignment = Alignment.Center) {
                        Text(d.dayOfMonth.toString(), style = AppTheme.type.titleSmall, color = if (isToday) accent.contentColor() else colors.textPrimary)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)) {
            val totalHeight = hourHeight * (endHour - startHour)
            Row(Modifier.fillMaxWidth().height(totalHeight + BottomBarSpace)) {
                // Uhrzeiten
                Box(Modifier.width(labelWidth).height(totalHeight)) {
                    for (h in startHour until endHour) {
                        Text(
                            "%02d:00".format(h), style = AppTheme.type.labelSmall, color = colors.textTertiary,
                            modifier = Modifier.offset(y = hourHeight * (h - startHour) - 7.dp).padding(start = 4.dp),
                        )
                    }
                }
                days.forEach { day ->
                    val dayLessons = lessons.filter { it.lesson.date == day.toEpochDay() }.sortedBy { it.lesson.startMinute }
                    val lanes = assignLanes(dayLessons)
                    BoxWithConstraints(
                        Modifier
                            .weight(1f)
                            .height(totalHeight)
                            .pointerInput(day, startHour) {
                                detectTapGestures { pos ->
                                    val minutes = (pos.y / hourHeight.toPx() * 60).toInt() + startHour * 60
                                    val rounded = (minutes / 30) * 30
                                    actions.newLesson(vm.courseFilter.value, day, rounded.coerceIn(0, 23 * 60))
                                }
                            },
                    ) {
                        // Stundenlinien
                        val lineColor = colors.divider
                        Canvas(Modifier.fillMaxSize()) {
                            val hp = hourHeight.toPx()
                            for (h in 0..(endHour - startHour)) {
                                drawLine(lineColor, Offset(0f, h * hp), Offset(size.width, h * hp), strokeWidth = 1f)
                            }
                            drawLine(lineColor, Offset(0f, 0f), Offset(0f, size.height), strokeWidth = 1f)
                        }
                        val colWidth = maxWidth
                        dayLessons.forEach { item ->
                            val (lane, laneCount) = lanes[item.lesson.id] ?: (0 to 1)
                            val top = hourHeight * ((item.lesson.startMinute - startHour * 60) / 60f)
                            val height = (hourHeight * ((item.lesson.endMinute - item.lesson.startMinute) / 60f)).coerceAtLeast(30.dp)
                            val laneW = colWidth / laneCount
                            TimeBlock(
                                item,
                                compact = compactHeader,
                                modifier = Modifier
                                    .offset(x = laneW * lane, y = top)
                                    .width(laneW)
                                    .height(height)
                                    .padding(horizontal = 3.dp, vertical = 1.dp),
                            ) { actions.openLesson(item.lesson.id) }
                        }
                        // Jetzt-Linie
                        if (day == today) {
                            val now = LocalTime.now()
                            val mins = now.hour * 60 + now.minute
                            if (mins in startHour * 60..endHour * 60) {
                                val y = hourHeight * ((mins - startHour * 60) / 60f)
                                Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(colors.danger))
                                Box(Modifier.offset(x = (-4).dp, y = y - 5.dp).size(10.dp).clip(CircleShape).background(colors.danger))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Verteilt überlappende Termine auf Spalten. Ergebnis: lessonId -> (Spalte, Spaltenanzahl). */
private fun assignLanes(items: List<LessonWithDetails>): Map<Long, Pair<Int, Int>> {
    val result = mutableMapOf<Long, Pair<Int, Int>>()
    var group = mutableListOf<LessonWithDetails>()
    var groupEnd = -1
    val laneEnds = mutableListOf<Int>()
    val laneOf = mutableMapOf<Long, Int>()
    fun flush() {
        val count = (group.maxOfOrNull { laneOf[it.lesson.id] ?: 0 } ?: 0) + 1
        group.forEach { result[it.lesson.id] = (laneOf[it.lesson.id] ?: 0) to count }
        group = mutableListOf(); laneEnds.clear()
    }
    for (it in items) {
        if (it.lesson.startMinute >= groupEnd && group.isNotEmpty()) flush()
        var lane = laneEnds.indexOfFirst { end -> end <= it.lesson.startMinute }
        if (lane == -1) { lane = laneEnds.size; laneEnds.add(it.lesson.endMinute) } else laneEnds[lane] = it.lesson.endMinute
        laneOf[it.lesson.id] = lane
        group.add(it)
        groupEnd = maxOf(groupEnd, it.lesson.endMinute)
    }
    if (group.isNotEmpty()) flush()
    return result
}

@Composable
private fun TimeBlock(item: LessonWithDetails, compact: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val c = item.subjectColor(AppTheme.accent)
    val done = item.lesson.status == LessonStatus.DONE
    val cancelled = item.lesson.status == LessonStatus.CANCELLED
    Row(
        modifier
            .springClick(pressedScale = 0.96f, onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .background(c.softFill(colors, if (done || cancelled) 1.0f else 1.8f))
            .border(1.dp, c.copy(alpha = if (done) 0.25f else 0.45f), RoundedCornerShape(12.dp))
            .alpha(if (cancelled) 0.55f else 1f),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(c))
        Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            Text(
                item.lesson.topic.ifBlank { item.subject?.name ?: "Stunde" },
                style = AppTheme.type.labelSmall, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textDecoration = if (cancelled) TextDecoration.LineThrough else null,
            )
            if (!compact) {
                Text(item.lesson.timeRange(), style = AppTheme.type.labelSmall, color = c.readableOn(colors), maxLines = 1)
                item.course?.let { Text(it.name, style = AppTheme.type.labelSmall, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (done) Text("✓ erledigt", style = AppTheme.type.labelSmall, color = colors.success, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Liste
// ---------------------------------------------------------------------------------------------

@Composable
private fun ListMode(vm: CalendarViewModel, lessons: List<LessonWithDetails>, showCourse: Boolean) {
    val actions = LocalAppActions.current
    var filter by rememberSaveable { mutableStateOf(LessonFilter.All) }
    val filtered = remember(lessons, filter) { lessons.filter { filter.matches(it.lesson.status) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomBarSpace)) {
        item {
            SegmentedControl(LessonFilter.entries.toList(), filter, { filter = it }, { it.label }, Modifier.widthIn(max = 560.dp).fillMaxWidth())
        }
        if (filtered.isEmpty()) {
            item {
                Text("Keine Termine gefunden.", style = AppTheme.type.body, color = AppTheme.colors.textSecondary, modifier = Modifier.padding(top = 24.dp))
            }
        }
        lessonGroups(filtered, showCourse = showCourse, onOpen = actions::openLesson, onToggle = vm::toggleDone)
    }
}
