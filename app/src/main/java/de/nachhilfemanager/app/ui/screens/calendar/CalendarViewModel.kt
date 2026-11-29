package de.nachhilfemanager.app.ui.screens.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.di.AppContainer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class CalMode(val label: String) { Month("Monat"), Week("Woche"), Day("Tag"), List("Liste") }

fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
fun LocalDate.monthGridStart(): LocalDate = withDayOfMonth(1).weekStart()

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(private val c: AppContainer, defaultCourseId: Long?) : ViewModel() {
    val mode = MutableStateFlow(CalMode.Month)
    val selected = MutableStateFlow(LocalDate.now())
    val courseFilter = MutableStateFlow(defaultCourseId)

    val courses = c.courses.courses.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val lessons: StateFlow<List<LessonWithDetails>> = combine(mode, selected, courseFilter) { m, d, cf -> Triple(m, d, cf) }
        .flatMapLatest { (m, d, cf) ->
            when (m) {
                CalMode.Month -> c.lessons.range(d.monthGridStart(), d.monthGridStart().plusDays(41), cf)
                CalMode.Week -> c.lessons.range(d.weekStart(), d.weekStart().plusDays(6), cf)
                CalMode.Day -> c.lessons.range(d, d, cf)
                CalMode.List -> c.lessons.all.map { all -> if (cf == null) all else all.filter { it.lesson.courseId == cf } }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun shift(direction: Int) {
        val d = selected.value
        selected.value = when (mode.value) {
            CalMode.Month -> d.plusMonths(direction.toLong())
            CalMode.Week -> d.plusWeeks(direction.toLong())
            CalMode.Day -> d.plusDays(direction.toLong())
            CalMode.List -> d
        }
    }

    fun toggleDone(item: LessonWithDetails) {
        viewModelScope.launch {
            c.lessons.setStatus(item.lesson.id, if (item.lesson.status == LessonStatus.DONE) LessonStatus.PLANNED else LessonStatus.DONE)
        }
    }
}
