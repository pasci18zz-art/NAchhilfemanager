package de.nachhilfemanager.app.di

import android.content.Context
import de.nachhilfemanager.app.data.backup.BackupManager
import de.nachhilfemanager.app.data.db.AppDatabase
import de.nachhilfemanager.app.data.files.AnnotationStore
import de.nachhilfemanager.app.data.files.PdfFileStore
import de.nachhilfemanager.app.data.repo.CourseRepository
import de.nachhilfemanager.app.data.repo.DocumentRepository
import de.nachhilfemanager.app.data.repo.LessonRepository
import de.nachhilfemanager.app.data.repo.SubjectRepository
import de.nachhilfemanager.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

/** Einfache manuelle Dependency-Injection – bewusst ohne zusätzliches Framework. */
class AppContainer(val context: Context, val database: AppDatabase = AppDatabase.create(context)) {
    /** Langlebiger Scope für Arbeiten, die einen Screen überdauern sollen (z. B. Autosave). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = SettingsRepository(context)
    val pdfFiles = PdfFileStore(context)
    val annotations = AnnotationStore(context)

    val courses = CourseRepository(database)
    val subjects = SubjectRepository(database)
    val lessons = LessonRepository(database)
    val documents = DocumentRepository(database, pdfFiles, annotations)

    val backup = BackupManager(context, database, pdfFiles, annotations, settings)
}
