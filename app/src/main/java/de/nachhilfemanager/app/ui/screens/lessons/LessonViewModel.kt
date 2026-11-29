package de.nachhilfemanager.app.ui.screens.lessons

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.nachhilfemanager.app.data.db.LessonEntity
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.di.AppContainer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

enum class SaveState { Idle, Pending, Saved }

@OptIn(ExperimentalCoroutinesApi::class)
class LessonViewModel(private val c: AppContainer, val lessonId: Long) : ViewModel() {

    val details: StateFlow<LessonWithDetails?> = c.lessons.details(lessonId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val courseIdFlow = details.filterNotNull().map { it.lesson.courseId }.distinctUntilChanged()

    val courseStudents = courseIdFlow.flatMapLatest { c.courses.students(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val courseSubjects = courseIdFlow.flatMapLatest { c.courses.subjects(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allSubjects = c.subjects.subjects.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val library = c.documents.documents.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Textfelder als Compose-State (synchron, kein Cursor-Springen)
    var topic by mutableStateOf("")
        private set
    var content by mutableStateOf("")
        private set
    var notes by mutableStateOf("")
        private set
    var loaded by mutableStateOf(false)
        private set
    var saveState by mutableStateOf(SaveState.Idle)
        private set
    var deleted by mutableStateOf(false)
        private set

    private val writeLock = Mutex()
    private var saveJob: Job? = null
    private var dirty = false

    init {
        viewModelScope.launch {
            val d = details.filterNotNull().first()
            topic = d.lesson.topic
            content = d.lesson.content
            notes = d.lesson.notes
            loaded = true
        }
    }

    fun onTopic(v: String) { topic = v; scheduleSave() }
    fun onContent(v: String) { content = v; scheduleSave() }
    fun onNotes(v: String) { notes = v; scheduleSave() }

    private fun scheduleSave() {
        if (!loaded) return
        dirty = true
        saveState = SaveState.Pending
        saveJob?.cancel()
        // App-weiter Scope: Speichern läuft auch weiter, wenn der Screen verlassen wird.
        saveJob = c.appScope.launch {
            delay(450)
            persistText()
        }
    }

    private suspend fun persistText() {
        if (!dirty) return
        writeLock.withLock {
            val current = c.lessons.get(lessonId) ?: return
            val t = topic; val ct = content; val n = notes
            if (current.topic != t || current.content != ct || current.notes != n) {
                c.lessons.update(current.copy(topic = t, content = ct, notes = n))
            }
            dirty = false
        }
        saveState = SaveState.Saved
    }

    /** Sofort speichern (z. B. wenn die App in den Hintergrund geht). */
    fun flush() {
        if (!dirty) return
        saveJob?.cancel()
        c.appScope.launch { persistText() }
    }

    private fun modify(block: (LessonEntity) -> LessonEntity) {
        c.appScope.launch {
            writeLock.withLock {
                val current = c.lessons.get(lessonId) ?: return@withLock
                c.lessons.update(block(current))
            }
        }
    }

    fun setDate(date: LocalDate) = modify { it.copy(date = date.toEpochDay()) }

    fun setTimes(start: Int, end: Int) = modify {
        val s = start.coerceIn(0, 24 * 60 - 2)
        it.copy(startMinute = s, endMinute = end.coerceIn(s + 1, 24 * 60 - 1))
    }

    fun setStart(start: Int) = modify {
        val dur = (it.endMinute - it.startMinute).coerceAtLeast(15)
        val s = start.coerceIn(0, 24 * 60 - 2)
        it.copy(startMinute = s, endMinute = (s + dur).coerceAtMost(24 * 60 - 1))
    }

    fun setEnd(end: Int) = modify { if (end > it.startMinute) it.copy(endMinute = end.coerceAtMost(24 * 60 - 1)) else it }

    fun setSubject(id: Long?) = modify { it.copy(subjectId = id) }

    fun setStatus(status: LessonStatus) = modify { it.copy(status = status) }

    fun toggleStudent(studentId: Long) {
        c.appScope.launch {
            val ids = c.lessons.studentIds(lessonId).toMutableSet()
            if (!ids.add(studentId)) ids.remove(studentId)
            c.lessons.setStudents(lessonId, ids)
        }
    }

    fun attach(documentId: Long) { viewModelScope.launch { c.documents.linkToLesson(documentId, lessonId) } }
    fun detach(documentId: Long) { viewModelScope.launch { c.documents.unlinkFromLesson(documentId, lessonId) } }

    suspend fun duplicate(date: LocalDate, copyMaterials: Boolean): Long {
        flush()
        return c.lessons.duplicate(lessonId, date, copyMaterials)
    }

    fun delete(onDone: () -> Unit) {
        saveJob?.cancel()
        dirty = false
        deleted = true
        c.appScope.launch {
            c.lessons.delete(lessonId)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { onDone() }
        }
    }

    override fun onCleared() {
        if (!deleted) flush()
        super.onCleared()
    }
}
