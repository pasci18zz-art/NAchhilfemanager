package de.nachhilfemanager.app.ui.screens.materials

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.data.db.DocumentWithLinks
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.data.db.SubjectEntity
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.AppTextField
import de.nachhilfemanager.app.ui.components.BottomBarSpace
import de.nachhilfemanager.app.ui.components.ConfirmDialog
import de.nachhilfemanager.app.ui.components.EmptyState
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassSheet
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.ScreenHeader
import de.nachhilfemanager.app.ui.components.SegmentedControl
import de.nachhilfemanager.app.ui.components.SelectChip
import de.nachhilfemanager.app.ui.components.pagePadding
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.reader.PdfExporter
import de.nachhilfemanager.app.ui.screens.home.forCourse
import de.nachhilfemanager.app.ui.theme.AppIcons
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.util.PdfThumbnail
import de.nachhilfemanager.app.ui.util.appContainer
import de.nachhilfemanager.app.ui.util.dateValue
import de.nachhilfemanager.app.ui.util.fileSize
import de.nachhilfemanager.app.ui.util.formatShort
import de.nachhilfemanager.app.ui.util.pagesText
import de.nachhilfemanager.app.ui.util.widthClassOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class Grouping(val label: String) { Recent("Zuletzt"), Course("Kurs"), Subject("Fach"), Lesson("Termin"), Name("Name") }

@Composable
fun MaterialsScreen() {
    val container = appContainer()
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    val docs by container.documents.documents.collectAsStateWithLifecycle(initialValue = emptyList())
    val courses by container.courses.courses.collectAsStateWithLifecycle(initialValue = emptyList())
    val subjects by container.subjects.subjects.collectAsStateWithLifecycle(initialValue = emptyList())
    var courseFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    var subjectFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    var grouping by rememberSaveable { mutableStateOf(Grouping.Recent) }
    var manage by remember { mutableStateOf<DocumentWithLinks?>(null) }

    val filtered = remember(docs, courseFilter, subjectFilter) {
        var list = docs
        courseFilter?.let { cf -> list = list.forCourse(cf) }
        subjectFilter?.let { sf -> list = list.filter { d -> d.document.subjectId == sf || d.lessons.any { it.subjectId == sf } } }
        list
    }
    val sections: List<Pair<String?, List<DocumentWithLinks>>> = remember(filtered, grouping, courses, subjects) {
        when (grouping) {
            Grouping.Recent -> listOf(null to filtered.sortedByDescending { it.document.lastOpenedAt ?: it.document.importedAt })
            Grouping.Name -> listOf(null to filtered.sortedBy { it.document.displayName.lowercase() })
            Grouping.Course -> {
                val out = courses.mapNotNull { c ->
                    val l = filtered.forCourse(c.id)
                    if (l.isEmpty()) null else c.name to l
                }
                val none = filtered.filter { it.courses.isEmpty() && it.lessons.isEmpty() }
                out + if (none.isNotEmpty()) listOf("Ohne Kurs" to none) else emptyList()
            }
            Grouping.Subject -> {
                val out = subjects.mapNotNull { s ->
                    val l = filtered.filter { d -> d.document.subjectId == s.id || d.lessons.any { it.subjectId == s.id } }
                    if (l.isEmpty()) null else s.name to l
                }
                val none = filtered.filter { d -> d.document.subjectId == null && d.lessons.all { it.subjectId == null } }
                out + if (none.isNotEmpty()) listOf("Ohne Fach" to none) else emptyList()
            }
            Grouping.Lesson -> {
                val lessons = filtered.flatMap { it.lessons }.distinctBy { it.id }.sortedByDescending { it.date * 10000 + it.startMinute }
                val out = lessons.map { l ->
                    "${l.dateValue().formatShort()}  ·  ${l.topic.ifBlank { "Termin" }}" to filtered.filter { d -> d.lessons.any { it.id == l.id } }
                }
                val none = filtered.filter { it.lessons.isEmpty() }
                out + if (none.isNotEmpty()) listOf("Ohne Termin" to none) else emptyList()
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pad = pagePadding(widthClassOf(maxWidth.value))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(176.dp),
            contentPadding = PaddingValues(start = pad, end = pad, bottom = BottomBarSpace),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ScreenHeader("Materialien", overline = "${docs.size} PDFs  ·  ${fileSize(container.documents.storageBytes())} lokal gespeichert") {
                    AccentButton("PDFs importieren", { actions.importPdfs(courseFilter, null) }, icon = Icons.Rounded.UploadFile)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { SelectChip("Alle Kurse", courseFilter == null, { courseFilter = null }) }
                        items(courses, key = { "c${it.id}" }) { c ->
                            SelectChip(c.name, courseFilter == c.id, { courseFilter = if (courseFilter == c.id) null else c.id }, color = Color(c.colorArgb), icon = AppIcons.forKey(c.iconKey))
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { SelectChip("Alle Fächer", subjectFilter == null, { subjectFilter = null }) }
                        items(subjects, key = { "s${it.id}" }) { s ->
                            SelectChip(s.name, subjectFilter == s.id, { subjectFilter = if (subjectFilter == s.id) null else s.id }, color = Color(s.colorArgb), icon = AppIcons.forKey(s.iconKey))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Ordnen nach", style = AppTheme.type.labelSmall, color = colors.textTertiary)
                        Spacer(Modifier.width(12.dp))
                        SegmentedControl(Grouping.entries.toList(), grouping, { grouping = it }, { it.label }, Modifier.widthIn(max = 540.dp).weight(1f, fill = false).width(540.dp), height = 44.dp)
                    }
                }
            }
            if (filtered.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        Icons.Rounded.FolderOpen,
                        if (docs.isEmpty()) "Noch keine Materialien" else "Keine passenden PDFs",
                        if (docs.isEmpty()) "Importiere Arbeitsblätter, Übungshefte oder Formelsammlungen – auch direkt über \"Teilen\" aus Samsung Dateien." else "Passe die Filter an.",
                        action = if (docs.isEmpty()) ({ AccentButton("PDFs importieren", { actions.importPdfs() }, icon = Icons.Rounded.UploadFile) }) else null,
                    )
                }
            }
            sections.forEach { (title, list) ->
                if (title != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "sec-$title-${list.size}") {
                        Text(title, style = AppTheme.type.title, color = colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                items(list, key = { "${title}-${it.document.id}" }) { item ->
                    DocumentCard(
                        item,
                        annotated = container.annotations.hasAnnotations(item.document.id),
                        onOpen = { actions.openReader(list.map { it.document.id }, list.indexOf(item)) },
                        onMore = { manage = item },
                    )
                }
            }
        }
    }
    manage?.let { m ->
        val live = docs.firstOrNull { it.document.id == m.document.id }
        if (live == null) manage = null else DocumentActionsSheet(live, courses, subjects) { manage = null }
    }
}

@Composable
private fun DocumentCard(item: DocumentWithLinks, annotated: Boolean, onOpen: () -> Unit, onMore: () -> Unit) {
    val colors = AppTheme.colors
    val doc = item.document
    Column(Modifier.springClick(onLongClick = onMore, onClick = onOpen)) {
        Box {
            PdfThumbnail(
                doc,
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.74f)
                    .dropShadow(RoundedCornerShape(20.dp), Shadow(radius = 18.dp, color = colors.shadow, offset = DpOffset(0.dp, 8.dp)))
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, colors.divider, RoundedCornerShape(20.dp)),
                widthPx = 420,
            )
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (annotated) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(AppTheme.accent), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Draw, "Mit Notizen", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                }
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).springClick(pressedScale = 0.85f, onClick = onMore),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.MoreHoriz, "Aktionen", tint = Color.White, modifier = Modifier.size(18.dp)) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(doc.displayName.removeSuffix(".pdf"), style = AppTheme.type.label, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            (item.courses.map { Color(it.colorArgb) } + listOfNotNull(item.subject?.let { Color(it.colorArgb) })).distinct().take(4).forEach {
                Box(Modifier.padding(end = 4.dp).size(8.dp).clip(CircleShape).background(it))
            }
            Text("${pagesText(doc.pageCount)}  ·  ${fileSize(doc.sizeBytes)}", style = AppTheme.type.labelSmall, color = colors.textTertiary, maxLines = 1)
        }
    }
}

@Composable
private fun DocumentActionsSheet(
    item: DocumentWithLinks,
    courses: List<CourseEntity>,
    subjects: List<SubjectEntity>,
    onDismiss: () -> Unit,
) {
    val container = appContainer()
    val actions = LocalAppActions.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val doc = item.document
    var name by remember(doc.id) { mutableStateOf(doc.displayName.removeSuffix(".pdf")) }
    var confirmDelete by remember { mutableStateOf(false) }
    var usage by remember { mutableIntStateOf(0) }
    var lessonPickerCourse by remember { mutableStateOf<CourseEntity?>(null) }
    LaunchedEffect(doc.id) { usage = container.documents.usageCount(doc.id) }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { PdfExporter.export(container, doc, it) }
                }
            }.isSuccess
            actions.toast(if (ok) "PDF exportiert" else "Export fehlgeschlagen", error = !ok)
        }
    }

    GlassSheet(onDismiss = {
        val clean = name.trim()
        if (clean.isNotEmpty() && clean != doc.displayName.removeSuffix(".pdf")) {
            container.appScope.launch { container.documents.rename(doc, clean) }
        }
        onDismiss()
    }, title = "PDF verwalten", maxWidth = 760.dp) { ctl ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            PdfThumbnail(doc, Modifier.width(76.dp).aspectRatio(0.74f).clip(RoundedCornerShape(14.dp)), widthPx = 240)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                AppTextField(name, { name = it }, label = "Dateiname")
                Spacer(Modifier.height(6.dp))
                Text("${pagesText(doc.pageCount)}  ·  ${fileSize(doc.sizeBytes)}", style = AppTheme.type.labelSmall, color = colors.textTertiary)
            }
        }
        Spacer(Modifier.height(18.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AccentButton("Öffnen", { ctl.dismiss(); actions.openReader(listOf(doc.id)) }, icon = Icons.Rounded.Edit, compact = true)
            GlassButton("Exportieren", { saveLauncher.launch(doc.displayName.removeSuffix(".pdf") + " (mit Notizen).pdf") }, icon = Icons.Rounded.FileDownload, compact = true)
            GlassButton("Teilen", {
                scope.launch(Dispatchers.Main) {
                    val f = runCatching { exportToCache(container, doc) }.getOrNull()
                    if (f == null) {
                        actions.toast("Teilen fehlgeschlagen", true)
                    } else {
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, "PDF teilen"))
                    }
                }
            }, icon = Icons.Rounded.IosShare, compact = true)
        }

        SectionLabel("Fach")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip("Kein Fach", doc.subjectId == null, { scope.launch { container.documents.setSubject(doc, null) } })
            subjects.forEach { s ->
                SelectChip(s.name, doc.subjectId == s.id, { scope.launch { container.documents.setSubject(doc, s.id) } }, color = Color(s.colorArgb), icon = AppIcons.forKey(s.iconKey))
            }
        }

        SectionLabel("Kursmaterial von")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            courses.forEach { c ->
                val linked = item.courses.any { it.id == c.id }
                SelectChip(c.name, linked, {
                    scope.launch { if (linked) container.documents.unlinkFromCourse(doc.id, c.id) else container.documents.linkToCourse(doc.id, c.id) }
                }, color = Color(c.colorArgb), icon = if (linked) Icons.Rounded.Check else AppIcons.forKey(c.iconKey))
            }
        }

        SectionLabel("Termine")
        if (item.lessons.isEmpty()) Text("Keinem Termin zugeordnet.", style = AppTheme.type.body, color = colors.textSecondary)
        item.lessons.sortedByDescending { it.date }.forEach { l ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(colors.chipFill).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).springClick { ctl.dismiss(); actions.openLesson(l.id) }) {
                    Text(l.topic.ifBlank { "Termin" }, style = AppTheme.type.label, color = colors.textPrimary)
                    Text(
                        "${l.dateValue().formatShort()}  ·  ${courses.firstOrNull { it.id == l.courseId }?.name ?: ""}",
                        style = AppTheme.type.labelSmall, color = colors.textTertiary,
                    )
                }
                Box(Modifier.size(38.dp).clip(CircleShape).springClick { scope.launch { container.documents.unlinkFromLesson(doc.id, l.id) } }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.LinkOff, "Lösen", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Einem Termin zuordnen:", style = AppTheme.type.labelSmall, color = colors.textTertiary)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            courses.forEach { c -> SelectChip(c.name, lessonPickerCourse?.id == c.id, { lessonPickerCourse = if (lessonPickerCourse?.id == c.id) null else c }, color = Color(c.colorArgb)) }
        }
        lessonPickerCourse?.let { c ->
            val lessonsFlow = remember(c.id) { container.lessons.forCourse(c.id) }
            val lessons by lessonsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            Spacer(Modifier.height(10.dp))
            LessonChoiceList(lessons, item) { lessonId -> scope.launch { container.documents.linkToLesson(doc.id, lessonId) } }
        }

        Spacer(Modifier.height(26.dp))
        GlassButton("Endgültig löschen", { confirmDelete = true }, icon = Icons.Rounded.DeleteOutline, contentColor = colors.danger)
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "PDF endgültig löschen?",
            message = if (usage > 0) "Die Datei ist $usage× zugeordnet (Kurse/Termine). Sie wird überall entfernt – inklusive aller Notizen." else "Die Datei und alle Notizen werden gelöscht.",
            confirmText = "Löschen",
            danger = true,
            icon = Icons.Rounded.DeleteOutline,
            onConfirm = {
                confirmDelete = false
                container.appScope.launch { container.documents.deletePermanently(doc) }
                actions.toast("PDF gelöscht")
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun LessonChoiceList(lessons: List<LessonWithDetails>, item: DocumentWithLinks, onPick: (Long) -> Unit) {
    val colors = AppTheme.colors
    val sorted = lessons.sortedByDescending { it.lesson.date * 10000 + it.lesson.startMinute }.take(30)
    if (sorted.isEmpty()) Text("Dieser Kurs hat noch keine Termine.", style = AppTheme.type.body, color = colors.textSecondary)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        sorted.forEach { l ->
            val linked = item.lessons.any { it.id == l.lesson.id }
            Row(
                Modifier
                    .fillMaxWidth()
                    .springClick(enabled = !linked) { onPick(l.lesson.id) }
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (linked) AppTheme.accent.copy(alpha = 0.14f) else colors.chipFill)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(l.lesson.dateValue().formatShort(), style = AppTheme.type.label, color = colors.textSecondary, modifier = Modifier.width(96.dp))
                Text(l.lesson.topic.ifBlank { l.subject?.name ?: "Termin" }, style = AppTheme.type.label, color = colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (linked) Icon(Icons.Rounded.Check, null, tint = AppTheme.accent)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = AppTheme.type.labelSmall, color = AppTheme.colors.textTertiary, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 10.dp))
}

/** Exportiert die PDF inkl. Notizen in den Cache (für die Teilen-Funktion). */
suspend fun exportToCache(container: de.nachhilfemanager.app.di.AppContainer, doc: DocumentEntity): File = withContext(Dispatchers.IO) {
    val dir = File(container.context.cacheDir, "export").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val safe = doc.displayName.removeSuffix(".pdf").replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val f = File(dir, "$safe.pdf")
    f.outputStream().use { PdfExporter.export(container, doc, it) }
    f
}
