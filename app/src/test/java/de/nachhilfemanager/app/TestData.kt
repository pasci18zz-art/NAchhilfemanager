package de.nachhilfemanager.app

import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.db.LessonEntity
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.files.PdfFileStore
import de.nachhilfemanager.app.data.ink.DocumentInk
import de.nachhilfemanager.app.data.ink.InkStroke
import de.nachhilfemanager.app.data.ink.StrokeKind
import de.nachhilfemanager.app.data.repo.ImportResult
import de.nachhilfemanager.app.di.AppContainer
import java.io.File
import java.time.LocalDate

object TestData {

    /** Robolectric enthält kein PDFium – Seitenzahl daher in Tests über PdfBox ermitteln. */
    fun usePdfBoxPageCounter() {
        PdfFileStore.pageCounter = { f -> PDDocument.load(f).use { it.numberOfPages } }
    }

    fun createPdf(file: File, pages: Int) {
        PDDocument().use { doc ->
            repeat(pages) { i ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.setNonStrokingColor(0.2f, 0.3f, 0.8f)
                    cs.addRect(60f, 700f - i * 10f, 300f, 40f)
                    cs.fill()
                }
            }
            doc.save(file)
        }
    }

    fun sampleInk(): DocumentInk {
        val ink = DocumentInk()
        val pen = FloatArray(30) { i ->
            when (i % 3) {
                0 -> 80f + (i / 3) * 12f
                1 -> 120f + ((i / 3) % 2) * 8f
                else -> 0.6f
            }
        }
        ink.add(0, InkStroke(1, StrokeKind.PEN, 0xFF2D6CDF.toInt(), 1.6f, pen))
        ink.add(0, InkStroke(2, StrokeKind.HIGHLIGHTER, 0x66FFE14D, 12f, floatArrayOf(60f, 140f, 0.5f, 360f, 140f, 0.5f)))
        return ink
    }

    /** Realistische Beispieldaten für Screenshots und Ablauftests. */
    suspend fun seed(c: AppContainer, cacheDir: File): Long {
        usePdfBoxPageCounter()
        c.subjects.seedDefaultsIfEmpty()
        c.settings.setSeeded(true)
        val subjects = c.subjects.all().associateBy { it.name }
        val mathe = subjects.getValue("Mathematik")
        val physik = subjects.getValue("Physik")
        val englisch = subjects.getValue("Englisch")
        val chemie = subjects.getValue("Chemie")

        val courseId = c.courses.create(
            CourseEntity(name = "Mathe-Förderkurs 9", description = "Prüfungsvorbereitung MSA · Dienstag & Donnerstag", colorArgb = 0xFF3D7BF0.toInt(), iconKey = "calculate"),
            listOf(mathe.id, physik.id),
            listOf("Lena Hoffmann", "Jonas Weber", "Mira Schulz"),
        )
        val course2 = c.courses.create(
            CourseEntity(name = "Englisch Nachhilfe", description = "Einzelförderung Klasse 7", colorArgb = 0xFFF28C28.toInt(), iconKey = "translate", coverStyle = 1),
            listOf(englisch.id),
            listOf("Paul Richter"),
        )
        c.courses.create(
            CourseEntity(name = "Naturwissenschaften", description = "Kleingruppe Klasse 8", colorArgb = 0xFF1EA5A5.toInt(), iconKey = "science", coverStyle = 2),
            listOf(chemie.id, physik.id),
            listOf("Sara Yilmaz", "Tom Becker"),
        )
        val students = c.courses.studentsOf(courseId).map { it.id }
        val today = LocalDate.now()
        val topics = listOf(
            "Lineare Funktionen" to "Steigungsdreieck, Aufgaben S. 54 Nr. 1–6, Graphen zeichnen",
            "Satz des Pythagoras" to "Herleitung mit Flächen, Übungsblatt 3 bearbeitet",
            "Quadratische Gleichungen" to "pq-Formel eingeführt, typische Fehler besprochen",
            "Bruchrechnung wiederholen" to "Kürzen und Erweitern, Kopfrechentraining",
        )
        topics.forEachIndexed { i, (topic, content) ->
            c.lessons.create(
                LessonEntity(
                    courseId = courseId, subjectId = mathe.id,
                    date = today.minusDays((3 + i * 4).toLong()).toEpochDay(),
                    startMinute = 15 * 60 + 30, endMinute = 17 * 60, topic = topic, content = content,
                    notes = if (i == 0) "Lena braucht mehr Übung bei Textaufgaben." else "",
                    status = LessonStatus.DONE,
                ),
                students,
            )
        }
        val nextId = c.lessons.create(
            LessonEntity(courseId = courseId, subjectId = mathe.id, date = today.plusDays(1).toEpochDay(), startMinute = 15 * 60 + 30, endMinute = 17 * 60, topic = "Ähnlichkeit & Strahlensätze"),
            students,
        )
        c.lessons.create(
            LessonEntity(courseId = courseId, subjectId = physik.id, date = today.plusDays(3).toEpochDay(), startMinute = 14 * 60, endMinute = 15 * 60 + 30, topic = "Ohmsches Gesetz"),
            students.take(2),
        )
        c.lessons.create(
            LessonEntity(courseId = courseId, subjectId = mathe.id, date = today.plusDays(8).toEpochDay(), startMinute = 15 * 60 + 30, endMinute = 17 * 60, topic = "Probeprüfung"),
            students,
        )
        c.lessons.create(
            LessonEntity(courseId = course2, subjectId = englisch.id, date = today.plusDays(2).toEpochDay(), startMinute = 16 * 60, endMinute = 17 * 60, topic = "Simple Past vs. Present Perfect"),
            c.courses.studentsOf(course2).map { it.id },
        )
        c.lessons.create(
            LessonEntity(courseId = course2, subjectId = englisch.id, date = today.minusDays(2).toEpochDay(), startMinute = 16 * 60, endMinute = 17 * 60, topic = "Vokabeltest Unit 4", status = LessonStatus.CANCELLED),
            emptyList(),
        )
        val pdf1 = File(cacheDir, "Arbeitsblatt Lineare Funktionen.pdf").also { createPdf(it, 3) }
        val pdf2 = File(cacheDir, "Formelsammlung Mathe.pdf").also { createPdf(it, 6) }
        val d1 = (c.documents.import(Uri.fromFile(pdf1), mathe.id) as ImportResult.Imported).document
        val d2 = (c.documents.import(Uri.fromFile(pdf2), mathe.id) as ImportResult.Imported).document
        c.documents.linkToCourse(d2.id, courseId)
        c.documents.linkToLesson(d1.id, nextId)
        c.annotations.save(d1.id, sampleInk())
        c.settings.setLastCourseId(courseId)
        return nextId
    }
}
