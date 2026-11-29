package de.nachhilfemanager.app.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import kotlinx.serialization.Serializable

/** Ein Nachhilfe- oder Förderkurs – die zentrale Organisationseinheit der App. */
@Serializable
@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val colorArgb: Int,
    val iconKey: String,
    /** Dekorative Darstellung im Kurskopf (Muster-Index). */
    val coverStyle: Int = 0,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "students",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("courseId")],
)
data class StudentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val name: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorArgb: Int,
    val iconKey: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "course_subjects",
    primaryKeys = ["courseId", "subjectId"],
    foreignKeys = [
        ForeignKey(CourseEntity::class, ["id"], ["courseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SubjectEntity::class, ["id"], ["subjectId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("subjectId")],
)
data class CourseSubjectCrossRef(
    val courseId: Long,
    val subjectId: Long,
)

enum class LessonStatus { PLANNED, DONE, CANCELLED }

/** Ein Termin bzw. eine Unterrichtsstunde. */
@Serializable
@Entity(
    tableName = "lessons",
    foreignKeys = [
        ForeignKey(CourseEntity::class, ["id"], ["courseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SubjectEntity::class, ["id"], ["subjectId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("courseId"), Index("subjectId"), Index("date")],
)
data class LessonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long,
    val subjectId: Long? = null,
    /** Datum als Tage seit 1970-01-01 (LocalDate.toEpochDay). */
    val date: Long,
    /** Beginn in Minuten seit Mitternacht. */
    val startMinute: Int,
    /** Ende in Minuten seit Mitternacht. */
    val endMinute: Int,
    val topic: String = "",
    val content: String = "",
    val notes: String = "",
    val status: LessonStatus = LessonStatus.PLANNED,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "lesson_students",
    primaryKeys = ["lessonId", "studentId"],
    foreignKeys = [
        ForeignKey(LessonEntity::class, ["id"], ["lessonId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(StudentEntity::class, ["id"], ["studentId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("studentId")],
)
data class LessonStudentCrossRef(
    val lessonId: Long,
    val studentId: Long,
)

/** Eine importierte, lokal gespeicherte PDF-Datei. */
@Serializable
@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(SubjectEntity::class, ["id"], ["subjectId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("subjectId"), Index(value = ["sha256"])],
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    /** Dateiname innerhalb des internen Dokumentordners. */
    val fileName: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val sha256: String,
    val subjectId: Long? = null,
    val importedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long? = null,
    val lastPage: Int = 0,
)

@Serializable
@Entity(
    tableName = "course_documents",
    primaryKeys = ["courseId", "documentId"],
    foreignKeys = [
        ForeignKey(CourseEntity::class, ["id"], ["courseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(DocumentEntity::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("documentId")],
)
data class CourseDocumentCrossRef(
    val courseId: Long,
    val documentId: Long,
    val addedAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "lesson_documents",
    primaryKeys = ["lessonId", "documentId"],
    foreignKeys = [
        ForeignKey(LessonEntity::class, ["id"], ["lessonId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(DocumentEntity::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("documentId")],
)
data class LessonDocumentCrossRef(
    val lessonId: Long,
    val documentId: Long,
    val addedAt: Long = System.currentTimeMillis(),
)

// ---------------------------------------------------------------------------------------------
// Relationen
// ---------------------------------------------------------------------------------------------

data class LessonWithDetails(
    @Embedded val lesson: LessonEntity,
    @Relation(parentColumn = "subjectId", entityColumn = "id")
    val subject: SubjectEntity?,
    @Relation(parentColumn = "courseId", entityColumn = "id")
    val course: CourseEntity?,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(LessonStudentCrossRef::class, parentColumn = "lessonId", entityColumn = "studentId"),
    )
    val students: List<StudentEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(LessonDocumentCrossRef::class, parentColumn = "lessonId", entityColumn = "documentId"),
    )
    val documents: List<DocumentEntity>,
)

data class DocumentWithLinks(
    @Embedded val document: DocumentEntity,
    @Relation(parentColumn = "subjectId", entityColumn = "id")
    val subject: SubjectEntity?,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(CourseDocumentCrossRef::class, parentColumn = "documentId", entityColumn = "courseId"),
    )
    val courses: List<CourseEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(LessonDocumentCrossRef::class, parentColumn = "documentId", entityColumn = "lessonId"),
    )
    val lessons: List<LessonEntity>,
)
