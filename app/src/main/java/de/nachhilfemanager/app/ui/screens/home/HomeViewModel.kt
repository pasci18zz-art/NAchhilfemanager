package de.nachhilfemanager.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.data.db.DocumentWithLinks
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.data.db.StudentEntity
import de.nachhilfemanager.app.data.db.SubjectEntity
import de.nachhilfemanager.app.di.AppContainer
import de.nachhilfemanager.app.ui.util.endDateTime
import de.nachhilfemanager.app.ui.util.startDateTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime

data class DashboardState(
    val loaded: Boolean = false,
    val course: CourseEntity? = null,
    val students: List<StudentEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val lessons: List<LessonWithDetails> = emptyList(),
    val next: LessonWithDetails? = null,
    val last: LessonWithDetails? = null,
    val upcoming: List<LessonWithDetails> = emptyList(),
    val total: Int = 0,
    val done: Int = 0,
    val doneMinutes: Int = 0,
    val materials: List<DocumentEntity> = emptyList(),
)

fun List<DocumentWithLinks>.forCourse(courseId: Long): List<DocumentWithLinks> =
    filter { d -> d.courses.any { it.id == courseId } || d.lessons.any { it.courseId == courseId } }

class CourseDashboardViewModel(private val c: AppContainer, val courseId: Long) : ViewModel() {

    val state: StateFlow<DashboardState> = combine(
        c.courses.course(courseId),
        c.courses.students(courseId),
        c.courses.subjects(courseId),
        c.lessons.forCourse(courseId),
        c.documents.documents,
    ) { course, students, subjects, lessons, docs ->
        val now = LocalDateTime.now()
        val planned = lessons.filter { it.lesson.status == LessonStatus.PLANNED && !it.lesson.endDateTime().isBefore(now) }
            .sortedBy { it.lesson.startDateTime() }
        val past = lessons.filter { it.lesson.startDateTime().isBefore(now) && it.lesson.status != LessonStatus.CANCELLED }
            .sortedByDescending { it.lesson.startDateTime() }
        val done = lessons.filter { it.lesson.status == LessonStatus.DONE }
        DashboardState(
            loaded = true,
            course = course,
            students = students,
            subjects = subjects,
            lessons = lessons,
            next = planned.firstOrNull(),
            last = past.firstOrNull { it.lesson.status == LessonStatus.DONE } ?: past.firstOrNull(),
            upcoming = planned.drop(1).take(4),
            total = lessons.size,
            done = done.size,
            doneMinutes = done.sumOf { (it.lesson.endMinute - it.lesson.startMinute).coerceAtLeast(0) },
            materials = docs.forCourse(courseId)
                .sortedByDescending { it.document.lastOpenedAt ?: it.document.importedAt }
                .map { it.document }
                .take(12),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())

    fun setStatus(lessonId: Long, status: LessonStatus) {
        viewModelScope.launch { c.lessons.setStatus(lessonId, status) }
    }

    fun addStudent(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { c.courses.addStudent(courseId, name) }
    }

    fun updateStudent(student: StudentEntity) {
        viewModelScope.launch { c.courses.updateStudent(student) }
    }

    fun deleteStudent(id: Long) {
        viewModelScope.launch { c.courses.deleteStudent(id) }
    }
}
