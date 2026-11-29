package de.nachhilfemanager.app.ui.screens.courses

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.data.db.CourseEntity
import de.nachhilfemanager.app.data.db.StudentEntity
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.AppTextField
import de.nachhilfemanager.app.ui.components.Avatar
import de.nachhilfemanager.app.ui.components.CloseCircle
import de.nachhilfemanager.app.ui.components.ColorPicker
import de.nachhilfemanager.app.ui.components.ConfirmDialog
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassSheet
import de.nachhilfemanager.app.ui.components.IconPicker
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.SelectChip
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.screens.home.avatarColor
import de.nachhilfemanager.app.ui.theme.AppIcons
import de.nachhilfemanager.app.ui.theme.AppPalette
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.contentColor
import de.nachhilfemanager.app.ui.util.appContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Kurs anlegen oder bearbeiten. Beim Bearbeiten werden Änderungen automatisch gespeichert.
 */
@Composable
fun CourseEditorSheet(course: CourseEntity?, onDismiss: () -> Unit, onCreated: (Long) -> Unit) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    val isNew = course == null
    val allSubjects by container.subjects.subjects.collectAsStateWithLifecycle(initialValue = emptyList())

    var name by remember { mutableStateOf(course?.name ?: "") }
    var description by remember { mutableStateOf(course?.description ?: "") }
    var color by remember { mutableStateOf(Color(course?.colorArgb ?: AppPalette.colors[(System.currentTimeMillis() % AppPalette.colors.size).toInt()].toArgb())) }
    var icon by remember { mutableStateOf(course?.iconKey ?: "school") }
    var cover by remember { mutableIntStateOf(course?.coverStyle ?: 0) }
    val selectedSubjects = remember { mutableStateListOf<Long>() }
    var subjectsLoaded by remember { mutableStateOf(isNew) }
    val newStudents = remember { mutableStateListOf<String>() }
    var studentInput by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var removeStudent by remember { mutableStateOf<StudentEntity?>(null) }
    val existingStudents by (if (course != null) container.courses.students(course.id) else kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(course?.id) {
        if (course != null) {
            selectedSubjects.clear()
            selectedSubjects.addAll(container.courses.subjectIds(course.id))
            subjectsLoaded = true
        }
    }

    fun buildCourse(base: CourseEntity) = base.copy(
        name = name.trim().ifEmpty { base.name },
        description = description.trim(),
        colorArgb = color.toArgb(),
        iconKey = icon,
        coverStyle = cover,
    )

    // Autosave beim Bearbeiten
    if (course != null) {
        LaunchedEffect(name, description, color, icon, cover, selectedSubjects.toList(), subjectsLoaded) {
            if (!subjectsLoaded) return@LaunchedEffect
            delay(350)
            container.courses.update(buildCourse(course), selectedSubjects.toList())
        }
    }

    GlassSheet(
        onDismiss = {
            if (course != null && subjectsLoaded) {
                container.appScope.launch { container.courses.update(buildCourse(course), selectedSubjects.toList()) }
            }
            onDismiss()
        },
        title = if (isNew) "Neuer Kurs" else "Kurs bearbeiten",
        icon = Icons.Rounded.School,
        maxWidth = 760.dp,
    ) { ctl ->
        CoursePreview(name.ifBlank { "Kursname" }, description, color, icon, cover)
        Spacer(Modifier.height(22.dp))
        AppTextField(name, { name = it }, label = "Kursname", placeholder = "z. B. Mathematik Nachhilfe", capitalization = KeyboardCapitalization.Words)
        Spacer(Modifier.height(14.dp))
        AppTextField(description, { description = it }, label = "Beschreibung", placeholder = "Ziele, Klassenstufe, Besonderheiten …", singleLine = false, minLines = 2)

        SectionLabel("Farbe")
        ColorPicker(color, { color = it })

        SectionLabel("Symbol")
        IconPicker(AppIcons.courseIcons, icon, color, { icon = it })

        SectionLabel("Titelbild")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CoverNames.forEachIndexed { i, label ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.springClick { cover = i }) {
                    Box(
                        Modifier
                            .size(width = 92.dp, height = 58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(if (cover == i) 3.dp else 1.dp, if (cover == i) color else colors.divider, RoundedCornerShape(16.dp)),
                    ) { CoverPattern(i, color, Modifier.matchParentSize()) }
                    Spacer(Modifier.height(4.dp))
                    Text(label, style = AppTheme.type.labelSmall, color = colors.textSecondary)
                }
            }
        }

        SectionLabel("Fächer")
        if (allSubjects.isEmpty()) {
            Text("Lege zuerst Fächer im Bereich \"Fächer\" an.", style = AppTheme.type.body, color = colors.textSecondary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            allSubjects.forEach { s ->
                val sel = s.id in selectedSubjects
                SelectChip(
                    s.name, sel,
                    onClick = { if (sel) selectedSubjects.remove(s.id) else selectedSubjects.add(s.id) },
                    color = Color(s.colorArgb),
                    icon = AppIcons.forKey(s.iconKey),
                )
            }
            SelectChip("Neues Fach", false, onClick = { actions.newSubject() }, icon = Icons.Rounded.Add)
        }

        SectionLabel("Schüler")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            existingStudents.forEachIndexed { i, s ->
                StudentChip(s.name, avatarColor(i)) { removeStudent = s }
            }
            newStudents.forEachIndexed { i, s ->
                StudentChip(s, avatarColor(existingStudents.size + i)) { newStudents.removeAt(i) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppTextField(studentInput, { studentInput = it }, Modifier.weight(1f), placeholder = "Name des Schülers / der Schülerin", capitalization = KeyboardCapitalization.Words)
            Spacer(Modifier.width(10.dp))
            GlassButton("Hinzufügen", {
                val n = studentInput.trim()
                if (n.isNotEmpty()) {
                    if (course != null) scope.launch { container.courses.addStudent(course.id, n) } else newStudents.add(n)
                    studentInput = ""
                }
            }, icon = Icons.Rounded.Add, enabled = studentInput.isNotBlank())
        }

        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isNew) {
                AccentButton(
                    "Kurs anlegen",
                    {
                        scope.launch {
                            val pending = studentInput.trim()
                            val names = newStudents.toList() + listOfNotNull(pending.ifEmpty { null })
                            val id = container.courses.create(
                                CourseEntity(name = name.trim(), description = description.trim(), colorArgb = color.toArgb(), iconKey = icon, coverStyle = cover),
                                selectedSubjects.toList(),
                                names,
                            )
                            onCreated(id)
                        }
                    },
                    icon = Icons.Rounded.Check,
                    color = color,
                    enabled = name.isNotBlank(),
                )
            } else {
                AccentButton("Fertig", { ctl.dismiss() }, icon = Icons.Rounded.Check, color = color)
                Spacer(Modifier.weight(1f))
                GlassButton("Kurs löschen", { confirmDelete = true }, icon = Icons.Rounded.DeleteOutline, contentColor = colors.danger)
            }
        }
        if (!isNew) {
            Spacer(Modifier.height(8.dp))
            Text("Änderungen werden automatisch gespeichert.", style = AppTheme.type.labelSmall, color = colors.textTertiary)
        }
    }

    if (confirmDelete && course != null) {
        ConfirmDialog(
            title = "\"${course.name}\" löschen?",
            message = "Der Kurs mit allen Schülern und Terminen wird gelöscht. PDF-Dateien bleiben in den Materialien erhalten.",
            confirmText = "Endgültig löschen",
            danger = true,
            icon = Icons.Rounded.DeleteOutline,
            onConfirm = {
                confirmDelete = false
                container.appScope.launch { container.courses.delete(course.id) }
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    removeStudent?.let { s ->
        ConfirmDialog(
            title = "${s.name} entfernen?",
            message = "Der Schüler wird aus dem Kurs entfernt. Termine und Dokumentation bleiben erhalten.",
            confirmText = "Entfernen",
            danger = true,
            onConfirm = { removeStudent = null; scope.launch { container.courses.deleteStudent(s.id) } },
            onDismiss = { removeStudent = null },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Spacer(Modifier.height(24.dp))
    Text(text.uppercase(), style = AppTheme.type.labelSmall, color = AppTheme.colors.textTertiary, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
}

@Composable
private fun StudentChip(name: String, color: Color, onRemove: () -> Unit) {
    val colors = AppTheme.colors
    Row(
        Modifier.clip(PillShape).background(colors.chipFill).padding(start = 5.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name, color, size = 32.dp)
        Spacer(Modifier.width(8.dp))
        Text(name, style = AppTheme.type.label, color = colors.textPrimary)
        CloseCircle(onRemove)
    }
}

val CoverNames = listOf("Kreise", "Wellen", "Punkte", "Streifen")

/** Dekorative Kurs-Titelgrafik. */
@Composable
fun CoverPattern(style: Int, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.background(Brush.linearGradient(listOf(lerp(color, Color(0xFF3B2FC9), 0.22f), lerp(color, Color.White, 0.18f))))) {
        val w = size.width; val h = size.height
        val white = Color.White
        when (style) {
            0 -> {
                drawCircle(white.copy(alpha = 0.16f), h * 0.9f, Offset(w * 0.9f, 0f))
                drawCircle(white.copy(alpha = 0.10f), h * 0.6f, Offset(w * 0.15f, h * 1.1f))
                drawCircle(white.copy(alpha = 0.20f), h * 0.18f, Offset(w * 0.55f, h * 0.35f))
            }
            1 -> for (i in 0..3) {
                val p = Path()
                val y0 = h * (0.25f + i * 0.22f)
                p.moveTo(0f, y0)
                var x = 0f
                while (x <= w) {
                    p.quadraticTo(x + w * 0.12f, y0 - h * 0.18f, x + w * 0.25f, y0)
                    p.quadraticTo(x + w * 0.37f, y0 + h * 0.18f, x + w * 0.5f, y0)
                    x += w * 0.5f
                }
                drawPath(p, white.copy(alpha = 0.10f + i * 0.04f), style = Stroke(width = h * 0.06f))
            }
            2 -> {
                val step = h / 5f
                var y = step / 2
                var row = 0
                while (y < h) {
                    var x = if (row % 2 == 0) step / 2 else step
                    while (x < w) {
                        drawCircle(white.copy(alpha = 0.10f + 0.20f * (x / w)), step * 0.14f, Offset(x, y))
                        x += step
                    }
                    y += step; row++
                }
            }
            else -> {
                var x = -h
                while (x < w) {
                    val p = Path().apply { moveTo(x, h); lineTo(x + h, 0f); lineTo(x + h + h * 0.22f, 0f); lineTo(x + h * 0.22f, h); close() }
                    drawPath(p, white.copy(alpha = 0.10f))
                    x += h * 0.6f
                }
            }
        }
    }
}

@Composable
private fun CoursePreview(name: String, description: String, color: Color, icon: String, cover: Int) {
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxWidth().height(132.dp).clip(shape)) {
        CoverPattern(cover, color, Modifier.matchParentSize())
        Row(Modifier.padding(22.dp).align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                Icon(AppIcons.forKey(icon), null, tint = color.contentColor().let { if (it == Color.White) Color.White else it }, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(name, style = AppTheme.type.headline, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (description.isNotBlank()) Text(description, style = AppTheme.type.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

