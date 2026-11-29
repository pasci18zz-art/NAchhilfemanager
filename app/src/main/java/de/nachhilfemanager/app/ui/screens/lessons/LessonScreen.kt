package de.nachhilfemanager.app.ui.screens.lessons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.AppTextField
import de.nachhilfemanager.app.ui.components.BottomBarSpace
import de.nachhilfemanager.app.ui.components.ConfirmDialog
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassCard
import de.nachhilfemanager.app.ui.components.GlassIconButton
import de.nachhilfemanager.app.ui.components.GlassSheet
import de.nachhilfemanager.app.ui.components.IconTile
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.ScreenHeader
import de.nachhilfemanager.app.ui.components.SegmentedControl
import de.nachhilfemanager.app.ui.components.SelectChip
import de.nachhilfemanager.app.ui.components.pagePadding
import de.nachhilfemanager.app.ui.components.showDatePicker
import de.nachhilfemanager.app.ui.components.showTimePicker
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.theme.AppIcons
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.readableOn
import de.nachhilfemanager.app.ui.util.PdfThumbnail
import de.nachhilfemanager.app.ui.util.WidthClass
import de.nachhilfemanager.app.ui.util.appViewModel
import de.nachhilfemanager.app.ui.util.dateValue
import de.nachhilfemanager.app.ui.util.durationText
import de.nachhilfemanager.app.ui.util.durationMinutes
import de.nachhilfemanager.app.ui.util.formatLong
import de.nachhilfemanager.app.ui.util.formatMonthShort
import de.nachhilfemanager.app.ui.util.formatShort
import de.nachhilfemanager.app.ui.util.minutesToLocalTime
import de.nachhilfemanager.app.ui.util.minutesToTime
import de.nachhilfemanager.app.ui.util.pagesText
import de.nachhilfemanager.app.ui.util.relativeDay
import de.nachhilfemanager.app.ui.util.toMinutes
import de.nachhilfemanager.app.ui.util.widthClassOf
import kotlinx.coroutines.launch

@Composable
fun LessonScreen(lessonId: Long) {
    val vm = appViewModel(key = "lesson-$lessonId") { LessonViewModel(it, lessonId) }
    val details by vm.details.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Beim Verlassen/Sperren sofort speichern
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE || e == Lifecycle.Event.ON_STOP) vm.flush() }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            vm.flush()
        }
    }

    val d = details
    if (d == null) {
        // Termin existiert nicht (mehr) – z. B. nach Löschen oder Backup-Wiederherstellung
        LaunchedEffect(vm.loaded, vm.deleted) { if (vm.loaded && !vm.deleted) actions.back() }
        return
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var duplicateOpen by remember { mutableStateOf(false) }
    val colors = AppTheme.colors

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = widthClassOf(maxWidth.value)
        val pad = pagePadding(width)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = pad),
        ) {
            ScreenHeader(
                title = "Unterrichtsprotokoll",
                overline = d.course?.name,
                showBack = true,
            ) {
                SaveIndicator(vm.saveState)
                GlassIconButton(Icons.Rounded.ContentCopy, "Duplizieren", { duplicateOpen = true }, size = 48.dp)
                GlassIconButton(Icons.Rounded.DeleteOutline, "Löschen", { confirmDelete = true }, size = 48.dp, tint = colors.danger)
            }
            Spacer(Modifier.height(16.dp))
            if (width == WidthClass.Compact) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    MetaCard(d, vm)
                    TextCards(vm)
                    MaterialsSection(d, vm)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.weight(1.45f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        MetaCard(d, vm)
                        TextCards(vm)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        MaterialsSection(d, vm)
                    }
                }
            }
            Spacer(Modifier.height(BottomBarSpace))
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Termin löschen?",
            message = "Der Termin und seine Dokumentation werden gelöscht. Zugeordnete PDFs bleiben in den Materialien erhalten.",
            confirmText = "Löschen",
            danger = true,
            icon = Icons.Rounded.DeleteOutline,
            onConfirm = {
                confirmDelete = false
                vm.delete { actions.back() }
                actions.toast("Termin gelöscht")
            },
            onDismiss = { confirmDelete = false },
        )
    }
    if (duplicateOpen) {
        DuplicateSheet(d, vm, onDismiss = { duplicateOpen = false })
    }
}

@Composable
private fun SaveIndicator(state: SaveState) {
    val colors = AppTheme.colors
    AnimatedContent(state, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "save") { s ->
        val (text, c) = when (s) {
            SaveState.Pending -> "Speichert …" to colors.textTertiary
            SaveState.Saved -> "Gespeichert" to colors.success
            SaveState.Idle -> "Autosave aktiv" to colors.textTertiary
        }
        Row(
            Modifier.clip(PillShape).background(colors.chipFill).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CloudDone, null, tint = c, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = AppTheme.type.labelSmall, color = c)
        }
    }
}

@Composable
private fun MetaCard(d: LessonWithDetails, vm: LessonViewModel) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val l = d.lesson
    val subjectColor = d.subjectColor(AppTheme.accent)
    val date = l.dateValue()
    val courseSubjects by vm.courseSubjects.collectAsStateWithLifecycle()
    val allSubjects by vm.allSubjects.collectAsStateWithLifecycle()
    val students by vm.courseStudents.collectAsStateWithLifecycle()
    var subjectPicker by remember { mutableStateOf(false) }

    GlassCard(Modifier.fillMaxWidth(), tint = subjectColor) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier
                    .springClick { showDatePicker(context, date) { vm.setDate(it) } }
                    .dropShadow(RoundedCornerShape(22.dp), Shadow(radius = 16.dp, color = subjectColor.copy(alpha = 0.35f), offset = DpOffset(0.dp, 6.dp)))
                    .clip(RoundedCornerShape(22.dp))
                    .background(subjectColor)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(date.formatMonthShort(), style = AppTheme.type.labelSmall, color = Color.White.copy(alpha = 0.9f))
                Text(date.dayOfMonth.toString(), style = AppTheme.type.number, color = Color.White)
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Row(Modifier.springClick { showDatePicker(context, date) { vm.setDate(it) } }, verticalAlignment = Alignment.CenterVertically) {
                    Text(date.formatLong(), style = AppTheme.type.title, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Edit, "Datum ändern", tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                }
                Text(relativeDay(date), style = AppTheme.type.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TimePill(minutesToTime(l.startMinute)) { showTimePicker(context, minutesToLocalTime(l.startMinute)) { vm.setStart(it.toMinutes()) } }
                    Text("–", color = colors.textSecondary)
                    TimePill(minutesToTime(l.endMinute)) { showTimePicker(context, minutesToLocalTime(l.endMinute)) { vm.setEnd(it.toMinutes()) } }
                    Text(durationText(l.durationMinutes()), style = AppTheme.type.bodySmall, color = colors.textTertiary)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        SegmentedControl(
            options = LessonStatus.entries.toList(),
            selected = l.status,
            onSelect = { vm.setStatus(it) },
            label = { when (it) { LessonStatus.PLANNED -> "Geplant"; LessonStatus.DONE -> "Abgeschlossen"; LessonStatus.CANCELLED -> "Ausgefallen" } },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Text("FACH", style = AppTheme.type.labelSmall, color = colors.textTertiary)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val s = d.subject
            Row(
                Modifier
                    .springClick { subjectPicker = true }
                    .clip(PillShape)
                    .background(subjectColor.copy(alpha = if (colors.isDark) 0.25f else 0.16f))
                    .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(AppIcons.forKey(s?.iconKey), subjectColor, size = 34.dp, solid = true)
                Spacer(Modifier.width(10.dp))
                Text(s?.name ?: "Fach wählen", style = AppTheme.type.label, color = subjectColor.readableOn(colors))
            }
        }
        if (students.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("SCHÜLER", style = AppTheme.type.labelSmall, color = colors.textTertiary)
            Spacer(Modifier.height(8.dp))
            val present = d.students.map { it.id }.toSet()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                students.forEach { st ->
                    SelectChip(st.name, st.id in present, { vm.toggleStudent(st.id) }, icon = if (st.id in present) Icons.Rounded.Check else null)
                }
            }
        }
    }

    if (subjectPicker) {
        GlassSheet(onDismiss = { subjectPicker = false }, title = "Fach wählen", maxWidth = 620.dp) { ctl ->
            val others = allSubjects.filter { s -> courseSubjects.none { it.id == s.id } }
            if (courseSubjects.isNotEmpty()) {
                SheetLabel("Fächer des Kurses")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    courseSubjects.forEach { s ->
                        SelectChip(s.name, s.id == d.lesson.subjectId, { vm.setSubject(s.id); ctl.dismiss() }, color = Color(s.colorArgb), icon = AppIcons.forKey(s.iconKey))
                    }
                }
            }
            if (others.isNotEmpty()) {
                SheetLabel("Weitere Fächer")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    others.forEach { s ->
                        SelectChip(s.name, s.id == d.lesson.subjectId, { vm.setSubject(s.id); ctl.dismiss() }, color = Color(s.colorArgb), icon = AppIcons.forKey(s.iconKey))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            GlassButton("Ohne Fach", { vm.setSubject(null); ctl.dismiss() })
        }
    }
}

@Composable
private fun TimePill(text: String, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Text(
        text,
        style = AppTheme.type.label,
        color = colors.textPrimary,
        modifier = Modifier
            .springClick(onClick = onClick)
            .clip(PillShape)
            .background(colors.chipSelected)
            .border(1.dp, colors.divider, PillShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun TextCards(vm: LessonViewModel) {
    val colors = AppTheme.colors
    GlassCard(Modifier.fillMaxWidth()) {
        Text("THEMA DER STUNDE", style = AppTheme.type.labelSmall, color = colors.textTertiary)
        Spacer(Modifier.height(10.dp))
        AppTextField(vm.topic, vm::onTopic, placeholder = "Worum ging es?", textStyle = AppTheme.type.title)
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("WAS WURDE GEMACHT?", style = AppTheme.type.labelSmall, color = colors.textTertiary)
        Spacer(Modifier.height(10.dp))
        AppTextField(
            vm.content, vm::onContent,
            placeholder = "Inhalte, Aufgaben, Übungen, Fortschritte …",
            singleLine = false, minLines = 7,
            modifier = Modifier.heightIn(min = 180.dp),
        )
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("ANMERKUNGEN", style = AppTheme.type.labelSmall, color = colors.textTertiary)
        Spacer(Modifier.height(10.dp))
        AppTextField(
            vm.notes, vm::onNotes,
            placeholder = "Beobachtungen, Absprachen, nächste Schritte …",
            singleLine = false, minLines = 4,
        )
    }
}

@Composable
private fun MaterialsSection(d: LessonWithDetails, vm: LessonViewModel) {
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    var picker by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf<DocumentEntity?>(null) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("MATERIALIEN DIESER STUNDE", style = AppTheme.type.labelSmall, color = colors.textTertiary)
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AccentButton("PDF importieren", { actions.importPdfs(d.lesson.courseId, d.lesson.id) }, icon = Icons.Rounded.UploadFile, compact = true)
            GlassButton("Aus Materialien", { picker = true }, icon = Icons.Rounded.LibraryBooks, compact = true)
        }
        Spacer(Modifier.height(16.dp))
        if (d.documents.isEmpty()) {
            Text("Noch keine PDFs zugeordnet. Arbeitsblätter lassen sich hier direkt importieren oder aus der Bibliothek wählen.", style = AppTheme.type.body, color = colors.textSecondary)
        } else {
            val docs = d.documents
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                docs.forEachIndexed { i, doc ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .springClick(onLongClick = { manage = doc }) { actions.openReader(docs.map { it.id }, i) }
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.chipFill)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PdfThumbnail(doc, Modifier.width(56.dp).aspectRatio(0.74f).clip(RoundedCornerShape(10.dp)), widthPx = 200)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(doc.displayName.removeSuffix(".pdf"), style = AppTheme.type.label, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(pagesText(doc.pageCount), style = AppTheme.type.labelSmall, color = colors.textTertiary)
                        }
                        GlassIconButton(Icons.Rounded.LinkOff, "Zuordnung entfernen", { manage = doc }, size = 40.dp, tint = colors.textSecondary)
                    }
                }
            }
        }
    }
    if (picker) DocumentPickerSheet(d, vm) { picker = false }
    manage?.let { doc ->
        ConfirmDialog(
            title = "Zuordnung entfernen?",
            message = "\"${doc.displayName}\" wird von diesem Termin gelöst. Die Datei bleibt in den Materialien erhalten.",
            confirmText = "Entfernen",
            onConfirm = { vm.detach(doc.id); manage = null },
            onDismiss = { manage = null },
        )
    }
}

@Composable
private fun DocumentPickerSheet(d: LessonWithDetails, vm: LessonViewModel, onDismiss: () -> Unit) {
    val library by vm.library.collectAsStateWithLifecycle()
    val colors = AppTheme.colors
    var query by remember { mutableStateOf("") }
    val attached = d.documents.map { it.id }.toSet()
    GlassSheet(onDismiss = onDismiss, title = "Aus Materialien wählen", maxWidth = 760.dp) { ctl ->
        AppTextField(query, { query = it }, placeholder = "Dateiname suchen", leading = Icons.Rounded.Search)
        Spacer(Modifier.height(16.dp))
        val filtered = library.filter { query.isBlank() || it.document.displayName.contains(query, ignoreCase = true) }
            .sortedByDescending { it.courses.any { c -> c.id == d.lesson.courseId } || it.lessons.any { l -> l.courseId == d.lesson.courseId } }
        if (filtered.isEmpty()) {
            Text("Keine passenden PDFs in der Bibliothek.", style = AppTheme.type.body, color = colors.textSecondary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            filtered.forEach { item ->
                val doc = item.document
                val sel = doc.id in attached
                Row(
                    Modifier
                        .fillMaxWidth()
                        .springClick { if (sel) vm.detach(doc.id) else vm.attach(doc.id) }
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (sel) AppTheme.accent.copy(alpha = 0.14f) else colors.chipFill)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PdfThumbnail(doc, Modifier.width(44.dp).aspectRatio(0.74f).clip(RoundedCornerShape(8.dp)), widthPx = 160)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(doc.displayName, style = AppTheme.type.label, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(pagesText(doc.pageCount), item.courses.joinToString { it.name }.ifBlank { null }).joinToString("  ·  "),
                            style = AppTheme.type.labelSmall, color = colors.textTertiary, maxLines = 1,
                        )
                    }
                    if (sel) Icon(Icons.Rounded.Check, null, tint = AppTheme.accent.readableOn(colors))
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        AccentButton("Fertig", { ctl.dismiss() }, icon = Icons.Rounded.Check)
    }
}

@Composable
private fun DuplicateSheet(d: LessonWithDetails, vm: LessonViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val actions = LocalAppActions.current
    val scope = rememberCoroutineScope()
    var date by remember { mutableStateOf(d.lesson.dateValue().plusWeeks(1)) }
    var copyMaterials by remember { mutableStateOf(true) }
    GlassSheet(onDismiss = onDismiss, title = "Termin duplizieren", icon = Icons.Rounded.ContentCopy, maxWidth = 560.dp) { ctl ->
        Text(
            "Uhrzeit, Fach, Schüler und Thema werden übernommen – die Dokumentation startet leer. Ideal für regelmäßige Stunden.",
            style = AppTheme.type.body, color = AppTheme.colors.textSecondary,
        )
        SheetLabel("Neues Datum")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val base = d.lesson.dateValue()
            SelectChip("+1 Woche", date == base.plusWeeks(1), { date = base.plusWeeks(1) })
            SelectChip("+2 Wochen", date == base.plusWeeks(2), { date = base.plusWeeks(2) })
            SelectChip("Morgen", date == base.plusDays(1), { date = base.plusDays(1) })
            GlassButton(date.formatShort(), { showDatePicker(context, date) { date = it } }, icon = Icons.Rounded.CalendarMonth, compact = true)
        }
        SheetLabel("Materialien")
        SelectChip(if (copyMaterials) "PDFs übernehmen" else "Ohne PDFs", copyMaterials, { copyMaterials = !copyMaterials }, icon = if (copyMaterials) Icons.Rounded.Check else null)
        Spacer(Modifier.height(24.dp))
        AccentButton("Duplizieren", {
            scope.launch {
                val id = vm.duplicate(date, copyMaterials)
                ctl.dismiss()
                actions.toast("Termin am ${date.formatShort()} angelegt")
                actions.openLesson(id)
            }
        }, icon = Icons.Rounded.ContentCopy)
    }
}
