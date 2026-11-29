package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import de.nachhilfemanager.skizze.SketchViewModel
import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.PageFormat
import de.nachhilfemanager.skizze.model.Stroke

/** Aktionen, die Android-Kontext brauchen (Samsung Notes öffnen, Zwischenablage, Teilen). */
interface SketchActions {
    fun openInNotes()
    fun copyImage()
    fun share()
}

/** Dialoge, die die Aktivität nach einem Export anzeigen lässt. */
enum class ExportDialog { NONE, NOTES_HINT, NOTES_FALLBACK }

@Composable
fun SketchScreen(
    vm: SketchViewModel,
    actions: SketchActions,
    busy: Boolean,
    exportDialog: ExportDialog,
    downloadsPath: String,
    onDismissDialog: () -> Unit,
    snackbar: SnackbarHostState,
) {
    val dark = isSystemInDarkTheme()
    var topPadPx by remember { mutableStateOf(0f) }
    var bottomPadPx by remember { mutableStateOf(0f) }
    var rootHeight by remember { mutableStateOf(0f) }
    var confirmClear by remember { mutableStateOf(false) }
    var pendingFormat by remember { mutableStateOf<PageFormat?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var lastFormat by remember { mutableStateOf(vm.format) }
    val seenVersion = remember { intArrayOf(-1) }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onGloballyPositioned { rootHeight = it.size.height.toFloat() },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize().testTag("zeichenflaeche"),
            factory = { ctx ->
                SketchView(ctx).apply {
                    document = vm.document
                    listener = object : SketchView.Listener {
                        override fun onStrokeAdded(stroke: Stroke) = vm.onStrokeAdded(stroke)
                        override fun onStrokesErased(strokes: List<Stroke>) = vm.onStrokesErased()
                    }
                }
            },
            update = { v ->
                v.tool = vm.tool
                v.penColor = vm.penColor
                v.penSize = vm.penSize
                v.background = vm.background
                v.stylusOnly = vm.stylusOnly
                v.darkSurroundings = dark
                v.paddingTopPx = topPadPx
                v.paddingBottomPx = bottomPadPx
                val version = vm.version // bei jeder Änderung neu zeichnen
                if (version != seenVersion[0]) {
                    seenVersion[0] = version
                    val formatChanged = vm.format != lastFormat
                    if (formatChanged) lastFormat = vm.format
                    v.documentChanged(formatChanged)
                } else {
                    v.invalidate()
                }
            },
        )

        // Hinweis auf leerer Seite
        AnimatedVisibility(
            visible = vm.document.isEmpty && vm.version >= 0,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                Icon(SkizzeIcons.Pen, null, tint = Color(0xFF9AA1B2), modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    "Mit dem S Pen schreiben oder zeichnen",
                    color = Color(0xFF7D8496), fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                )
                Text(
                    if (vm.stylusOnly) "Finger: verschieben und zoomen · Seitentaste: radieren" else "Zwei Finger: verschieben und zoomen",
                    color = Color(0xFF9AA1B2), fontSize = 14.sp, textAlign = TextAlign.Center,
                )
            }
        }

        // Werkzeugleiste oben
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .onGloballyPositioned { topPadPx = it.positionInRoot().y + it.size.height },
        ) {
            Toolbar(
                vm = vm,
                onClear = { confirmClear = true },
                onFormat = { f -> if (vm.strokesOutside(f) > 0) pendingFormat = f else vm.setFormat(f) },
                onHelp = { showHelp = true },
            )
        }

        // Aktionsleiste unten
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .onGloballyPositioned { bottomPadPx = rootHeight - it.positionInRoot().y },
        ) {
            ActionBar(enabled = !vm.document.isEmpty && !busy, busy = busy, actions = actions)
        }

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = 84.dp),
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Seite leeren?") },
            text = { Text("Alle Striche werden entfernt. Mit „Rückgängig“ holst du sie zurück.") },
            confirmButton = { TextButton(onClick = { vm.clear(); confirmClear = false }) { Text("Leeren") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        )
    }

    pendingFormat?.let { f ->
        val n = vm.strokesOutside(f)
        AlertDialog(
            onDismissRequest = { pendingFormat = null },
            title = { Text(if (f == PageFormat.LANDSCAPE) "Ins Querformat wechseln?" else "Ins Hochformat wechseln?") },
            text = { Text("$n ${if (n == 1) "Strich liegt" else "Striche liegen"} außerhalb der neuen Seite und ${if (n == 1) "wird" else "werden"} entfernt. Mit „Rückgängig“ holst du sie zurück.") },
            confirmButton = { TextButton(onClick = { vm.setFormat(f); pendingFormat = null }) { Text("Wechseln") } },
            dismissButton = { TextButton(onClick = { pendingFormat = null }) { Text("Abbrechen") } },
        )
    }

    if (showHelp) HelpDialog(downloadsPath) { showHelp = false }

    when (exportDialog) {
        ExportDialog.NOTES_HINT -> NotesHintDialog(
            onDismiss = onDismissDialog,
            onDontShowAgain = { vm.hideNotesHint(); onDismissDialog() },
        )
        ExportDialog.NOTES_FALLBACK -> AlertDialog(
            onDismissRequest = onDismissDialog,
            title = { Text("Samsung Notes ließ sich nicht direkt öffnen") },
            text = {
                Text(
                    "Die Notiz wurde gespeichert unter\n$downloadsPath\n\n" +
                        "Öffne „Eigene Dateien“, gehe in diesen Ordner und tippe die Datei an – sie öffnet sich in " +
                        "Samsung Notes. Alternativ über „Teilen“ an Samsung Notes senden.",
                )
            },
            confirmButton = { TextButton(onClick = { onDismissDialog(); actions.share() }) { Text("Teilen …") } },
            dismissButton = { TextButton(onClick = onDismissDialog) { Text("OK") } },
        )
        ExportDialog.NONE -> Unit
    }
}

// ---------------------------------------------------------------------------------------------
// Werkzeugleiste
// ---------------------------------------------------------------------------------------------

@Composable
private fun Toolbar(
    vm: SketchViewModel,
    onClear: () -> Unit,
    onFormat: (PageFormat) -> Unit,
    onHelp: () -> Unit,
) {
    // Breite der einzeiligen Leiste: 3 Werkzeuge + 8 Farben + 5 Größen + 3 Knöpfe + Trenner
    BoxWithConstraints {
        val singleRow = maxWidth >= 860.dp
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp,
        ) {
            if (singleRow) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ToolButtons(vm)
                    BarDivider()
                    PenOptions(vm)
                    BarDivider()
                    HistoryAndMenu(vm, onClear, onFormat, onHelp)
                }
            } else {
                // Schmal (Smartphone, geteilter Bildschirm): Werkzeuge und Knöpfe oben, Stiftoptionen darunter
                Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ToolButtons(vm)
                        Spacer(Modifier.weight(1f))
                        HistoryAndMenu(vm, onClear, onFormat, onHelp)
                    }
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { PenOptions(vm) }
                }
            }
        }
    }
}

@Composable
private fun ToolButtons(vm: SketchViewModel) {
    ToolButton(SkizzeIcons.Pen, "Stift", vm.tool == Tool.PEN) { vm.selectTool(Tool.PEN) }
    ToolButton(SkizzeIcons.Line, "Gerade Linie", vm.tool == Tool.LINE) { vm.selectTool(Tool.LINE) }
    ToolButton(SkizzeIcons.Eraser, "Radierer", vm.tool == Tool.ERASER) { vm.selectTool(Tool.ERASER) }
}

@Composable
private fun PenOptions(vm: SketchViewModel) {
    SketchViewModel.PEN_COLORS.forEach { c ->
        ColorSwatch(Color(c), selected = c == vm.penColor && vm.tool != Tool.ERASER) { vm.selectColor(c) }
    }
    BarDivider()
    SketchViewModel.PEN_SIZES.forEach { s ->
        SizeDot(s, Color(vm.penColor), selected = s == vm.penSize && vm.tool != Tool.ERASER) { vm.selectSize(s) }
    }
}

@Composable
private fun HistoryAndMenu(
    vm: SketchViewModel,
    onClear: () -> Unit,
    onFormat: (PageFormat) -> Unit,
    onHelp: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    IconButton(onClick = vm::undo, enabled = vm.canUndo) {
        Icon(Icons.AutoMirrored.Rounded.Undo, "Rückgängig")
    }
    IconButton(onClick = vm::redo, enabled = vm.canRedo) {
        Icon(Icons.AutoMirrored.Rounded.Redo, "Wiederholen")
    }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            MenuHeader("Hintergrund (nur in dieser App)")
            listOf(
                PageBackground.PLAIN to "Leer",
                PageBackground.GRID to "Kariert",
                PageBackground.LINES to "Liniert",
                PageBackground.DOTS to "Punkte",
            ).forEach { (b, label) ->
                CheckItem(label, vm.background == b) { vm.selectBackground(b); menu = false }
            }
            HorizontalDivider()
            MenuHeader("Seite")
            CheckItem("Hochformat", vm.format == PageFormat.PORTRAIT) { menu = false; onFormat(PageFormat.PORTRAIT) }
            CheckItem("Querformat", vm.format == PageFormat.LANDSCAPE) { menu = false; onFormat(PageFormat.LANDSCAPE) }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Mit Finger zeichnen") },
                trailingIcon = { Switch(checked = !vm.stylusOnly, onCheckedChange = null) },
                onClick = { vm.changeStylusOnly(!vm.stylusOnly) },
            )
            DropdownMenuItem(
                text = { Text("Seite leeren") },
                leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) },
                enabled = !vm.document.isEmpty,
                onClick = { menu = false; onClear() },
            )
            DropdownMenuItem(
                text = { Text("So funktioniert's") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, null) },
                onClick = { menu = false; onHelp() },
            )
        }
    }
}

@Composable
private fun MenuHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun CheckItem(label: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = {
            if (checked) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
            else Spacer(Modifier.size(24.dp))
        },
        onClick = onClick,
    )
}

@Composable
private fun BarDivider() {
    VerticalDivider(Modifier.height(26.dp).padding(horizontal = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier
            .padding(horizontal = 2.dp)
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun ColorSwatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    val ringColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "Farbe" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .border(2.5.dp, ringColor, CircleShape)
                .padding(4.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, Color.Black.copy(alpha = 0.08f), CircleShape),
        )
    }
}

@Composable
private fun SizeDot(size: Float, color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "Strichbreite $size" },
        contentAlignment = Alignment.Center,
    ) {
        val d = (3.5f + size * 1.55f).dp
        Box(Modifier.size(d).clip(CircleShape).background(color))
    }
}

// ---------------------------------------------------------------------------------------------
// Aktionsleiste
// ---------------------------------------------------------------------------------------------

@Composable
private fun ActionBar(enabled: Boolean, busy: Boolean, actions: SketchActions) {
    BoxWithConstraints {
        val compact = maxWidth < 520.dp
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp,
        ) {
            Row(
                Modifier.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SecondaryAction(Icons.Rounded.ContentCopy, if (compact) "Bild" else "Als Bild kopieren", enabled, actions::copyImage)
                SecondaryAction(Icons.Rounded.Share, "Teilen", enabled, actions::share)
                Button(
                    onClick = actions::openInNotes,
                    enabled = enabled,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.height(48.dp).testTag("inNotesOeffnen"),
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (compact) "In Notes öffnen" else "In Samsung Notes öffnen", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SecondaryAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.height(48.dp), shape = RoundedCornerShape(20.dp)) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

// ---------------------------------------------------------------------------------------------
// Dialoge
// ---------------------------------------------------------------------------------------------

@Composable
private fun Steps(vararg steps: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        steps.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.width(12.dp))
                Text(s, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun NotesHintDialog(onDismiss: () -> Unit, onDontShowAgain: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("So geht's in Samsung Notes weiter") },
        text = {
            Steps(
                "Deine Skizze öffnet sich als neue Notiz. Alles darin sind normale Stiftstriche – du kannst sie direkt weiterbearbeiten.",
                "Zum Übernehmen in eine andere Notiz: Auswahl-Werkzeug (Lasso) antippen, die Striche einkreisen und „Kopieren“ wählen.",
                "In deiner Ziel-Notiz lange tippen und „Einfügen“ wählen. Die Striche lassen sich dort verschieben, umfärben und radieren.",
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Verstanden") } },
        dismissButton = { TextButton(onClick = onDontShowAgain) { Text("Nicht mehr zeigen") } },
    )
}

@Composable
private fun HelpDialog(downloadsPath: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("So funktioniert's") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Steps(
                    "Mit dem S Pen schreiben oder zeichnen. Finger verschieben und zoomen, Seitentaste gedrückt halten radiert.",
                    "„In Samsung Notes öffnen“ erzeugt eine echte Samsung-Notes-Notiz mit Stiftstrichen (keine Bilder).",
                    "In Samsung Notes mit dem Lasso auswählen, kopieren und in jede andere Notiz einfügen.",
                )
                Text(
                    "Jede übertragene Skizze liegt zusätzlich unter $downloadsPath. " +
                        "„Als Bild kopieren“ legt die Skizze dagegen als Bild in die Zwischenablage – das ist dann ein Bild, keine Striche.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}
