package de.nachhilfemanager.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import de.nachhilfemanager.app.BuildConfig
import de.nachhilfemanager.app.data.db.AppDatabase
import de.nachhilfemanager.app.data.db.CourseDocumentCrossRef
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.db.CourseSubjectCrossRef
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.data.db.LessonDocumentCrossRef
import de.nachhilfemanager.app.data.db.LessonEntity
import de.nachhilfemanager.app.data.db.LessonStudentCrossRef
import de.nachhilfemanager.app.data.db.StudentEntity
import de.nachhilfemanager.app.data.db.SubjectEntity
import de.nachhilfemanager.app.data.files.AnnotationStore
import de.nachhilfemanager.app.data.files.PdfFileStore
import de.nachhilfemanager.app.data.settings.AppSettings
import de.nachhilfemanager.app.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupManifest(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val appVersion: String = "",
    val createdAt: Long = 0,
    val courses: Int = 0,
    val lessons: Int = 0,
    val documents: Int = 0,
) {
    companion object {
        const val FORMAT = "nachhilfemanager-backup"
        const val VERSION = 1
    }
}

@Serializable
data class BackupData(
    val courses: List<CourseEntity> = emptyList(),
    val students: List<StudentEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val courseSubjects: List<CourseSubjectCrossRef> = emptyList(),
    val lessons: List<LessonEntity> = emptyList(),
    val lessonStudents: List<LessonStudentCrossRef> = emptyList(),
    val documents: List<DocumentEntity> = emptyList(),
    val courseDocuments: List<CourseDocumentCrossRef> = emptyList(),
    val lessonDocuments: List<LessonDocumentCrossRef> = emptyList(),
)

data class BackupSummary(
    val courses: Int,
    val students: Int,
    val subjects: Int,
    val lessons: Int,
    val documents: Int,
    val annotatedDocuments: Int,
    val missingFiles: Int = 0,
    val createdAt: Long = 0,
)

/**
 * Vollständige manuelle Datensicherung als ZIP-Datei:
 *  - manifest.json, data.json (alle Tabellen), settings.json
 *  - documents/… (Original-PDFs), annotations/… (Stiftnotizen)
 */
class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val files: PdfFileStore,
    private val annotations: AnnotationStore,
    private val settings: SettingsRepository,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    suspend fun export(uri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Ziel konnte nicht geöffnet werden")
        out.use { export(it) }
    }

    suspend fun export(output: OutputStream): BackupSummary = withContext(Dispatchers.IO) {
        val dao = db.backupDao()
        val data = db.withTransaction {
            BackupData(
                courses = dao.courses(),
                students = dao.students(),
                subjects = dao.subjects(),
                courseSubjects = dao.courseSubjects(),
                lessons = dao.lessons(),
                lessonStudents = dao.lessonStudents(),
                documents = dao.documents(),
                courseDocuments = dao.courseDocuments(),
                lessonDocuments = dao.lessonDocuments(),
            )
        }
        val appSettings = settings.current()
        val manifest = BackupManifest(
            appVersion = BuildConfig.VERSION_NAME,
            createdAt = System.currentTimeMillis(),
            courses = data.courses.size,
            lessons = data.lessons.size,
            documents = data.documents.size,
        )
        var annotated = 0
        var missing = 0
        val zip = ZipOutputStream(output.buffered(256 * 1024))
        zip.setLevel(Deflater.BEST_SPEED)
        zip.putText("manifest.json", json.encodeToString(BackupManifest.serializer(), manifest))
        zip.putText("data.json", json.encodeToString(BackupData.serializer(), data))
        zip.putText("settings.json", json.encodeToString(AppSettings.serializer(), appSettings))
        for (doc in data.documents) {
            val f = files.fileFor(doc.fileName)
            if (f.exists()) zip.putFile("documents/${doc.fileName}", f) else missing++
            val ink = annotations.fileFor(doc.id)
            if (ink.exists()) {
                zip.putFile("annotations/${ink.name}", ink)
                annotated++
            }
        }
        zip.finish()
        zip.flush()
        BackupSummary(
            courses = data.courses.size,
            students = data.students.size,
            subjects = data.subjects.size,
            lessons = data.lessons.size,
            documents = data.documents.size,
            annotatedDocuments = annotated,
            missingFiles = missing,
            createdAt = manifest.createdAt,
        )
    }

    /** Liest ein Backup ein, ohne Daten zu verändern (für die Vorschau vor dem Überschreiben). */
    suspend fun inspect(uri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: error("Backup konnte nicht geöffnet werden")
        input.use { ins ->
            var manifest: BackupManifest? = null
            var data: BackupData? = null
            var annotated = 0
            ZipInputStream(ins.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    when {
                        e.name == "manifest.json" -> manifest = json.decodeFromString(BackupManifest.serializer(), zip.readBytes().decodeToString())
                        e.name == "data.json" -> data = json.decodeFromString(BackupData.serializer(), zip.readBytes().decodeToString())
                        e.name.startsWith("annotations/") -> annotated++
                    }
                }
            }
            val m = manifest ?: error("Keine gültige Sicherungsdatei (manifest.json fehlt)")
            require(m.format == BackupManifest.FORMAT) { "Unbekanntes Sicherungsformat" }
            require(m.version <= BackupManifest.VERSION) { "Diese Sicherung stammt aus einer neueren App-Version" }
            val d = data ?: error("Sicherung ist unvollständig (data.json fehlt)")
            BackupSummary(d.courses.size, d.students.size, d.subjects.size, d.lessons.size, d.documents.size, annotated, 0, m.createdAt)
        }
    }

    suspend fun restore(uri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: error("Backup konnte nicht geöffnet werden")
        input.use { restore(it) }
    }

    /**
     * Stellt eine Sicherung vollständig wieder her. Vorhandene Daten werden ersetzt.
     * Ablauf: erst alles in einen Temp-Ordner entpacken und prüfen, dann Datenbank in einer
     * Transaktion ersetzen und zuletzt die Dateiordner austauschen.
     */
    suspend fun restore(input: InputStream): BackupSummary = withContext(Dispatchers.IO) {
        val staging = File(context.filesDir, "restore_staging").apply { deleteRecursively(); mkdirs() }
        val stagedDocs = File(staging, "documents").apply { mkdirs() }
        val stagedInk = File(staging, "annotations").apply { mkdirs() }
        try {
            var manifest: BackupManifest? = null
            var data: BackupData? = null
            var restoredSettings: AppSettings? = null
            ZipInputStream(input.buffered(256 * 1024)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory) continue
                    val name = e.name
                    when {
                        name == "manifest.json" -> manifest = json.decodeFromString(BackupManifest.serializer(), zip.readBytes().decodeToString())
                        name == "data.json" -> data = json.decodeFromString(BackupData.serializer(), zip.readBytes().decodeToString())
                        name == "settings.json" -> restoredSettings = runCatching {
                            json.decodeFromString(AppSettings.serializer(), zip.readBytes().decodeToString())
                        }.getOrNull()
                        name.startsWith("documents/") -> safeChild(stagedDocs, name.removePrefix("documents/"))?.let { zip.copyTo(it) }
                        name.startsWith("annotations/") -> safeChild(stagedInk, name.removePrefix("annotations/"))?.let { zip.copyTo(it) }
                    }
                }
            }
            val m = manifest ?: error("Keine gültige Sicherungsdatei (manifest.json fehlt)")
            require(m.format == BackupManifest.FORMAT) { "Unbekanntes Sicherungsformat" }
            require(m.version <= BackupManifest.VERSION) { "Diese Sicherung stammt aus einer neueren App-Version" }
            val d = data ?: error("Sicherung ist unvollständig (data.json fehlt)")
            val missing = d.documents.count { !File(stagedDocs, it.fileName).exists() }

            val dao = db.backupDao()
            db.withTransaction {
                dao.clearLessonDocuments(); dao.clearCourseDocuments(); dao.clearLessonStudents()
                dao.clearCourseSubjects(); dao.clearLessons(); dao.clearStudents(); dao.clearDocuments()
                dao.clearCourses(); dao.clearSubjects()
                dao.insertSubjects(d.subjects)
                dao.insertCourses(d.courses)
                dao.insertStudents(d.students)
                dao.insertCourseSubjects(d.courseSubjects)
                dao.insertDocuments(d.documents)
                dao.insertLessons(d.lessons)
                dao.insertLessonStudents(d.lessonStudents)
                dao.insertCourseDocuments(d.courseDocuments)
                dao.insertLessonDocuments(d.lessonDocuments)
            }
            swapDir(stagedDocs, files.documentsDir)
            swapDir(stagedInk, annotations.dir)
            files.clearAllThumbs()
            restoredSettings?.let { settings.replaceAll(it) }
            BackupSummary(
                courses = d.courses.size,
                students = d.students.size,
                subjects = d.subjects.size,
                lessons = d.lessons.size,
                documents = d.documents.size,
                annotatedDocuments = annotations.dir.listFiles()?.size ?: 0,
                missingFiles = missing,
                createdAt = m.createdAt,
            )
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun swapDir(source: File, target: File) {
        val old = File(target.parentFile, target.name + "_old")
        old.deleteRecursively()
        if (target.exists() && !target.renameTo(old)) {
            target.listFiles()?.forEach { it.delete() }
        }
        if (!source.renameTo(target)) {
            target.mkdirs()
            source.listFiles()?.forEach { it.copyTo(File(target, it.name), overwrite = true) }
        }
        target.mkdirs()
        old.deleteRecursively()
    }

    /** Schutz vor Pfad-Manipulation in ZIP-Einträgen ("../"). */
    private fun safeChild(dir: File, name: String): File? {
        if (name.isEmpty() || name.contains('/') || name.contains('\\') || name.contains("..")) return null
        val f = File(dir, name)
        return if (f.canonicalPath.startsWith(dir.canonicalPath + File.separator)) f else null
    }

    private fun ZipInputStream.copyTo(file: File) {
        file.outputStream().use { out -> this.copyTo(out, 64 * 1024) }
    }

    private fun ZipOutputStream.putText(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.encodeToByteArray())
        closeEntry()
    }

    private fun ZipOutputStream.putFile(name: String, file: File) {
        putNextEntry(ZipEntry(name).apply { time = file.lastModified() })
        file.inputStream().use { it.copyTo(this, 64 * 1024) }
        closeEntry()
    }
}
