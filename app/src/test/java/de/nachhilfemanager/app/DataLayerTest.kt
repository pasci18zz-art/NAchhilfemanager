package de.nachhilfemanager.app

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tom_roush.pdfbox.pdmodel.PDDocument
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.db.LessonEntity
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.repo.ImportResult
import de.nachhilfemanager.app.data.settings.ThemeMode
import de.nachhilfemanager.app.di.AppContainer
import de.nachhilfemanager.app.ui.reader.PdfExporter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DataLayerTest {
    private lateinit var app: NachhilfeApp
    private lateinit var c: AppContainer

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        c = app.container
        TestData.usePdfBoxPageCounter()
    }

    @Test
    fun courseLessonAndDocumentLifecycle() = runBlocking {
        c.subjects.seedDefaultsIfEmpty()
        val subjects = c.subjects.all()
        assertTrue("Standardfächer angelegt", subjects.size >= 8)

        val courseId = c.courses.create(
            CourseEntity(name = "Mathe", colorArgb = 0xFF3D7BF0.toInt(), iconKey = "calculate"),
            listOf(subjects[0].id), listOf("Anna", "Ben", " "),
        )
        val students = c.courses.studentsOf(courseId)
        assertEquals(2, students.size)
        assertEquals(listOf(subjects[0].id), c.courses.subjectIds(courseId))

        val lessonId = c.lessons.create(
            LessonEntity(courseId = courseId, subjectId = subjects[0].id, date = LocalDate.now().toEpochDay(), startMinute = 900, endMinute = 960, topic = "Brüche"),
            students.map { it.id },
        )
        val details = c.lessons.details(lessonId).first()!!
        assertEquals(2, details.students.size)
        assertEquals("Mathe", details.course?.name)

        // Bearbeiten
        c.lessons.update(details.lesson.copy(content = "Aufgaben 1–5", status = LessonStatus.DONE))
        assertEquals(LessonStatus.DONE, c.lessons.get(lessonId)!!.status)
        assertEquals("Aufgaben 1–5", c.lessons.get(lessonId)!!.content)

        // PDF importieren (inkl. Duplikaterkennung)
        val pdf = File(app.cacheDir, "blatt.pdf").also { TestData.createPdf(it, 3) }
        val doc = (c.documents.import(Uri.fromFile(pdf)) as ImportResult.Imported).document
        assertEquals(3, doc.pageCount)
        assertTrue(c.documents.import(Uri.fromFile(pdf)) is ImportResult.Duplicate)
        assertEquals(1, c.documents.documents.first().size)
        // Original darf verschwinden – die Kopie bleibt
        pdf.delete()
        assertTrue(c.documents.fileOf(doc).exists())

        c.documents.linkToLesson(doc.id, lessonId)

        // Duplizieren für wiederkehrende Stunden
        val dupId = c.lessons.duplicate(lessonId, LocalDate.now().plusWeeks(1))
        val dup = c.lessons.details(dupId).first()!!
        assertEquals("Brüche", dup.lesson.topic)
        assertEquals("", dup.lesson.content)
        assertEquals(LessonStatus.PLANNED, dup.lesson.status)
        assertEquals(2, dup.students.size)
        assertEquals(1, dup.documents.size)
        assertEquals(2, c.documents.usageCount(doc.id))

        // Termin löschen: PDF bleibt erhalten
        c.lessons.delete(lessonId)
        assertNull(c.lessons.get(lessonId))
        assertNotNull(c.documents.get(doc.id))
        assertTrue(c.documents.fileOf(doc).exists())
        assertEquals(1, c.documents.usageCount(doc.id))

        // Kurs löschen: Termine weg, PDF bleibt in der Bibliothek
        c.courses.delete(courseId)
        assertNull(c.lessons.get(dupId))
        assertNotNull(c.documents.get(doc.id))

        // Fach löschen: Dokument verliert nur die Zuordnung
        c.documents.setSubject(doc, subjects[1].id)
        c.subjects.delete(subjects[1].id)
        assertNull(c.documents.get(doc.id)!!.subjectId)
    }

    @Test
    fun annotationsAreSavedAtomicallyAndReloaded() = runBlocking {
        val ink = TestData.sampleInk()
        c.annotations.save(42, ink)
        val back = c.annotations.load(42)
        assertEquals(2, back.strokeCount)
        assertArrayEquals(ink.strokes(0)[0].points, back.strokes(0)[0].points, 0f)
        // Leere Notizen löschen die Datei
        c.annotations.save(42, de.nachhilfemanager.app.data.ink.DocumentInk())
        assertTrue(c.annotations.load(42).isEmpty)
    }

    @Test
    fun backupRoundTripRestoresEverything() = runBlocking {
        TestData.seed(c, app.cacheDir)
        c.settings.setThemeMode(ThemeMode.DARK)
        val coursesBefore = c.courses.all().map { it.name }.sorted()
        val lessonsBefore = c.lessons.all.first().size
        val docsBefore = c.documents.documents.first()
        val annotatedDoc = docsBefore.first { c.annotations.hasAnnotations(it.document.id) }.document
        val inkBefore = c.annotations.load(annotatedDoc.id)

        val out = ByteArrayOutputStream()
        val summary = c.backup.export(out)
        assertEquals(3, summary.courses)
        assertEquals(1, summary.annotatedDocuments)

        // Daten verändern / löschen
        c.courses.all().forEach { c.courses.delete(it.id) }
        docsBefore.forEach { c.documents.deletePermanently(it.document) }
        c.settings.setThemeMode(ThemeMode.LIGHT)
        assertEquals(0, c.lessons.all.first().size)

        val restored = c.backup.restore(ByteArrayInputStream(out.toByteArray()))
        assertEquals(0, restored.missingFiles)
        assertEquals(coursesBefore, c.courses.all().map { it.name }.sorted())
        assertEquals(lessonsBefore, c.lessons.all.first().size)
        val docsAfter = c.documents.documents.first()
        assertEquals(docsBefore.size, docsAfter.size)
        docsAfter.forEach { assertTrue(c.documents.fileOf(it.document).exists()) }
        val inkAfter = c.annotations.load(annotatedDoc.id)
        assertEquals(inkBefore.strokeCount, inkAfter.strokeCount)
        assertEquals(ThemeMode.DARK, c.settings.current().themeMode)
        // Verknüpfungen von Terminen und Schülern sind wieder da
        val withStudents = c.lessons.all.first().count { it.students.isNotEmpty() }
        assertTrue(withStudents > 0)
    }

    @Test
    fun exportWritesVectorAnnotationsAndKeepsOriginal() = runBlocking {
        val src = File(app.cacheDir, "orig.pdf").also { TestData.createPdf(it, 2) }
        val hashBefore = sha(src)
        val out = ByteArrayOutputStream()
        PdfExporter.exportFile(src, TestData.sampleInk(), out, app.cacheDir)
        assertEquals("Original unverändert", hashBefore, sha(src))
        PDDocument.load(out.toByteArray()).use { pdf ->
            assertEquals(2, pdf.numberOfPages)
            val page = pdf.getPage(0)
            val content = page.contentStreams.asSequence().joinToString("\n") { it.toByteArray().decodeToString() }
            assertTrue("Kurvenpfade vorhanden", content.contains(" c\n") || content.contains(" c "))
            assertTrue("Striche vorhanden", content.contains("S"))
            assertTrue("Transparenz für Marker", page.resources.extGStateNames.iterator().hasNext())
        }
    }

    private fun sha(f: File) = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }

    private fun com.tom_roush.pdfbox.pdmodel.common.PDStream.toByteArray(): ByteArray = createInputStream().use { it.readBytes() }
}
