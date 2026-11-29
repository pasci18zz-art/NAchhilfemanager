package de.nachhilfemanager.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.data.repo.ImportResult
import de.nachhilfemanager.app.data.settings.AppSettings
import de.nachhilfemanager.app.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Zustand eines laufenden/abgeschlossenen PDF-Imports (z. B. über "Teilen"). */
data class ImportSession(
    val total: Int,
    val done: Int = 0,
    val imported: List<DocumentEntity> = emptyList(),
    val duplicates: List<DocumentEntity> = emptyList(),
    val failed: List<String> = emptyList(),
    /** Optional vorbelegte Zuordnung (z. B. Import direkt in einen Termin). */
    val presetCourseId: Long? = null,
    val presetLessonId: Long? = null,
    /** Bei Import aus der App selbst wird direkt zugeordnet, ohne Nachfrage. */
    val autoAssign: Boolean = false,
) {
    val finished: Boolean get() = done >= total
    val documents: List<DocumentEntity> get() = imported + duplicates
}

class MainViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings?> = container.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val courses: StateFlow<List<CourseEntity>?> = container.courses.courses
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Der aktuell ausgewählte (zuletzt geöffnete) Kurs. */
    val currentCourse: StateFlow<CourseEntity?> = combine(courses, settings) { list, s ->
        if (list == null || s == null) return@combine null
        list.firstOrNull { it.id == s.lastCourseId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val ready: StateFlow<Boolean> = combine(courses, settings) { c, s -> c != null && s != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun selectCourse(id: Long) {
        viewModelScope.launch { container.settings.setLastCourseId(id) }
    }

    // -----------------------------------------------------------------------------------------
    // Import
    // -----------------------------------------------------------------------------------------

    private val _import = MutableStateFlow<ImportSession?>(null)
    val import: StateFlow<ImportSession?> = _import.asStateFlow()

    /**
     * Startet den Import sofort (Dateien werden unmittelbar dauerhaft kopiert, da
     * Leseberechtigungen geteilter Dateien nur kurz gültig sind).
     */
    fun importUris(uris: List<Uri>, presetCourseId: Long? = null, presetLessonId: Long? = null, autoAssign: Boolean = false) {
        if (uris.isEmpty()) return
        _import.value = ImportSession(uris.size, presetCourseId = presetCourseId, presetLessonId = presetLessonId, autoAssign = autoAssign)
        container.appScope.launch {
            for (uri in uris) {
                val r = container.documents.import(uri)
                if (autoAssign) {
                    val doc = when (r) {
                        is ImportResult.Imported -> r.document
                        is ImportResult.Duplicate -> r.document
                        is ImportResult.Failed -> null
                    }
                    if (doc != null) {
                        presetLessonId?.let { container.documents.linkToLesson(doc.id, it) }
                        if (presetLessonId == null) presetCourseId?.let { container.documents.linkToCourse(doc.id, it) }
                    }
                }
                _import.update { s ->
                    s ?: return@update null
                    when (r) {
                        is ImportResult.Imported -> s.copy(done = s.done + 1, imported = s.imported + r.document)
                        is ImportResult.Duplicate -> s.copy(done = s.done + 1, duplicates = s.duplicates + r.document)
                        is ImportResult.Failed -> s.copy(done = s.done + 1, failed = s.failed + "${r.name}: ${r.message}")
                    }
                }
            }
        }
    }

    fun clearImport() { _import.value = null }

    /** Ordnet importierte Dokumente einem Kurs/Termin/Fach zu. */
    fun assignImported(docs: List<DocumentEntity>, courseId: Long?, lessonId: Long?, subjectId: Long?) {
        container.appScope.launch {
            for (d in docs) {
                if (courseId != null && lessonId == null) container.documents.linkToCourse(d.id, courseId)
                if (lessonId != null) container.documents.linkToLesson(d.id, lessonId)
                if (subjectId != null) container.documents.setSubject(d, subjectId)
            }
        }
        _import.value = null
    }

    val hasCourses: StateFlow<Boolean> = courses.map { !it.isNullOrEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
}
