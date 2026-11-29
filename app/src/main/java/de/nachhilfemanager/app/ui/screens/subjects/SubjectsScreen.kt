package de.nachhilfemanager.app.ui.screens.subjects

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.data.db.DocumentWithLinks
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.SubjectEntity
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.AppTextField
import de.nachhilfemanager.app.ui.components.BottomBarSpace
import de.nachhilfemanager.app.ui.components.CardShape
import de.nachhilfemanager.app.ui.components.ColorPicker
import de.nachhilfemanager.app.ui.components.ConfirmDialog
import de.nachhilfemanager.app.ui.components.EmptyState
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassCard
import de.nachhilfemanager.app.ui.components.GlassIconButton
import de.nachhilfemanager.app.ui.components.GlassKind
import de.nachhilfemanager.app.ui.components.GlassSheet
import de.nachhilfemanager.app.ui.components.IconPicker
import de.nachhilfemanager.app.ui.components.IconTile
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.ScreenHeader
import de.nachhilfemanager.app.ui.components.SegmentedControl
import de.nachhilfemanager.app.ui.components.glass
import de.nachhilfemanager.app.ui.components.pagePadding
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.screens.home.DocumentMiniCard
import de.nachhilfemanager.app.ui.screens.lessons.LessonRow
import de.nachhilfemanager.app.ui.screens.lessons.toggledDone
import de.nachhilfemanager.app.ui.theme.AppIcons
import de.nachhilfemanager.app.ui.theme.AppPalette
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.contentColor
import de.nachhilfemanager.app.ui.theme.readableOn
import de.nachhilfemanager.app.ui.util.appContainer
import de.nachhilfemanager.app.ui.util.dateValue
import de.nachhilfemanager.app.ui.util.formatMedium
import de.nachhilfemanager.app.ui.util.lessonsText
import de.nachhilfemanager.app.ui.util.widthClassOf
import kotlinx.coroutines.launch

/** Materialien eines Fachs: direkt zugeordnete PDFs und PDFs aus Terminen dieses Fachs. */
fun List<DocumentWithLinks>.forSubject(subjectId: Long): List<DocumentWithLinks> =
    filter { d -> d.document.subjectId == subjectId || d.lessons.any { it.subjectId == subjectId } }

@Composable
fun SubjectsScreen() {
    val container = appContainer()
    val actions = LocalAppActions.current
    val subjects by container.subjects.subjects.collectAsStateWithLifecycle(initialValue = emptyList())
    val lessons by container.lessons.all.collectAsStateWithLifecycle(initialValue = emptyList())
    val docs by container.documents.documents.collectAsStateWithLifecycle(initialValue = emptyList())
    val links by container.courses.courseSubjectLinks.collectAsStateWithLifecycle(initialValue = emptyList())
    var editing by remember { mutableStateOf<SubjectEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    val lessonCount = remember(lessons) { lessons.groupingBy { it.lesson.subjectId }.eachCount() }
    val courseCount = remember(links) { links.groupingBy { it.subjectId }.eachCount() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pad = pagePadding(widthClassOf(maxWidth.value))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(250.dp),
            contentPadding = PaddingValues(start = pad, end = pad, bottom = BottomBarSpace),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ScreenHeader("Fächer", overline = "${subjects.size} Fächer · Farben & Symbole frei wählbar") {
                    AccentButton("Neues Fach", { creating = true }, icon = Icons.Rounded.Add)
                }
            }
            if (subjects.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(Icons.Rounded.Interests, "Noch keine Fächer", "Lege Fächer mit eigener Farbe und eigenem Symbol an.")
                }
            }
            items(subjects, key = { it.id }) { s ->
                SubjectCard(
                    s,
                    lessons = lessonCount[s.id] ?: 0,
                    materials = docs.forSubject(s.id).size,
                    courses = courseCount[s.id] ?: 0,
                    onClick = { actions.openSubject(s.id) },
                    onEdit = { editing = s },
                )
            }
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.25f)
                        .springClick { creating = true }
                        .glass(CardShape, GlassKind.Card, shadow = false),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconTile(Icons.Rounded.Add, AppTheme.accent, size = 56.dp)
                        Spacer(Modifier.height(10.dp))
                        Text("Fach hinzufügen", style = AppTheme.type.titleSmall, color = AppTheme.colors.textSecondary)
                    }
                }
            }
        }
    }
    if (creating) SubjectEditorSheet(null) { creating = false }
    editing?.let { SubjectEditorSheet(it) { editing = null } }
}

@Composable
private fun SubjectCard(s: SubjectEntity, lessons: Int, materials: Int, courses: Int, onClick: () -> Unit, onEdit: () -> Unit) {
    val color = Color(s.colorArgb)
    val fg = Color.White
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.25f)
            .springClick(onLongClick = onEdit, onClick = onClick)
            .dropShadow(CardShape, Shadow(radius = 24.dp, color = color.copy(alpha = 0.35f), offset = DpOffset(0.dp, 10.dp)))
            .clip(CardShape)
            .background(Brush.linearGradient(listOf(lerp(color, Color(0xFF3C2FC0), 0.18f), lerp(color, Color.White, 0.12f)), start = Offset.Zero, end = Offset.Infinite))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.05f))), CardShape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Color.White.copy(alpha = 0.12f), size.height * 0.62f, Offset(size.width * 1.0f, size.height * 0.05f))
            drawCircle(Color.White.copy(alpha = 0.08f), size.height * 0.30f, Offset(size.width * 0.12f, size.height * 1.02f))
        }
        Icon(
            AppIcons.forKey(s.iconKey), null, tint = Color.White.copy(alpha = 0.16f),
            modifier = Modifier.size(130.dp).align(Alignment.BottomEnd).padding(bottom = 4.dp, end = 4.dp),
        )
        Column(Modifier.padding(22.dp).fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.forKey(s.iconKey), null, tint = fg, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(PillShape).background(Color.White.copy(alpha = 0.18f)).springClick(pressedScale = 0.85f, onClick = onEdit),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.MoreHoriz, "Bearbeiten", tint = fg) }
            }
            Spacer(Modifier.weight(1f))
            Text(s.name, style = AppTheme.type.headline, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(
                "${lessonsText(lessons)}  ·  $materials PDFs  ·  $courses ${if (courses == 1) "Kurs" else "Kurse"}",
                style = AppTheme.type.labelSmall, color = fg.copy(alpha = 0.88f), maxLines = 1,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Editor
// ---------------------------------------------------------------------------------------------

@Composable
fun SubjectEditorSheet(subject: SubjectEntity?, onDismiss: () -> Unit) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    var name by remember { mutableStateOf(subject?.name ?: "") }
    var color by remember { mutableStateOf(Color(subject?.colorArgb ?: AppPalette.colors[0].toArgb())) }
    var icon by remember { mutableStateOf(subject?.iconKey ?: "lightbulb") }
    var confirmDelete by remember { mutableStateOf(false) }

    GlassSheet(onDismiss = onDismiss, title = if (subject == null) "Neues Fach" else "Fach bearbeiten", icon = Icons.Rounded.Interests, maxWidth = 720.dp) { ctl ->
        // Live-Vorschau
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(lerp(color, Color(0xFF3C2FC0), 0.18f), lerp(color, Color.White, 0.12f))))
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                Icon(AppIcons.forKey(icon), null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(16.dp))
            Text(name.ifBlank { "Fachname" }, style = AppTheme.type.headline, color = Color.White)
        }
        Spacer(Modifier.height(20.dp))
        AppTextField(name, { name = it }, label = "Name", placeholder = "z. B. Mathematik", capitalization = KeyboardCapitalization.Words)
        Label("Farbe")
        ColorPicker(color, { color = it })
        Label("Symbol")
        IconPicker(AppIcons.subjectIcons, icon, color, { icon = it })
        Spacer(Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AccentButton(
                if (subject == null) "Fach anlegen" else "Speichern",
                {
                    scope.launch {
                        if (subject == null) container.subjects.create(name, color.toArgb(), icon)
                        else container.subjects.update(subject.copy(name = name, colorArgb = color.toArgb(), iconKey = icon))
                        actions.toast(if (subject == null) "Fach angelegt" else "Fach gespeichert")
                        ctl.dismiss()
                    }
                },
                icon = Icons.Rounded.Check,
                color = color,
                enabled = name.isNotBlank(),
            )
            if (subject != null) {
                Spacer(Modifier.weight(1f))
                GlassButton("Löschen", { confirmDelete = true }, icon = Icons.Rounded.DeleteOutline, contentColor = colors.danger)
            }
        }
    }
    if (confirmDelete && subject != null) {
        ConfirmDialog(
            title = "\"${subject.name}\" löschen?",
            message = "Termine und Materialien bleiben erhalten, verlieren aber die Zuordnung zu diesem Fach.",
            confirmText = "Löschen",
            danger = true,
            icon = Icons.Rounded.DeleteOutline,
            onConfirm = {
                confirmDelete = false
                scope.launch { container.subjects.delete(subject.id) }
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = AppTheme.type.labelSmall, color = AppTheme.colors.textTertiary, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 12.dp))
}

// ---------------------------------------------------------------------------------------------
// Detail
// ---------------------------------------------------------------------------------------------

private enum class SubjectTab(val label: String) { Lessons("Termine"), Topics("Themen"), Materials("Materialien") }

@Composable
fun SubjectDetailScreen(id: Long) {
    val container = appContainer()
    val actions = LocalAppActions.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val subject by container.subjects.subject(id).collectAsStateWithLifecycle(initialValue = null)
    val lessons by container.lessons.forSubject(id).collectAsStateWithLifecycle(initialValue = emptyList())
    val docs by container.documents.documents.collectAsStateWithLifecycle(initialValue = emptyList())
    var tab by rememberSaveable { mutableStateOf(SubjectTab.Lessons) }
    var editing by remember { mutableStateOf(false) }
    val s = subject ?: return
    val color = Color(s.colorArgb)
    val materials = remember(docs, id) { docs.forSubject(id).map { it.document } }
    val topics = remember(lessons) { lessons.filter { it.lesson.topic.isNotBlank() && it.lesson.status != LessonStatus.CANCELLED } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pad = pagePadding(widthClassOf(maxWidth.value))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = pad, end = pad, bottom = BottomBarSpace),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ScreenHeader(s.name, overline = "Fach", showBack = true) {
                    GlassIconButton(Icons.Rounded.Edit, "Bearbeiten", { editing = true }, size = 48.dp)
                }
            }
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .dropShadow(CardShape, Shadow(radius = 26.dp, color = color.copy(alpha = 0.35f), offset = DpOffset(0.dp, 12.dp)))
                        .clip(CardShape)
                        .background(Brush.linearGradient(listOf(lerp(color, Color(0xFF3C2FC0), 0.2f), lerp(color, Color.White, 0.14f))))
                        .padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.forKey(s.iconKey), null, tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                    Spacer(Modifier.width(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        HeroStat(lessons.size.toString(), "Termine")
                        HeroStat(lessons.count { it.lesson.status == LessonStatus.DONE }.toString(), "erledigt")
                        HeroStat(topics.size.toString(), "Themen")
                        HeroStat(materials.size.toString(), "PDFs")
                    }
                }
            }
            item {
                SegmentedControl(SubjectTab.entries.toList(), tab, { tab = it }, { it.label }, Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(top = 6.dp))
            }
            when (tab) {
                SubjectTab.Lessons -> {
                    if (lessons.isEmpty()) item { EmptyHint(Icons.Rounded.EventNote, "Noch keine Termine in diesem Fach.") }
                    items(lessons, key = { it.lesson.id }) { item ->
                        LessonRow(
                            item, { actions.openLesson(item.lesson.id) },
                            { scope.launch { container.lessons.setStatus(item.lesson.id, item.lesson.status.toggledDone()) } },
                            showCourse = true,
                        )
                    }
                }
                SubjectTab.Topics -> {
                    if (topics.isEmpty()) item { EmptyHint(Icons.Rounded.Lightbulb, "Behandelte Themen erscheinen hier, sobald Termine ein Thema haben.") }
                    items(topics, key = { "t-${it.lesson.id}" }) { item ->
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp), onClick = { actions.openLesson(item.lesson.id) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(PillShape).background(if (item.lesson.status == LessonStatus.DONE) colors.success else color))
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.lesson.topic, style = AppTheme.type.titleSmall, color = colors.textPrimary)
                                    Text(
                                        listOfNotNull(item.lesson.dateValue().formatMedium(), item.course?.name).joinToString("  ·  "),
                                        style = AppTheme.type.bodySmall, color = colors.textSecondary,
                                    )
                                    if (item.lesson.content.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(item.lesson.content, style = AppTheme.type.bodySmall, color = colors.textTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
                SubjectTab.Materials -> {
                    if (materials.isEmpty()) item { EmptyHint(Icons.Rounded.FolderOpen, "Keine Materialien für dieses Fach. Ordne PDFs in den Materialien einem Fach zu.") }
                    else item {
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            materials.forEachIndexed { i, doc ->
                                DocumentMiniCard(doc) { actions.openReader(materials.map { it.id }, i) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (editing) SubjectEditorSheet(s) { editing = false }
}

@Composable
private fun HeroStat(value: String, label: String) {
    Column {
        Text(value, style = AppTheme.type.number, color = Color.White)
        Text(label, style = AppTheme.type.labelSmall, color = Color.White.copy(alpha = 0.85f))
    }
}

@Composable
private fun EmptyHint(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, AppTheme.accent, size = 46.dp)
        Spacer(Modifier.width(14.dp))
        Text(text, style = AppTheme.type.body, color = AppTheme.colors.textSecondary)
    }
}
