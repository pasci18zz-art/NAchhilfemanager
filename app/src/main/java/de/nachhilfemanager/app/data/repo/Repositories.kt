package de.nachhilfemanager.app.data.repo

import android.net.Uri
import androidx.room.withTransaction
import de.nachhilfemanager.app.data.db.AppDatabase
import de.nachhilfemanager.app.data.db.CourseDocumentCrossRef
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.data.db.DocumentWithLinks
import de.nachhilfemanager.app.data.db.LessonDocumentCrossRef
import de.nachhilfemanager.app.data.db.LessonEntity
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.data.db.StudentEntity
import de.nachhilfemanager.app.data.db.SubjectEntity
import de.nachhilfemanager.app.data.files.AnnotationStore
import de.nachhilfemanager.app.data.files.PdfFileStore
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class CourseRepository(private val db: AppDatabase) {
    private val dao = db.courseDao()
    private val students = db.studentDao()

    val courses: Flow<List<CourseEntity>> = dao.observeAll()
    fun course(id: Long): Flow<CourseEntity?> = dao.observe(id)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun all() = dao.getAll()
    fun subjects(courseId: Long): Flow<List<SubjectEntity>> = dao.observeSubjects(courseId)
    val courseSubjectLinks = dao.observeAllCourseSubjects()
    suspend fun subjectIds(courseId: Long) = dao.subjectIds(courseId)

    /** Legt einen Kurs inkl. Fächern und Schülern an und gibt die neue ID zurück. */
    suspend fun create(course: CourseEntity, subjectIds: Collection<Long>, studentNames: List<String>): Long =
        db.withTransaction {
            val id = dao.insert(course.copy(id = 0, sortOrder = dao.maxSortOrder() + 1))
            dao.setSubjects(id, subjectIds)
            studentNames.map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                students.insert(StudentEntity(courseId = id, name = it))
            }
            id
        }

    suspend fun update(course: CourseEntity, subjectIds: Collection<Long>) = db.withTransaction {
        dao.update(course)
        dao.setSubjects(course.id, subjectIds)
    }

    suspend fun update(course: CourseEntity) = dao.update(course)

    /** Löscht Kurs, Schüler und Termine. PDF-Dateien bleiben in der Materialbibliothek erhalten. */
    suspend fun delete(id: Long) = dao.delete(id)

    fun students(courseId: Long): Flow<List<StudentEntity>> = students.observeForCourse(courseId)
    val allStudents: Flow<List<StudentEntity>> = students.observeAll()
    suspend fun studentsOf(courseId: Long) = students.getForCourse(courseId)
    suspend fun addStudent(courseId: Long, name: String, note: String = ""): Long =
        students.insert(StudentEntity(courseId = courseId, name = name.trim(), note = note.trim()))
    suspend fun updateStudent(student: StudentEntity) = students.update(student)
    suspend fun deleteStudent(id: Long) = students.delete(id)
}

class SubjectRepository(private val db: AppDatabase) {
    private val dao = db.subjectDao()

    val subjects: Flow<List<SubjectEntity>> = dao.observeAll()
    fun subject(id: Long) = dao.observe(id)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun all() = dao.getAll()

    suspend fun create(name: String, color: Int, iconKey: String): Long =
        dao.insert(SubjectEntity(name = name.trim(), colorArgb = color, iconKey = iconKey, sortOrder = dao.maxSortOrder() + 1))

    suspend fun update(subject: SubjectEntity) = dao.update(subject.copy(name = subject.name.trim()))

    /** Termine und Materialien bleiben erhalten, verlieren aber die Fachzuordnung. */
    suspend fun delete(id: Long) = dao.delete(id)

    /** Atomar (Transaktion), damit gleichzeitige Aufrufe keine doppelten Fächer erzeugen. */
    suspend fun seedDefaultsIfEmpty() = db.withTransaction {
        if (dao.count() > 0) return@withTransaction
        dao.insertAll(
            DefaultSubjects.mapIndexed { i, (name, color, icon) ->
                SubjectEntity(name = name, colorArgb = color, iconKey = icon, sortOrder = i)
            },
        )
    }

    companion object {
        val DefaultSubjects = listOf(
            Triple("Mathematik", 0xFF3D7BF0.toInt(), "calculate"),
            Triple("Deutsch", 0xFFE5484D.toInt(), "edit_note"),
            Triple("Englisch", 0xFFF28C28.toInt(), "menu_book"),
            Triple("Physik", 0xFF8E5CF0.toInt(), "atom"),
            Triple("Chemie", 0xFF1EA5A5.toInt(), "science"),
            Triple("Biologie", 0xFF3FB66B.toInt(), "eco"),
            Triple("Geschichte", 0xFFB07A3B.toInt(), "history_edu"),
            Triple("Informatik", 0xFF5B5FE8.toInt(), "computer"),
        )
    }
}

class LessonRepository(private val db: AppDatabase) {
    private val dao = db.lessonDao()
    private val docs = db.documentDao()

    val all: Flow<List<LessonWithDetails>> = dao.observeAll()
    fun forCourse(courseId: Long) = dao.observeForCourse(courseId)
    fun forSubject(subjectId: Long) = dao.observeForSubject(subjectId)
    fun range(from: LocalDate, to: LocalDate, courseId: Long?) =
        dao.observeRange(from.toEpochDay(), to.toEpochDay(), courseId)
    fun details(id: Long) = dao.observeDetails(id)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun studentIds(lessonId: Long) = dao.studentIds(lessonId)

    suspend fun create(lesson: LessonEntity, studentIds: Collection<Long>): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val id = dao.insert(lesson.copy(id = 0, createdAt = now, updatedAt = now))
        dao.setStudents(id, studentIds)
        id
    }

    suspend fun update(lesson: LessonEntity) = dao.update(lesson.copy(updatedAt = System.currentTimeMillis()))

    suspend fun setStudents(lessonId: Long, studentIds: Collection<Long>) = dao.setStudents(lessonId, studentIds)

    suspend fun setStatus(lessonId: Long, status: LessonStatus) {
        val l = dao.get(lessonId) ?: return
        update(l.copy(status = status))
    }

    /** Löscht nur den Termin und seine Verknüpfungen – PDF-Dateien bleiben in den Materialien. */
    suspend fun delete(id: Long) = dao.delete(id)

    /**
     * Dupliziert einen Termin (z. B. für wöchentliche Stunden). Inhalte der Dokumentation werden
     * nicht kopiert, Schüler, Fach, Uhrzeit und Materialien schon.
     */
    suspend fun duplicate(id: Long, newDate: LocalDate, copyMaterials: Boolean = true): Long = db.withTransaction {
        val src = dao.get(id) ?: error("Termin nicht gefunden")
        val newId = dao.insert(
            src.copy(
                id = 0,
                date = newDate.toEpochDay(),
                content = "",
                notes = "",
                status = LessonStatus.PLANNED,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
            ),
        )
        dao.setStudents(newId, dao.studentIds(id))
        if (copyMaterials) {
            dao.documentIds(id).forEach { docs.linkLesson(LessonDocumentCrossRef(newId, it)) }
        }
        newId
    }
}

sealed interface ImportResult {
    data class Imported(val document: DocumentEntity) : ImportResult
    data class Duplicate(val document: DocumentEntity) : ImportResult
    data class Failed(val name: String, val message: String) : ImportResult
}

class DocumentRepository(
    private val db: AppDatabase,
    private val files: PdfFileStore,
    private val annotations: AnnotationStore,
) {
    private val dao = db.documentDao()

    val documents: Flow<List<DocumentWithLinks>> = dao.observeAllWithLinks()
    fun document(id: Long) = dao.observe(id)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun getMany(ids: List<Long>) = dao.getMany(ids)
    fun fileOf(doc: DocumentEntity) = files.fileFor(doc.fileName)

    /**
     * Importiert eine PDF dauerhaft in den App-Speicher. Identische Dateien (gleiche Prüfsumme)
     * werden nicht doppelt gespeichert, sondern wiederverwendet.
     */
    suspend fun import(uri: Uri, subjectId: Long? = null): ImportResult {
        val copied = try {
            files.copyIn(uri)
        } catch (t: Throwable) {
            return ImportResult.Failed(uri.lastPathSegment ?: "Datei", t.message ?: "Unbekannter Fehler")
        }
        val existing = dao.findByHash(copied.sha256)
        if (existing != null && files.fileFor(existing.fileName).exists()) {
            files.discard(copied)
            return ImportResult.Duplicate(existing)
        }
        val fileName = files.commit(copied)
        val doc = DocumentEntity(
            displayName = copied.displayName,
            fileName = fileName,
            sizeBytes = copied.sizeBytes,
            pageCount = copied.pageCount,
            sha256 = copied.sha256,
            subjectId = subjectId,
        )
        val id = dao.insert(doc)
        return ImportResult.Imported(doc.copy(id = id))
    }

    suspend fun linkToCourse(documentId: Long, courseId: Long) =
        dao.linkCourse(CourseDocumentCrossRef(courseId, documentId))

    suspend fun unlinkFromCourse(documentId: Long, courseId: Long) = dao.unlinkCourse(courseId, documentId)

    suspend fun linkToLesson(documentId: Long, lessonId: Long) =
        dao.linkLesson(LessonDocumentCrossRef(lessonId, documentId))

    suspend fun unlinkFromLesson(documentId: Long, lessonId: Long) = dao.unlinkLesson(lessonId, documentId)

    suspend fun rename(doc: DocumentEntity, newName: String) {
        val clean = newName.trim().ifEmpty { return }
        dao.update(doc.copy(displayName = if (clean.lowercase().endsWith(".pdf")) clean else "$clean.pdf"))
    }

    suspend fun setSubject(doc: DocumentEntity, subjectId: Long?) = dao.update(doc.copy(subjectId = subjectId))

    suspend fun markOpened(id: Long, page: Int) = dao.markOpened(id, System.currentTimeMillis(), page)
    suspend fun setLastPage(id: Long, page: Int) = dao.setLastPage(id, page)

    suspend fun usageCount(id: Long) = dao.usageCount(id)

    /** Löscht die PDF endgültig inkl. Annotationen und aller Verknüpfungen. */
    suspend fun deletePermanently(doc: DocumentEntity) {
        dao.delete(doc.id)
        files.delete(doc.fileName)
        annotations.delete(doc.id)
    }

    fun storageBytes(): Long = files.totalSize() + annotations.totalSize()
}
