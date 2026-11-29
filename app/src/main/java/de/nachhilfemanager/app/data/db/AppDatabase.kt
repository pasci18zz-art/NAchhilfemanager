package de.nachhilfemanager.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CourseEntity::class,
        StudentEntity::class,
        SubjectEntity::class,
        CourseSubjectCrossRef::class,
        LessonEntity::class,
        LessonStudentCrossRef::class,
        DocumentEntity::class,
        CourseDocumentCrossRef::class,
        LessonDocumentCrossRef::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun studentDao(): StudentDao
    abstract fun subjectDao(): SubjectDao
    abstract fun lessonDao(): LessonDao
    abstract fun documentDao(): DocumentDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "nachhilfe.db"

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
