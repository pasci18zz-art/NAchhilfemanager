package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CopyAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.East
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import de.nachhilfemanager.skizze.SketchViewModel
import de.nachhilfemanager.skizze.model.ItemRender
import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.PageFormat
import kotlin.math.roundToInt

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
    val density = LocalDensity.current
    var view by remember { mutableStateOf<SketchView?>(null) }
    var openPanel by remember { mutableStateOf<Tool?>(null) }
    val toolCenters = remember { mutableStateMapOf<Tool, Float>() }
    var toolbarBottom by remember { mutableStateOf(0f) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var confirmClear by remember { mutableStateOf(false) }
    var pendingFormat by remember { mutableStateOf<PageFormat?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var lastFormat by remember { mutableStateOf(vm.format) }
    val seenVersion = remember { intArrayOf(-1) }

    fun onTool(t: Tool) {
        if (vm.config.tool == t) openPanel = if (openPanel == t) null else t
        else { vm.selectTool(t); openPanel = null }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onSizeChanged { rootSize = it },
    ) {
        Column(Modifier.fillMaxSize()) {
            // --- Obere Leisten wie in Samsung Notes: Titelzeile + Werkzeugleiste ---
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp) {
                Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                    TopBar(
                        vm = vm, busy = busy, actions = actions,
                        onPaste = {
                            view?.let { v ->
                                if (vm.config.tool != Tool.SELECT) vm.selectTool(Tool.SELECT)
                                v.post { v.paste(vm.clipboard) }
                            }
                        },
                        onClear = { confirmClear = true },
                        onFormat = { f -> if (vm.itemsOutside(f) > 0) pendingFormat = f else vm.setFormat(f) },
                        onHelp = { showHelp = true },
                    )
                    ToolRow(
                        vm = vm,
                        openPanel = openPanel,
                        onTool = ::onTool,
                        onLongTool = { t -> if (vm.config.tool != t) vm.selectTool(t); openPanel = t },
                        onCenter = { t, x -> toolCenters[t] = x },
                        modifier = Modifier.onGloballyPositioned { toolbarBottom = it.positionInRoot().y + it.size.height },
                    )
                }
            }

            // --- Zeichenfläche ---
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize().clipToBounds().testTag("zeichenflaeche"),
                    factory = { ctx ->
                        SketchView(ctx).apply {
                            document = vm.document
                            listener = object : SketchView.Listener {
                                override fun onEdited() = vm.onEdited()
                                override fun onSelectionChanged(info: SelectionInfo?) = vm.onSelectionChanged(info)
                            }
                            view = this
                        }
                    },
                    update = { v ->
                        v.config = vm.config
                        v.background = vm.background
                        v.darkSurroundings = dark
                        val version = vm.version
                        if (version != seenVersion[0]) {
                            seenVersion[0] = version
                            val formatChanged = vm.format != lastFormat
                            if (formatChanged) lastFormat = vm.format
                            v.documentChanged(formatChanged)
                        }
                    },
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = vm.document.isEmpty && vm.version >= 0,
                    enter = fadeIn(), exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                        Text(
                            "Mit dem S Pen schreiben oder zeichnen",
                            color = Color(0xFF7D8496), fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                        )
                        Text(
                            "Am Ende kurz halten: Linien werden gerade, Formen sauber",
                            color = Color(0xFF9AA1B2), fontSize = 14.sp, textAlign = TextAlign.Center,
                        )
                    }
                }

                vm.selection?.let { sel -> SelectionBar(sel, vm, view) }

                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
            }
        }

        // --- Werkzeug-Menü (wie in Samsung Notes: Werkzeug erneut antippen) ---
        openPanel?.let { panel ->
            // Tippen außerhalb schließt das Menü; die Werkzeugleiste bleibt bedienbar (direkt zum nächsten Werkzeug)
            Box(
                Modifier
                    .offset { IntOffset(0, toolbarBottom.roundToInt()) }
                    .fillMaxSize()
                    .pointerInput(panel) { detectTapGestures { openPanel = null } },
            )
            val panelWidth = when (panel) {
                Tool.PEN, Tool.HIGHLIGHTER -> 360.dp
                Tool.ERASER -> 340.dp
                Tool.SELECT -> 320.dp
                Tool.SHAPES -> 380.dp
            }
            val wPx = with(density) { panelWidth.toPx() }
            val margin = with(density) { 12.dp.toPx() }
            val cx = toolCenters[panel] ?: (rootSize.width / 2f)
            val x = (cx - wPx / 2).coerceIn(margin, (rootSize.width - wPx - margin).coerceAtLeast(margin))
            val y = toolbarBottom + with(density) { 6.dp.toPx() }
            val maxH = with(density) { (rootSize.height - y - margin).coerceAtLeast(200f).toDp() }
            Box(
                Modifier
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .heightIn(max = maxH)
                    .verticalScroll(rememberScrollState()),
            ) {
                when (panel) {
                    Tool.PEN -> PenPanel(vm)
                    Tool.HIGHLIGHTER -> HighlighterPanel(vm)
                    Tool.ERASER -> EraserPanel(vm) { openPanel = null; confirmClear = true }
                    Tool.SELECT -> SelectPanel(
                        vm,
                        onSelectAll = { openPanel = null; view?.selectAll() },
                        onPaste = { openPanel = null; view?.paste(vm.clipboard) },
                    )
                    Tool.SHAPES -> ShapesPanel(vm)
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Alles löschen?") },
            text = { Text("Alle Striche und Formen werden entfernt. Mit „Rückgängig“ holst du sie zurück.") },
            confirmButton = { TextButton(onClick = { vm.clear(); confirmClear = false }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        )
    }

    pendingFormat?.let { f ->
        val n = vm.itemsOutside(f)
        AlertDialog(
            onDismissRequest = { pendingFormat = null },
            title = { Text(if (f == PageFormat.LANDSCAPE) "Ins Querformat wechseln?" else "Ins Hochformat wechseln?") },
            text = { Text("$n ${if (n == 1) "Element liegt" else "Elemente liegen"} außerhalb der neuen Seite und ${if (n == 1) "wird" else "werden"} entfernt. Mit „Rückgängig“ holst du sie zurück.") },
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
// Titelzeile
// ---------------------------------------------------------------------------------------------

@Composable
private fun TopBar(
    vm: SketchViewModel,
    busy: Boolean,
    actions: SketchActions,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onFormat: (PageFormat) -> Unit,
    onHelp: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    BoxWithConstraints {
        val compact = maxWidth < 560.dp
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (compact) Spacer(Modifier.weight(1f)) else Text(
                "Skizzenblock",
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f), maxLines = 1,
            )
            IconButton(onClick = vm::undo, enabled = vm.canUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, "Rückgängig") }
            IconButton(onClick = vm::redo, enabled = vm.canRedo) { Icon(Icons.AutoMirrored.Rounded.Redo, "Wiederholen") }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = actions::openInNotes,
                enabled = !vm.document.isEmpty && !busy,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.height(40.dp).testTag("inNotesOeffnen"),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (compact) "Notes" else "In Samsung Notes öffnen", fontWeight = FontWeight.SemiBold)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Als Bild kopieren") },
                        leadingIcon = { Icon(Icons.Rounded.Image, null) },
                        enabled = !vm.document.isEmpty,
                        onClick = { menu = false; actions.copyImage() },
                    )
                    DropdownMenuItem(
                        text = { Text("Teilen") },
                        leadingIcon = { Icon(Icons.Rounded.Share, null) },
                        enabled = !vm.document.isEmpty,
                        onClick = { menu = false; actions.share() },
                    )
                    DropdownMenuItem(
                        text = { Text("Einfügen") },
                        leadingIcon = { Icon(Icons.Rounded.ContentPaste, null) },
                        enabled = vm.clipboard.isNotEmpty(),
                        onClick = { menu = false; onPaste() },
                    )
                    HorizontalDivider()
                    MenuHeader("Hintergrund (nur in dieser App)")
                    listOf(
                        PageBackground.PLAIN to "Leer",
                        PageBackground.GRID to "Kariert",
                        PageBackground.LINES to "Liniert",
                        PageBackground.DOTS to "Punkte",
                    ).forEach { (b, label) -> CheckItem(label, vm.background == b) { vm.selectBackground(b); menu = false } }
                    HorizontalDivider()
                    MenuHeader("Seite")
                    CheckItem("Hochformat", vm.format == PageFormat.PORTRAIT) { menu = false; onFormat(PageFormat.PORTRAIT) }
                    CheckItem("Querformat", vm.format == PageFormat.LANDSCAPE) { menu = false; onFormat(PageFormat.LANDSCAPE) }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Mit Finger zeichnen") },
                        trailingIcon = { Switch(checked = !vm.config.stylusOnly, onCheckedChange = null) },
                        onClick = { vm.changeStylusOnly(!vm.config.stylusOnly) },
                    )
                    DropdownMenuItem(
                        text = { Text("Alles löschen") },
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
            if (checked) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) else Spacer(Modifier.size(24.dp))
        },
        onClick = onClick,
    )
}

// ---------------------------------------------------------------------------------------------
// Werkzeugleiste
// ---------------------------------------------------------------------------------------------

@Composable
private fun ToolRow(
    vm: SketchViewModel,
    openPanel: Tool?,
    onTool: (Tool) -> Unit,
    onLongTool: (Tool) -> Unit,
    onCenter: (Tool, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = vm.config
    val body = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val recentsShown = if (maxWidth < 520.dp) 3 else 5
        Row(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(8.dp))
            val tools = listOf(
                Tool.PEN to "Stift (${c.penType.label})",
                Tool.HIGHLIGHTER to "Textmarker",
                Tool.ERASER to "Radierer",
                Tool.SELECT to "Auswahl",
                Tool.SHAPES to "Formen",
            )
            tools.forEach { (t, label) ->
                val ink = when (t) {
                    Tool.PEN -> Color(c.penColor)
                    Tool.HIGHLIGHTER -> Color(ItemRender.composite(c.highlighterColor, 0.8f))
                    Tool.SHAPES -> Color(if (c.shapeFill != 0) c.shapeFill else c.shapeColor)
                    else -> body
                }
                ToolButton(
                    tool = t, label = label, selected = c.tool == t, panelOpen = openPanel == t,
                    onClick = { onTool(t) }, onLongClick = { onLongTool(t) },
                    modifier = Modifier.onGloballyPositioned { onCenter(t, it.positionInRoot().x + it.size.width / 2f) },
                ) { ToolGlyph(t, ink, body, penType = c.penType) }
            }
            VerticalDivider(Modifier.height(28.dp).padding(horizontal = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
            // Zuletzt verwendete Farben des aktiven Werkzeugs
            val (recents, current) = when (c.tool) {
                Tool.HIGHLIGHTER -> vm.highlighterRecents to c.highlighterColor
                Tool.SHAPES -> vm.shapeRecents to c.shapeColor
                else -> vm.penRecents to c.penColor
            }
            val colorTool = c.tool == Tool.PEN || c.tool == Tool.HIGHLIGHTER || c.tool == Tool.SHAPES
            recents.take(recentsShown).forEach { col ->
                Swatch(Color(col), selected = col == current && colorTool, size = 26.dp) { vm.quickColor(col) }
            }
            Spacer(Modifier.width(8.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolButton(
    tool: Tool,
    label: String,
    selected: Boolean,
    panelOpen: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: @Composable () -> Unit,
) {
    val bg = when {
        panelOpen -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
        else -> Color.Transparent
    }
    Box(
        modifier
            .padding(horizontal = 3.dp)
            .size(50.dp)
            .clip(CircleShape)
            .background(bg)
            .combinedClickable(role = Role.RadioButton, onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = label }
            .testTag("werkzeug_${tool.name}"),
        contentAlignment = Alignment.Center,
    ) {
        glyph()
        if (selected) {
            // kleiner Punkt: nochmal antippen öffnet die Einstellungen
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Aktionsleiste über der Auswahl
// ---------------------------------------------------------------------------------------------

@Composable
private fun SelectionBar(sel: SelectionInfo, vm: SketchViewModel, view: SketchView?) {
    val density = LocalDensity.current
    var expanded by remember { mutableStateOf<String?>(null) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }
        val gap = with(density) { 14.dp.toPx() }
        val cx = (sel.left + sel.right) / 2
        val x = (cx - barSize.width / 2f).coerceIn(gap, (boxW - barSize.width - gap).coerceAtLeast(gap))
        val rotateHandle = with(density) { 40.dp.toPx() } // Drehgriff über dem Rahmen frei lassen
        val above = sel.top - rotateHandle - barSize.height - gap
        val y = if (above > gap) above else (sel.bottom + gap).coerceAtMost((boxH - barSize.height - gap).coerceAtLeast(gap))
        Surface(
            modifier = Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .onSizeChanged { barSize = it }
                .testTag("auswahlleiste"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    BarAction(Icons.Rounded.ContentCopy, "Kopieren") { view?.let { vm.copyToClipboard(it.selectedItems()) } }
                    BarAction(Icons.Rounded.ContentCut, "Ausschneiden") { view?.let { vm.copyToClipboard(it.selectedItems()); it.deleteSelection() } }
                    BarAction(Icons.Rounded.CopyAll, "Duplizieren") { view?.duplicateSelection() }
                    BarAction(Icons.Rounded.Delete, "Löschen") { view?.deleteSelection() }
                    BarAction(Icons.Rounded.Palette, "Farbe", active = expanded == "farbe") { expanded = if (expanded == "farbe") null else "farbe" }
                    if (sel.canFill) BarAction(Icons.Rounded.FormatColorFill, "Füllung", active = expanded == "fuellung") {
                        expanded = if (expanded == "fuellung") null else "fuellung"
                    }
                    if (sel.canArrow) BarAction(Icons.Rounded.East, "Pfeil") { view?.cycleArrowsSelection() }
                    if (sel.canAddPoint) BarAction(Icons.Rounded.AddCircleOutline, "Punkt +") { view?.addPointToSelection() }
                    BarAction(Icons.Rounded.FlipToFront, "Nach vorne") { view?.bringSelectionToFront() }
                    BarAction(Icons.Rounded.FlipToBack, "Nach hinten") { view?.sendSelectionToBack() }
                }
                when (expanded) {
                    "farbe" -> Row(Modifier.padding(4.dp)) {
                        ColorRow(SketchViewModel.PALETTE.take(8)) { view?.recolorSelection(it) }
                    }
                    "fuellung" -> Box(Modifier.padding(4.dp)) {
                        var level by remember { mutableIntStateOf(vm.fillLevel) }
                        var base by remember { mutableIntStateOf(-1) }
                        FillChooser(base, level) { b, l -> base = b; level = l; view?.fillSelection(SketchViewModel.tintedFill(b, l)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BarAction(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f) else Color.Transparent)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .semantics { contentDescription = label },
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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
                "Zum Übernehmen in eine andere Notiz: Auswahl-Werkzeug (Lasso) antippen, alles einkreisen und „Kopieren“ wählen.",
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
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Steps(
                    "Werkzeug antippen zum Auswählen, nochmal antippen (oder lange drücken) für die Einstellungen – wie in Samsung Notes.",
                    "Zeichnen und am Ende kurz halten: Linien werden gerade, Kreise, Rechtecke und Dreiecke sauber, Kurven glatt. Danach die blauen Punkte ziehen, um Form oder Kurve zu ändern.",
                    "Formen: Linie, Pfeil, Kurve, Rechteck, Ellipse, Dreieck, Raute, Koordinatensystem – mit Füllung.",
                    "Auswahl: einkreisen oder antippen, dann verschieben, an den Ecken skalieren, oben drehen. Die Leiste darüber kopiert, löscht und färbt um. Doppeltippen auf einen Punkt entfernt ihn.",
                    "„In Samsung Notes öffnen“ erzeugt eine echte Notiz mit Stiftstrichen (keine Bilder). Dort mit dem Lasso kopieren und in jede Notiz einfügen.",
                )
                Text(
                    "Jede übertragene Skizze liegt zusätzlich unter $downloadsPath. Formen kommen in Samsung Notes als Striche an " +
                        "(Füllungen als dichte Strichfläche) – bearbeitbare Kontrollpunkte gibt es nur hier in der App.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}
