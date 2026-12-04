package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nachhilfemanager.skizze.SketchViewModel
import de.nachhilfemanager.skizze.model.FolderInfo
import de.nachhilfemanager.skizze.model.NoteInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Cover-Farben (Notizbuch-Einbände) und Ordnerfarben. */
val COVER_COLORS = listOf(0xFF3E7BFA, 0xFFF2655E, 0xFFFFA35C, 0xFFF5C542, 0xFF34A853, 0xFF1C9AA6, 0xFF8E5CF7, 0xFFE0569B, 0xFF5D4037, 0xFF2B2D33).map { it.toInt() }

/** Cover-Symbole: Name und Zeichnung (24er-Raster). */
val COVER_ICONS: List<Pair<String, DrawScope.(Color) -> Unit>> = listOf(
    Pair<String, DrawScope.(Color) -> Unit>("Heft") { c -> val st = Stroke(1.6f, cap = StrokeCap.Round); drawRoundRect(c, Offset(5f, 3f), Size(14f, 18f), androidx.compose.ui.geometry.CornerRadius(2f), style = st); drawLine(c, Offset(8f, 3f), Offset(8f, 21f), 1.6f); drawLine(c, Offset(11f, 8f), Offset(16f, 8f), 1.4f, StrokeCap.Round) },
    Pair<String, DrawScope.(Color) -> Unit>("Chemie") { c -> val st = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round); drawPath(Path().apply { moveTo(9f, 3f); lineTo(9f, 10f); lineTo(4f, 19f); quadraticTo(3.5f, 21f, 6f, 21f); lineTo(18f, 21f); quadraticTo(20.5f, 21f, 20f, 19f); lineTo(15f, 10f); lineTo(15f, 3f) }, c, style = st); drawLine(c, Offset(8f, 3f), Offset(16f, 3f), 1.6f, StrokeCap.Round); drawCircle(c, 1.2f, Offset(10f, 17f)); drawCircle(c, 1.5f, Offset(14f, 15f)) },
    Pair<String, DrawScope.(Color) -> Unit>("Atom") { c -> val st = Stroke(1.4f); drawOval(c, Offset(2f, 8.5f), Size(20f, 7f), style = st); rotate(60f) { drawOval(c, Offset(2f, 8.5f), Size(20f, 7f), style = st) }; rotate(-60f) { drawOval(c, Offset(2f, 8.5f), Size(20f, 7f), style = st) }; drawCircle(c, 1.8f, Offset(12f, 12f)) },
    Pair<String, DrawScope.(Color) -> Unit>("Mathe") { c -> drawLine(c, Offset(4f, 7f), Offset(10f, 7f), 1.8f, StrokeCap.Round); drawLine(c, Offset(7f, 4f), Offset(7f, 10f), 1.8f, StrokeCap.Round); drawLine(c, Offset(14f, 7f), Offset(20f, 7f), 1.8f, StrokeCap.Round); drawLine(c, Offset(4.5f, 14.5f), Offset(9.5f, 19.5f), 1.8f, StrokeCap.Round); drawLine(c, Offset(9.5f, 14.5f), Offset(4.5f, 19.5f), 1.8f, StrokeCap.Round); drawLine(c, Offset(14f, 15.5f), Offset(20f, 15.5f), 1.8f, StrokeCap.Round); drawLine(c, Offset(14f, 18.5f), Offset(20f, 18.5f), 1.8f, StrokeCap.Round) },
    Pair<String, DrawScope.(Color) -> Unit>("Globus") { c -> val st = Stroke(1.5f); drawCircle(c, 9f, Offset(12f, 12f), style = st); drawOval(c, Offset(8f, 3f), Size(8f, 18f), style = st); drawLine(c, Offset(3f, 12f), Offset(21f, 12f), 1.5f) },
    Pair<String, DrawScope.(Color) -> Unit>("Musik") { c -> drawLine(c, Offset(9f, 17f), Offset(9f, 5f), 1.7f); drawLine(c, Offset(18f, 15f), Offset(18f, 3f), 1.7f); drawLine(c, Offset(9f, 5f), Offset(18f, 3f), 2.2f); drawCircle(c, 2.6f, Offset(6.8f, 17.5f)); drawCircle(c, 2.6f, Offset(15.8f, 15.5f)) },
    Pair<String, DrawScope.(Color) -> Unit>("Sprache") { c -> val st = Stroke(1.6f, join = StrokeJoin.Round); drawPath(Path().apply { moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 16f); lineTo(10f, 16f); lineTo(5f, 20f); lineTo(6f, 16f); lineTo(3f, 16f); close() }, c, style = st); drawLine(c, Offset(7f, 9f), Offset(17f, 9f), 1.4f, StrokeCap.Round); drawLine(c, Offset(7f, 12.5f), Offset(13f, 12.5f), 1.4f, StrokeCap.Round) },
    Pair<String, DrawScope.(Color) -> Unit>("Idee") { c -> val st = Stroke(1.6f, cap = StrokeCap.Round); drawPath(Path().apply { moveTo(9f, 16f); cubicTo(9f, 13f, 5f, 12f, 5f, 8.5f); cubicTo(5f, 4.5f, 8.5f, 2.5f, 12f, 2.5f); cubicTo(15.5f, 2.5f, 19f, 4.5f, 19f, 8.5f); cubicTo(19f, 12f, 15f, 13f, 15f, 16f); close() }, c, style = st); drawLine(c, Offset(9.5f, 19f), Offset(14.5f, 19f), 1.6f, StrokeCap.Round); drawLine(c, Offset(10.5f, 21.5f), Offset(13.5f, 21.5f), 1.6f, StrokeCap.Round) },
    Pair<String, DrawScope.(Color) -> Unit>("Herz") { c -> drawPath(Path().apply { moveTo(12f, 20f); cubicTo(4f, 14f, 2f, 10f, 4f, 6.5f); cubicTo(6f, 3f, 10.5f, 3.5f, 12f, 7f); cubicTo(13.5f, 3.5f, 18f, 3f, 20f, 6.5f); cubicTo(22f, 10f, 20f, 14f, 12f, 20f); close() }, c) },
    Pair<String, DrawScope.(Color) -> Unit>("Stern") { c -> starGlyph(c, filled = true) },
)

/**
 * Startseite wie in Samsung Notes: links Ordner, rechts die Notizen als Karten (Cover oder Vorschau der ersten
 * Seite), unten rechts „+“ für eine neue Notiz. Lange drücken auf eine Karte: umbenennen, Cover, verschieben, löschen.
 */
@Composable
fun NotesHome(vm: SketchViewModel, onImport: () -> Unit = {}) {
    var renameNote by remember { mutableStateOf<NoteInfo?>(null) }
    var coverNote by remember { mutableStateOf<NoteInfo?>(null) }
    var moveNote by remember { mutableStateOf<NoteInfo?>(null) }
    var deleteNote by remember { mutableStateOf<NoteInfo?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var importHelp by remember { mutableStateOf(false) }
    var editFolder by remember { mutableStateOf<FolderInfo?>(null) }
    val folder = vm.folders.firstOrNull { it.id == vm.libraryFolder }
    val shown = vm.notes.filter { vm.libraryFolder == null || it.folderId == vm.libraryFolder }

    Surface(Modifier.fillMaxSize().testTag("startseite"), color = MaterialTheme.colorScheme.background) {
        Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // --- Ordner ---
            Column(Modifier.width(260.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, bottom = 18.dp)) {
                    AppLogo(30.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Skizzenblock", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                FolderRow("Alle Notizen", null, vm.notes.size, vm.libraryFolder == null, onClick = { vm.selectLibraryFolder(null) }, onLong = {})
                Spacer(Modifier.height(8.dp))
                Text("Ordner", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp))
                vm.folders.forEach { f ->
                    FolderRow(f.name, f.color, vm.notes.count { it.folderId == f.id }, vm.libraryFolder == f.id, onClick = { vm.selectLibraryFolder(f.id) }, onLong = { editFolder = f })
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { newFolder = true }.padding(horizontal = 12.dp, vertical = 10.dp)
                        .semantics { contentDescription = "Neuer Ordner" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Neuer Ordner", color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)
                }
            }
            // --- Notizen ---
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(start = 28.dp, top = 56.dp, bottom = 18.dp)) {
                        Text(folder?.name ?: "Alle Notizen", fontSize = 34.sp, fontWeight = FontWeight.Normal)
                        Text(if (shown.size == 1) "1 Notiz" else "${shown.size} Notizen", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (shown.isEmpty()) {
                        Text(
                            "Noch keine Notizen in diesem Ordner. Tippe auf +, um eine anzulegen.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 28.dp),
                        )
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(170.dp),
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(shown, key = { it.id }) { n ->
                            NoteCard(
                                vm, n,
                                onOpen = { vm.openNote(n.id) },
                                onRename = { renameNote = n }, onCover = { coverNote = n }, onMove = { moveNote = n }, onDelete = { deleteNote = n },
                            )
                        }
                    }
                }
                // Samsung-Notes-Datei öffnen
                Row(
                    Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 24.dp).clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .clickable { importHelp = true }.padding(horizontal = 16.dp, vertical = 10.dp)
                        .semantics { contentDescription = "Samsung-Notes-Datei öffnen" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.FileOpen, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Samsung-Notes-Datei öffnen", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                }
                // Neue Notiz
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(28.dp).size(64.dp).shadow(10.dp, CircleShape).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFFFFA35C), Color(0xFFF2655E), Color(0xFFB74FD6))))
                        .clickable { vm.newNote() }.semantics { contentDescription = "Neue Notiz" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(32.dp)) }
            }
        }
    }

    if (importHelp) {
        AlertDialog(
            onDismissRequest = { importHelp = false },
            title = { Text("Samsung-Notes-Notiz holen") },
            text = {
                Text(
                    "Samsung Notes speichert Notizen nicht als Dateien – darum tauchen sie in der Dateiauswahl nicht auf.\n\n" +
                        "Am einfachsten: In Samsung Notes die Notiz öffnen → Teilen → „Samsung Notes-Datei“ → Skizzenblock.\n\n" +
                        "Liegt schon eine .sdocx-Datei auf dem Tablet (z. B. in „Download“), kannst du sie hier auswählen.",
                )
            },
            confirmButton = { TextButton(onClick = { importHelp = false; onImport() }, modifier = Modifier.testTag("importDateiWaehlen")) { Text("Datei wählen") } },
            dismissButton = { TextButton(onClick = { importHelp = false }) { Text("Abbrechen") } },
        )
    }
    renameNote?.let { n -> NameDialog("Notiz umbenennen", n.title, onSave = { vm.renameNote(n.id, it) }, onDismiss = { renameNote = null }) }
    coverNote?.let { n -> CoverDialog(vm, n, onDismiss = { coverNote = null }) }
    moveNote?.let { n ->
        AlertDialog(
            onDismissRequest = { moveNote = null },
            title = { Text("In Ordner verschieben") },
            text = {
                Column {
                    FolderRow("Kein Ordner", null, 0, n.folderId == null, onClick = { vm.moveNote(n.id, null); moveNote = null }, onLong = {}, showCount = false)
                    vm.folders.forEach { f -> FolderRow(f.name, f.color, 0, n.folderId == f.id, onClick = { vm.moveNote(n.id, f.id); moveNote = null }, onLong = {}, showCount = false) }
                    if (vm.folders.isEmpty()) Text("Noch keine Ordner – links „Neuer Ordner“.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { moveNote = null }) { Text("Schließen") } },
        )
    }
    deleteNote?.let { n ->
        AlertDialog(
            onDismissRequest = { deleteNote = null },
            title = { Text("„${n.title}“ löschen?") },
            text = { Text("Die Notiz wird endgültig gelöscht.") },
            confirmButton = { TextButton(onClick = { vm.deleteNote(n.id); deleteNote = null }) { Text("Löschen", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteNote = null }) { Text("Abbrechen") } },
        )
    }
    if (newFolder) FolderDialog("Neuer Ordner", "", COVER_COLORS[0], onSave = { name, color -> vm.createFolder(name, color) }, onDelete = null, onDismiss = { newFolder = false })
    editFolder?.let { f ->
        FolderDialog("Ordner bearbeiten", f.name, f.color, onSave = { name, color -> vm.renameFolder(f.id, name); vm.recolorFolder(f.id, color) }, onDelete = { vm.deleteFolder(f.id) }, onDismiss = { editFolder = null })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(name: String, color: Int?, count: Int, selected: Boolean, onClick: () -> Unit, onLong: () -> Unit, showCount: Boolean = true) {
    val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.background.copy(alpha = 0f), tween(ONE_UI_SHORT), label = "ordner")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg).combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 12.dp, vertical = 10.dp).semantics { contentDescription = "Ordner $name" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (color == null) Icon(Icons.Rounded.Notes, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else Icon(Icons.Rounded.Folder, null, tint = Color(color))
        Spacer(Modifier.width(12.dp))
        Text(name, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (showCount) Text("$count", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(vm: SketchViewModel, n: NoteInfo, onOpen: () -> Unit, onRename: () -> Unit, onCover: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.55f), label = "karte")
    val folder = vm.folders.firstOrNull { it.id == n.folderId }
    Column(
        Modifier
            .graphicsLayer { scaleX = press; scaleY = press }
            .combinedClickable(interactionSource = src, indication = null, onClick = onOpen, onLongClick = { menu = true })
            .semantics { contentDescription = "Notiz ${n.title}" },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).shadow(6.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))) {
            NoteCover(vm, n, Modifier.fillMaxSize())
            if (n.id == vm.currentNoteId) {
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Offen", fontSize = 11.sp, color = Color.White)
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Umbenennen") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("Cover") }, onClick = { menu = false; onCover() })
                DropdownMenuItem(text = { Text("In Ordner verschieben") }, onClick = { menu = false; onMove() })
                DropdownMenuItem(text = { Text("Löschen", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(n.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            folder?.let { Box(Modifier.size(8.dp).clip(CircleShape).background(Color(it.color))); Spacer(Modifier.width(5.dp)) }
            Text(dateLabel(n.modified), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Cover (Farbe + Symbol + Titel) oder Vorschau der ersten Seite auf ihrem Papier. */
@Composable
fun NoteCover(vm: SketchViewModel, n: NoteInfo, modifier: Modifier = Modifier) {
    if (n.coverColor != 0) {
        val base = Color(n.coverColor)
        Box(modifier.background(Brush.linearGradient(listOf(base, base.copy(red = base.red * 0.78f, green = base.green * 0.78f, blue = base.blue * 0.78f))))) {
            // Buchrücken
            Box(Modifier.fillMaxHeight().width(14.dp).background(Color.Black.copy(alpha = 0.16f)))
            Canvas(Modifier.align(Alignment.Center).size(64.dp)) {
                val k = size.width / 24f
                scale(k, k, pivot = Offset.Zero) { COVER_ICONS[n.coverIcon.coerceIn(0, COVER_ICONS.size - 1)].second(this, Color.White) }
            }
            Text(
                n.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp, end = 10.dp, bottom = 12.dp),
            )
        }
    } else {
        val t = remember(n.id, n.modified) { vm.firstTemplateOf(n.id) }
        Box(modifier.background(Color(vm.pageColor))) {
            val custom = t.custom?.let { vm.templateThumbs[it] }
            if (custom != null) Image(custom.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            else TemplatePreview(t.background, Color(vm.pageColor), Modifier.fillMaxSize())
            vm.noteThumbs[n.id]?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        }
    }
}

@Composable
private fun CoverDialog(vm: SketchViewModel, n: NoteInfo, onDismiss: () -> Unit) {
    var color by remember { mutableIntStateOf(n.coverColor) }
    var icon by remember { mutableIntStateOf(n.coverIcon) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cover") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Box(Modifier.width(110.dp).aspectRatio(0.72f).shadow(6.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))) {
                    NoteCover(vm, n.copy(coverColor = color, coverIcon = icon), Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f)) {
                    Text("Farbe", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).border(1.5.dp, if (color == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { color = 0 }.semantics { contentDescription = "Ohne Cover" },
                            contentAlignment = Alignment.Center,
                        ) { Text("–", fontSize = 14.sp) }
                        Spacer(Modifier.width(4.dp))
                    }
                    COVER_COLORS.chunked(5).forEach { row -> Row { row.forEach { c -> Swatch(Color(c), c == color, size = 28.dp) { color = c } } } }
                    Text("Symbol", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                    COVER_ICONS.indices.chunked(5).forEach { row ->
                        Row {
                            row.forEach { k ->
                                val sel = k == icon
                                Box(
                                    Modifier.padding(2.dp).size(40.dp).clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                                        .clickable(role = Role.RadioButton) { icon = k; if (color == 0) color = COVER_COLORS[0] }
                                        .semantics { contentDescription = "Symbol ${COVER_ICONS[k].first}" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Canvas(Modifier.size(24.dp)) { COVER_ICONS[k].second(this, if (sel) Color(0xFF3E7BFA) else Color(0xFF3A3A3A)) }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.setCover(n.id, color, icon); onDismiss() }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
fun NameDialog(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth().testTag("nameFeld")) },
        confirmButton = { TextButton(onClick = { onSave(name.trim()); onDismiss() }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun FolderDialog(title: String, initialName: String, initialColor: Int, onSave: (String, Int) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableIntStateOf(initialColor) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(name, { name = it.take(60) }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth().testTag("ordnerName"))
                Spacer(Modifier.height(10.dp))
                COVER_COLORS.chunked(5).forEach { row -> Row { row.forEach { c -> Swatch(Color(c), c == color, size = 28.dp) { color = c } } } }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim().ifEmpty { "Ordner" }, color); onDismiss() }) { Text("Speichern") } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = { onDelete(); onDismiss() }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
            }
        },
    )
}

private fun dateLabel(t: Long): String = SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.GERMANY).format(Date(t))
