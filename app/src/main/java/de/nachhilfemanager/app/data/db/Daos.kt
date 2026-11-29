package de.nachhilfemanager.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses ORDER BY sortOrder, name COLLATE NOCASE")
    fun observeAll(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses ORDER BY sortOrder, name COLLATE NOCASE")
    suspend fun getAll(): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE id = :id")
    fun observe(id: Long): Flow<CourseEntity?>

    @Query("SELECT * FROM courses WHERE id = :id")
    suspend fun get(id: Long): CourseEntity?

    @Insert
    suspend fun insert(course: CourseEntity): Long

    @Update
    suspend fun update(course: CourseEntity)

    @Query("DELETE FROM courses WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM courses")
    suspend fun maxSortOrder(): Int

    @Query("SELECT subjectId FROM course_subjects WHERE courseId = :courseId")
    suspend fun subjectIds(courseId: Long): List<Long>

    @Query(
        "SELECT s.* FROM subjects s INNER JOIN course_subjects cs ON cs.subjectId = s.id " +
            "WHERE cs.courseId = :courseId ORDER BY s.sortOrder, s.name COLLATE NOCASE",
    )
    fun observeSubjects(courseId: Long): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM course_subjects")
    fun observeAllCourseSubjects(): Flow<List<CourseSubjectCrossRef>>

    @Query("DELETE FROM course_subjects WHERE courseId = :courseId")
    suspend fun clearSubjects(courseId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCourseSubjects(refs: List<CourseSubjectCrossRef>)

    @Transaction
    suspend fun setSubjects(courseId: Long, subjectIds: Collection<Long>) {
        clearSubjects(courseId)
        insertCourseSubjects(subjectIds.map { CourseSubjectCrossRef(courseId, it) })
    }
}

@Dao
interface StudentDao {
    @Query("SELECT * FROM students WHERE courseId = :courseId ORDER BY name COLLATE NOCASE")
    fun observeForCourse(courseId: Long): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students WHERE courseId = :courseId ORDER BY name COLLATE NOCASE")
    suspend fun getForCourse(courseId: Long): List<StudentEntity>

    @Insert
    suspend fun insert(student: StudentEntity): Long

    @Update
    suspend fun update(student: StudentEntity)

    @Query("DELETE FROM students WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SubjectDao {
    @Query("SELECT * FROM subjects ORDER BY sortOrder, name COLLATE NOCASE")
    fun observeAll(): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects ORDER BY sortOrder, name COLLATE NOCASE")
    suspend fun getAll(): List<SubjectEntity>

    @Query("SELECT * FROM subjects WHERE id = :id")
    fun observe(id: Long): Flow<SubjectEntity?>

    @Query("SELECT * FROM subjects WHERE id = :id")
    suspend fun get(id: Long): SubjectEntity?

    @Insert
    suspend fun insert(subject: SubjectEntity): Long

    @Insert
    suspend fun insertAll(subjects: List<SubjectEntity>)

    @Update
    suspend fun update(subject: SubjectEntity)

    @Query("DELETE FROM subjects WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM subjects")
    suspend fun maxSortOrder(): Int

    @Query("SELECT COUNT(*) FROM subjects")
    suspend fun count(): Int
}

@Dao
interface LessonDao {
    @Transaction
    @Query("SELECT * FROM lessons WHERE courseId = :courseId ORDER BY date, startMinute")
    fun observeForCourse(courseId: Long): Flow<List<LessonWithDetails>>

    @Transaction
    @Query("SELECT * FROM lessons ORDER BY date, startMinute")
    fun observeAll(): Flow<List<LessonWithDetails>>

    @Transaction
    @Query("SELECT * FROM lessons WHERE subjectId = :subjectId ORDER BY date DESC, startMinute DESC")
    fun observeForSubject(subjectId: Long): Flow<List<LessonWithDetails>>

    @Transaction
    @Query(
        "SELECT * FROM lessons WHERE date BETWEEN :fromDay AND :toDay " +
            "AND (:courseId IS NULL OR courseId = :courseId) ORDER BY date, startMinute",
    )
    fun observeRange(fromDay: Long, toDay: Long, courseId: Long?): Flow<List<LessonWithDetails>>

    @Transaction
    @Query("SELECT * FROM lessons WHERE id = :id")
    fun observeDetails(id: Long): Flow<LessonWithDetails?>

    @Query("SELECT * FROM lessons WHERE id = :id")
    suspend fun get(id: Long): LessonEntity?

    @Insert
    suspend fun insert(lesson: LessonEntity): Long

    @Update
    suspend fun update(lesson: LessonEntity)

    @Query("DELETE FROM lessons WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT studentId FROM lesson_students WHERE lessonId = :lessonId")
    suspend fun studentIds(lessonId: Long): List<Long>

    @Query("DELETE FROM lesson_students WHERE lessonId = :lessonId")
    suspend fun clearStudents(lessonId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLessonStudents(refs: List<LessonStudentCrossRef>)

    @Transaction
    suspend fun setStudents(lessonId: Long, studentIds: Collection<Long>) {
        clearStudents(lessonId)
        insertLessonStudents(studentIds.map { LessonStudentCrossRef(lessonId, it) })
    }

    @Query("SELECT documentId FROM lesson_documents WHERE lessonId = :lessonId")
    suspend fun documentIds(lessonId: Long): List<Long>
}

@Dao
interface DocumentDao {
    @Transaction
    @Query("SELECT * FROM documents ORDER BY COALESCE(lastOpenedAt, importedAt) DESC")
    fun observeAllWithLinks(): Flow<List<DocumentWithLinks>>

    @Query("SELECT * FROM documents ORDER BY displayName COLLATE NOCASE")
    suspend fun getAll(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun get(id: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observe(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id IN (:ids)")
    suspend fun getMany(ids: List<Long>): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE sha256 = :hash LIMIT 1")
    suspend fun findByHash(hash: String): DocumentEntity?

    @Insert
    suspend fun insert(doc: DocumentEntity): Long

    @Update
    suspend fun update(doc: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE documents SET lastOpenedAt = :time, lastPage = :page WHERE id = :id")
    suspend fun markOpened(id: Long, time: Long, page: Int)

    @Query("UPDATE documents SET lastPage = :page WHERE id = :id")
    suspend fun setLastPage(id: Long, page: Int)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun linkCourse(ref: CourseDocumentCrossRef)

    @Query("DELETE FROM course_documents WHERE courseId = :courseId AND documentId = :documentId")
    suspend fun unlinkCourse(courseId: Long, documentId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun linkLesson(ref: LessonDocumentCrossRef)

    @Query("DELETE FROM lesson_documents WHERE lessonId = :lessonId AND documentId = :documentId")
    suspend fun unlinkLesson(lessonId: Long, documentId: Long)

    @Query(
        "SELECT (SELECT COUNT(*) FROM course_documents WHERE documentId = :id) + " +
            "(SELECT COUNT(*) FROM lesson_documents WHERE documentId = :id)",
    )
    suspend fun usageCount(id: Long): Int
}

/** Roh-Zugriff für Backup/Wiederherstellung. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM courses") suspend fun courses(): List<CourseEntity>
    @Query("SELECT * FROM students") suspend fun students(): List<StudentEntity>
    @Query("SELECT * FROM subjects") suspend fun subjects(): List<SubjectEntity>
    @Query("SELECT * FROM course_subjects") suspend fun courseSubjects(): List<CourseSubjectCrossRef>
    @Query("SELECT * FROM lessons") suspend fun lessons(): List<LessonEntity>
    @Query("SELECT * FROM lesson_students") suspend fun lessonStudents(): List<LessonStudentCrossRef>
    @Query("SELECT * FROM documents") suspend fun documents(): List<DocumentEntity>
    @Query("SELECT * FROM course_documents") suspend fun courseDocuments(): List<CourseDocumentCrossRef>
    @Query("SELECT * FROM lesson_documents") suspend fun lessonDocuments(): List<LessonDocumentCrossRef>

    @Insert suspend fun insertCourses(items: List<CourseEntity>)
    @Insert suspend fun insertStudents(items: List<StudentEntity>)
    @Insert suspend fun insertSubjects(items: List<SubjectEntity>)
    @Insert suspend fun insertCourseSubjects(items: List<CourseSubjectCrossRef>)
    @Insert suspend fun insertLessons(items: List<LessonEntity>)
    @Insert suspend fun insertLessonStudents(items: List<LessonStudentCrossRef>)
    @Insert suspend fun insertDocuments(items: List<DocumentEntity>)
    @Insert suspend fun insertCourseDocuments(items: List<CourseDocumentCrossRef>)
    @Insert suspend fun insertLessonDocuments(items: List<LessonDocumentCrossRef>)

    @Query("DELETE FROM lesson_documents") suspend fun clearLessonDocuments()
    @Query("DELETE FROM course_documents") suspend fun clearCourseDocuments()
    @Query("DELETE FROM lesson_students") suspend fun clearLessonStudents()
    @Query("DELETE FROM course_subjects") suspend fun clearCourseSubjects()
    @Query("DELETE FROM lessons") suspend fun clearLessons()
    @Query("DELETE FROM students") suspend fun clearStudents()
    @Query("DELETE FROM documents") suspend fun clearDocuments()
    @Query("DELETE FROM courses") suspend fun clearCourses()
    @Query("DELETE FROM subjects") suspend fun clearSubjects()
}
