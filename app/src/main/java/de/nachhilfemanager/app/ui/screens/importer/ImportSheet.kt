package de.nachhilfemanager.app.ui.screens.importer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.ui.ImportSession
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassSheet
import de.nachhilfemanager.app.ui.components.SelectChip
import de.nachhilfemanager.app.ui.theme.AppIcons
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.util.PdfThumbnail
import de.nachhilfemanager.app.ui.util.appContainer
import de.nachhilfemanager.app.ui.util.dateValue
import de.nachhilfemanager.app.ui.util.formatShort
import de.nachhilfemanager.app.ui.util.pagesText
import kotlin.math.abs

/**
 * Nach dem Empfang von PDFs (Teilen / Öffnen mit): Dateien sind bereits sicher kopiert,
 * hier wird optional ein Kurs, Termin und Fach zugeordnet.
 */
@Composable
fun ImportSheet(
    session: ImportSession,
    currentCourseId: Long?,
    onAssign: (List<DocumentEntity>, Long?, Long?, Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val actions = LocalAppActions.current
    if (session.autoAssign) {
        // Import aus der App heraus (bereits zugeordnet) – nur Rückmeldung anzeigen.
        LaunchedEffect(session.finished) {
            if (session.finished) {
                val n = session.documents.size
                when {
                    session.failed.isNotEmpty() -> actions.toast("Import teilweise fehlgeschlagen: ${session.failed.first()}", true)
                    n == 1 -> actions.toast("PDF hinzugefügt")
                    else -> actions.toast("$n PDFs hinzugefügt")
                }
                onDismiss()
            }
        }
        return
    }
    val container = appContainer()
    val colors = AppTheme.colors
    val courses by container.courses.courses.collectAsStateWithLifecycle(initialValue = emptyList())
    val subjects by container.subjects.subjects.collectAsStateWithLifecycle(initialValue = emptyList())
    var courseId by remember { mutableStateOf(session.presetCourseId ?: currentCourseId) }
    var lessonId by remember { mutableStateOf(session.presetLessonId) }
    var subjectId by remember { mutableStateOf<Long?>(null) }
    val lessonsFlow = remember(courseId) { courseId?.let { container.lessons.forCourse(it) } }
    val lessons by (lessonsFlow ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsStateWithLifecycle(initialValue = emptyList())

    GlassSheet(onDismiss = onDismiss, title = "PDF empfangen", icon = Icons.Rounded.UploadFile, maxWidth = 760.dp) { ctl ->
        if (!session.finished) {
            Text("Wird sicher in den App-Speicher kopiert … (${session.done} von ${session.total})", style = AppTheme.type.body, color = colors.textSecondary)
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { if (session.total == 0) 0f else session.done / session.total.toFloat() },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                color = AppTheme.accent,
            )
            Spacer(Modifier.height(16.dp))
        }
        session.documents.forEach { doc ->
            val dup = session.duplicates.any { it.id == doc.id }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(colors.chipFill).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PdfThumbnail(doc, Modifier.width(48.dp).aspectRatio(0.74f).clip(RoundedCornerShape(8.dp)), widthPx = 160)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(doc.displayName, style = AppTheme.type.label, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        pagesText(doc.pageCount) + if (dup) "  ·  bereits vorhanden – wird wiederverwendet" else "",
                        style = AppTheme.type.labelSmall, color = if (dup) colors.warning else colors.textTertiary,
                    )
                }
            }
        }
        session.failed.forEach { Text(it, style = AppTheme.type.bodySmall, color = colors.danger, modifier = Modifier.padding(bottom = 6.dp)) }

        if (session.documents.isNotEmpty()) {
            Label("Kurs")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("Keiner", courseId == null, { courseId = null; lessonId = null })
                courses.forEach { c ->
                    SelectChip(c.name, courseId == c.id, { courseId = c.id; lessonId = null }, color = Color(c.colorArgb), icon = AppIcons.forKey(c.iconKey))
                }
            }
            if (courseId != null) {
                Label("Termin (optional)")
                val today = java.time.LocalDate.now().toEpochDay()
                val nearby = lessons.sortedBy { abs(it.lesson.date - today) }.take(8).sortedBy { it.lesson.date }
                if (nearby.isEmpty()) Text("Keine Termine in diesem Kurs – die PDF wird als Kursmaterial gespeichert.", style = AppTheme.type.bodySmall, color = colors.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (nearby.isNotEmpty()) SelectChip("Nur Kursmaterial", lessonId == null, { lessonId = null })
                    nearby.forEach { l ->
                        SelectChip(
                            "${l.lesson.dateValue().formatShort()} · ${l.lesson.topic.ifBlank { l.subject?.name ?: "Termin" }}",
                            lessonId == l.lesson.id,
                            { lessonId = l.lesson.id; if (subjectId == null) subjectId = l.lesson.subjectId },
                            color = l.subject?.let { Color(it.colorArgb) } ?: AppTheme.accent,
                        )
                    }
                }
            }
            Label("Fach (optional)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("Keins", subjectId == null, { subjectId = null })
                subjects.forEach { s ->
                    SelectChip(s.name, subjectId == s.id, { subjectId = s.id }, color = Color(s.colorArgb), icon = AppIcons.forKey(s.iconKey))
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccentButton("Speichern", { onAssign(session.documents, courseId, lessonId, subjectId) }, icon = Icons.Rounded.Check, enabled = session.finished)
                GlassButton("Nur in Materialien", { onAssign(session.documents, null, null, subjectId) }, icon = Icons.Rounded.FolderOpen, enabled = session.finished)
            }
        } else if (session.finished) {
            Spacer(Modifier.height(16.dp))
            GlassButton("Schließen", { ctl.dismiss() })
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = AppTheme.type.labelSmall, color = AppTheme.colors.textTertiary, modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp))
}
