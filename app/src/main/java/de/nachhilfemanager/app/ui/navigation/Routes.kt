package de.nachhilfemanager.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object CalendarRoute
@Serializable object SubjectsRoute
@Serializable object MaterialsRoute
@Serializable object SettingsRoute

@Serializable data class LessonRoute(val id: Long)
@Serializable data class SubjectDetailRoute(val id: Long)
@Serializable data class CourseLessonsRoute(val courseId: Long)
@Serializable object ManageCoursesRoute
@Serializable object StorageRoute

/** Öffnet eine oder mehrere PDFs (kommagetrennte IDs) im Reader. */
@Serializable data class ReaderRoute(val ids: String, val index: Int = 0) {
    val idList: List<Long> get() = ids.split(',').mapNotNull { it.trim().toLongOrNull() }

    companion object {
        fun of(ids: List<Long>, index: Int = 0) = ReaderRoute(ids.joinToString(","), index.coerceIn(0, (ids.size - 1).coerceAtLeast(0)))
    }
}
