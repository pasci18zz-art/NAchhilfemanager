package de.nachhilfemanager.skizze.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CopyAll
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.East
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.KeyboardReturn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.TransformOrigin
import android.view.SurfaceView
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import de.nachhilfemanager.skizze.SketchViewModel
import de.nachhilfemanager.skizze.export.NotesExport
import de.nachhilfemanager.skizze.model.HandwritingCleanup
import de.nachhilfemanager.skizze.model.InkItem
import de.nachhilfemanager.skizze.model.ItemRender
import de.nachhilfemanager.skizze.model.PageFormat
import kotlin.math.roundToInt

/** Aktionen, die Android-Kontext brauchen (Samsung Notes öffnen, Zwischenablage, Teilen). */
interface SketchActions {
    fun openInNotes()
    fun copyImage()
    fun share()
    /** Nur die Seiten [pages] als eigene Notiz in Samsung Notes öffnen. */
    fun openPagesInNotes(pages: Set<Int>) {}
    /** Nur die Seiten [pages] als Bild in die Zwischenablage. */
    fun copyPagesImage(pages: Set<Int>) {}
    /** Seiten als PNG in die Galerie (null = alle Seiten). */
    fun savePagesImages(pages: Set<Int>?) {}
}

/** Dialoge, die die Aktivität nach einem Export anzeigen lässt. */
enum class ExportDialog { NONE, NOTES_HINT, NOTES_FALLBACK }

/** Was in einem Werkzeug-Pop-up angezeigt wird. */
private enum class Panel { PEN, HIGHLIGHTER, ERASER, SELECT, SHAPES, ASSIST, LASER, PAGE, PRESET, COLORS, RULER, LIBRARY, MORE, FILL, PENTYPES }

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
    var openPanel by remember { mutableStateOf<Panel?>(null) }
    val anchors = remember { mutableStateMapOf<Panel, Float>() }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var confirmClear by remember { mutableStateOf(false) }
    var pendingFormat by remember { mutableStateOf<PageFormat?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val uiScope = rememberCoroutineScope()
    val pickTemplate = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) uiScope.launch {
            if (!vm.importTemplate(uri)) snackbar.showSnackbar("Diese Datei lässt sich nicht als Vorlage öffnen")
        }
    }
    // Samsung-Notes-Datei (.sdocx) als neue Notiz öffnen
    val pickSdocx = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.requestImport(uri)
    }
    // Ergebnis eines Imports: Erfolg kurz unten, Fehler als Dialog (bleibt stehen, bis man ihn schließt)
    val notice = vm.importNotice
    LaunchedEffect(notice) {
        if (notice != null && notice.ok) { snackbar.showSnackbar(notice.text); if (vm.importNotice === notice) vm.importNotice = null }
    }
    var presetIndex by remember { mutableStateOf(0) }
    // Was die Einstellungsleiste zeigt (Werkzeug oder Lineal)
    var barFocus by remember { mutableStateOf(BarFocus.TOOL) }
    if (vm.config.ruler == RulerKind.NONE && barFocus == BarFocus.RULER) barFocus = BarFocus.TOOL
    // Objekte-Bibliothek: Auswahl, die gespeichert werden soll / Objekt, das umbenannt wird
    var saveObjectFor by remember { mutableStateOf<List<de.nachhilfemanager.skizze.model.Item>?>(null) }
    var editObject by remember { mutableStateOf<de.nachhilfemanager.skizze.model.SavedObject?>(null) }
    // Notizzettel, der gerade beschriftet wird
    var editSticky by remember { mutableStateOf<de.nachhilfemanager.skizze.model.StickyItem?>(null) }
    // Stift-Pop-up: Position der Stiftspitze (px im Wurzel-Layout) oder null
    var penPopupAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var lastPenPopupAt by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var canvasOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var penMenuSize by remember { mutableStateOf(IntSize.Zero) }
    var slotIndex by remember { mutableStateOf<Int?>(null) }
    var confirmRemovePage by remember { mutableStateOf(false) }
    // Seite, deren Löschen bestätigt werden muss (Seitenleiste)
    var confirmDeletePage by remember { mutableStateOf<Int?>(null) }
    var lastPanel by remember { mutableStateOf<Panel?>(null) }
    if (openPanel != null) lastPanel = openPanel
    // Ränder der Leisten (px im Wurzel-Layout): Pop-ups öffnen darunter bzw. darüber
    var topBarsBottom by remember { mutableStateOf(0f) }
    // Schwebende Glas-Leiste
    var barPos by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Unspecified) }
    var floatSize by remember { mutableStateOf(IntSize.Zero) }
    var draggingBar by remember { mutableStateOf(false) }
    val glassBounds = remember { mutableStateMapOf<Int, androidx.compose.ui.geometry.Rect>() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var bottomBarTop by remember { mutableStateOf(Float.NaN) }
    var fullscreen by remember { mutableStateOf(false) }
    var cleanup by remember { mutableStateOf<List<InkItem>?>(null) }
    var lastFormat by remember { mutableStateOf(vm.format) }
    val seenVersion = remember { intArrayOf(-1) }
    val seenOpen = remember { intArrayOf(vm.openCounter) }
    var renameCurrent by remember { mutableStateOf(false) }

    FullscreenEffect(fullscreen)

    fun toolPanel(t: Tool) = when (t) {
        Tool.PEN -> Panel.PEN; Tool.HIGHLIGHTER -> Panel.HIGHLIGHTER; Tool.ERASER -> Panel.ERASER
        Tool.SELECT -> Panel.SELECT; Tool.SHAPES -> Panel.SHAPES; Tool.LASER -> Panel.LASER
    }

    /** Werkzeug antippen = auswählen; seine Einstellungen stehen immer in der Leiste darunter. */
    fun onTool(t: Tool) {
        if (vm.config.tool != t) vm.selectTool(t)
        barFocus = BarFocus.TOOL
        openPanel = null
    }

    fun startPick() { openPanel = null; vm.startColorPick() }

    /** Neuer Notizzettel: in die Mitte, ausgewählt, gleich zum Beschriften. */
    fun newSticky() {
        openPanel = null
        if (vm.config.tool != Tool.SELECT) vm.selectTool(Tool.SELECT)
        view?.let { v -> v.post { val id = v.insertSticky("", vm.lastStickyColor); editSticky = v.sticky(id) } }
    }

    /** Objekt einfügen: Auswahlwerkzeug an, Objekt in die Mitte, ausgewählt zum Verschieben/Skalieren. */
    fun insertObject(id: String) {
        openPanel = null
        val items = vm.takeObject(id)
        if (items.isEmpty()) return
        if (vm.config.tool != Tool.SELECT) vm.selectTool(Tool.SELECT)
        view?.let { v -> v.post { v.insertItems(items) } }
    }

    fun removeLastPage() {
        openPanel = null
        if (vm.itemsOnLastPage() > 0) confirmRemovePage = true else vm.removeLastPage()
    }

    fun startCleanup() {
        openPanel = null
        val ink = view?.inkTargets().orEmpty()
        if (ink.isEmpty()) return
        cleanup = ink
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onSizeChanged { rootSize = it },
    ) {
        // Feste, weiße Werkzeugleiste oben (Teil der Kopfzeile)
        val toolBar = @Composable {
            ToolRow(
                vm = vm,
                openPanel = openPanel,
                fullscreen = fullscreen,
                onTool = ::onTool,
                onLongTool = ::onTool,
                onAnchor = { p, x -> anchors[p] = x },
                onAssist = { openPanel = if (openPanel == Panel.MORE) null else Panel.MORE },
                onEditPreset = { i -> presetIndex = i; openPanel = if (openPanel == Panel.PRESET && presetIndex == i) null else Panel.PRESET },
                onEditSlot = { i -> slotIndex = i; openPanel = if (openPanel == Panel.COLORS && slotIndex == i) null else Panel.COLORS },
                onColorMenu = { slotIndex = null; openPanel = if (openPanel == Panel.COLORS && slotIndex == null) null else Panel.COLORS },
                onRuler = {
                    openPanel = null
                    when {
                        vm.config.ruler == RulerKind.NONE -> { vm.setRuler(RulerKind.RULER); barFocus = BarFocus.RULER }
                        barFocus != BarFocus.RULER -> barFocus = BarFocus.RULER
                        else -> barFocus = BarFocus.TOOL
                    }
                },
                onLibrary = { openPanel = if (openPanel == Panel.LIBRARY) null else Panel.LIBRARY },
                onSticky = ::newSticky,
                onExitFullscreen = { fullscreen = false },
            )
        }
        // Schwebende Frosted-Glass-Leiste mit den Einstellungen des Werkzeugs, lange drücken = verschieben
        val toolRow = @Composable { m: Modifier ->
            GlassPill(
                m
                    .onGloballyPositioned { glassBounds[1] = it.boundsInRoot() }
                    .longPressDrag(
                        onStart = { draggingBar = true; openPanel = null; haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                        onDrag = { d -> barPos = barPos + d },
                        onEnd = {
                            draggingBar = false
                            if (rootSize.width > 0) vm.setBarPosition(barPos.x / rootSize.width, barPos.y / rootSize.height)
                        },
                    )
                    .testTag("einstellungsleiste"),
                lifted = draggingBar,
            ) {
            ContextBar(
                vm, barFocus,
                onColorMenu = { slot, x -> slotIndex = slot; anchors[Panel.COLORS] = x; openPanel = if (openPanel == Panel.COLORS && slot == null) null else Panel.COLORS },
                onFillMenu = { x -> anchors[Panel.FILL] = x; openPanel = if (openPanel == Panel.FILL) null else Panel.FILL },
                onClearAll = { openPanel = null; confirmClear = true },
                onSelectAll = { view?.selectAll() },
                onPaste = { view?.paste(vm.clipboard) },
                onCenterRuler = { view?.centerRuler() },
                onPenMenu = { x -> anchors[Panel.PENTYPES] = x; openPanel = if (openPanel == Panel.PENTYPES) null else Panel.PENTYPES },
            )
            }
        }
        // Schwebende Leiste: Position (links oben, px), unten in der Bildschirmhälfte → Menüs öffnen nach oben
        val barsAtBottom = !vm.config.readMode && floatSize.height > 0 && barPos.y + floatSize.height / 2f > rootSize.height * 0.55f
        Column(Modifier.fillMaxSize()) {
            Surface(color = if (dark) MaterialTheme.colorScheme.surface else Color.White, modifier = Modifier.onGloballyPositioned { topBarsBottom = it.positionInRoot().y + it.size.height }) {
                Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                    if (!fullscreen) TopBar(
                        vm = vm, busy = busy, actions = actions,
                        onPage = { openPanel = null; vm.togglePageBar() },
                        onPageAnchor = { anchors[Panel.PAGE] = it },
                        onTemplates = { openPanel = Panel.PAGE },
                        onPaste = {
                            view?.let { v ->
                                if (vm.config.tool != Tool.SELECT) vm.selectTool(Tool.SELECT)
                                v.post { v.paste(vm.clipboard) }
                            }
                        },
                        onClear = { confirmClear = true },
                        onFullscreen = { fullscreen = true; openPanel = null },
                        onHelp = { showHelp = true },
                        onSettings = { openPanel = null; showSettings = true },
                        onLibrary = { openPanel = null; vm.openLibrary() },
                        onRename = { renameCurrent = true },
                    )
                    if (!vm.config.readMode && !vm.showLibrary) {
                        if (!fullscreen) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 0.5.dp)
                        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("werkzeugleiste"), contentAlignment = Alignment.Center) { toolBar() }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                }
            }

            // --- Seitenleiste links + Zeichenfläche ---
            Row(Modifier.weight(1f).fillMaxWidth()) {
            androidx.compose.animation.AnimatedVisibility(
                visible = vm.showPageBar && !fullscreen,
                enter = slideInHorizontally(tween(ONE_UI_MEDIUM, easing = OneUiEasing)) { -it } + fadeIn(tween(ONE_UI_SHORT)),
                exit = slideOutHorizontally(tween(ONE_UI_SHORT, easing = OneUiEasing)) { -it } + fadeOut(tween(150)),
            ) {
                Row {
                    PageSidebar(
                        vm,
                        onGoTo = { k -> view?.let { v -> v.post { v.scrollToPage(k) } } },
                        onTemplate = { x -> anchors[Panel.PAGE] = x; openPanel = if (openPanel == Panel.PAGE) null else Panel.PAGE },
                        onDelete = { k -> openPanel = null; if (vm.itemsOnPage(k) > 0) confirmDeletePage = k else vm.deletePage(k) },
                        onClose = vm::togglePageBar,
                        onSendPages = { actions.openPagesInNotes(it) },
                        onCopyPages = { actions.copyPagesImage(it) },
                        onSavePages = { actions.savePagesImages(it) },
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Start)),
                    )
                    Box(Modifier.width(0.5.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                }
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(if (barsAtBottom) WindowInsetsSides.Horizontal else WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize().clipToBounds().testTag("zeichenflaeche")
                        .onGloballyPositioned { canvasOrigin = it.positionInRoot() },
                    factory = { ctx ->
                        val sketch = SketchView(ctx).apply {
                            document = vm.document
                            listener = object : SketchView.Listener {
                                override fun onEdited() = vm.onEdited()
                                override fun onSelectionChanged(info: SelectionInfo?) = vm.onSelectionChanged(info)
                                override fun onColorPicked(color: Int) = vm.colorPicked(color)
                                override fun onAddPage() = vm.addPage()
                                override fun onPenButton(x: Float, y: Float) {
                                    openPanel = null
                                    val at = androidx.compose.ui.geometry.Offset(canvasOrigin.x + x, canvasOrigin.y + y)
                                    lastPenPopupAt = at
                                    penPopupAt = if (penPopupAt == null) at else null
                                }
                            }
                        }
                        view = sketch
                        FrameLayout(ctx).apply {
                            addView(sketch, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                            // Schnelles Schreiben: durchsichtige Ebene über der Zeichenfläche für den entstehenden Strich
                            if (WetInk.supported) runCatching {
                                val surface = SurfaceView(ctx)
                                addView(surface, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                                sketch.wetInk = WetInk(surface)
                            }
                        }
                    },
                    onRelease = { view?.wetInk?.release() },
                    update = { _ ->
                        val v = view ?: return@AndroidView
                        v.config = vm.config
                        v.pageColor = vm.pageColor
                        v.templateBitmaps = vm.templateBitmaps
                        v.glassRadiusPx = with(density) { GLASS_RADIUS.toPx() }
                        // Platz der schwebenden Leiste beim Einpassen der Seite freihalten
                        if (barPos.isSpecified && floatSize.height > 0) {
                            val barTopInCanvas = barPos.y - canvasOrigin.y
                            val barBottomInCanvas = barTopInCanvas + floatSize.height
                            val gap = with(density) { 8.dp.toPx() }
                            if (barsAtBottom) { v.paddingTopPx = 0f; v.paddingBottomPx = (v.height - barTopInCanvas + gap).coerceAtLeast(0f) }
                            else { v.paddingBottomPx = 0f; v.paddingTopPx = (barBottomInCanvas + gap).coerceAtLeast(0f) }
                        }
                        v.glassRects = if (vm.config.readMode || vm.showLibrary) emptyList() else glassBounds.values.map { r ->
                            android.graphics.RectF(r.left - canvasOrigin.x, r.top - canvasOrigin.y, r.right - canvasOrigin.x, r.bottom - canvasOrigin.y)
                        }
                        v.darkSurroundings = dark
                        if (vm.openCounter != seenOpen[0]) {
                            // Andere Notiz geöffnet: Ansicht, Auswahl und Zwischenspeicher neu
                            seenOpen[0] = vm.openCounter
                            v.document = vm.document
                            lastFormat = vm.format
                        }
                        val version = vm.version
                        if (version != seenVersion[0]) {
                            seenVersion[0] = version
                            val formatChanged = vm.format != lastFormat
                            if (formatChanged) lastFormat = vm.format
                            v.documentChanged(formatChanged)
                        }
                    },
                )

                vm.selection?.let { sel ->
                    SelectionBar(sel, vm, view, onStraighten = ::startCleanup, onSaveObject = { saveObjectFor = view?.selectedItems().orEmpty() },
                        onEditSticky = { id -> editSticky = view?.sticky(id) })
                }

                if (vm.config.padActive) {
                    WritingPad(vm, view, Modifier.align(Alignment.BottomCenter))
                }

                // Pipette aktiv: Hinweis oben (wie die Hinweise in Samsung Notes)
                androidx.compose.animation.AnimatedVisibility(
                    visible = vm.config.pickColor,
                    enter = slideInVertically(tween(ONE_UI_MEDIUM, easing = OneUiEasing)) { -it } + fadeIn(tween(ONE_UI_SHORT)),
                    exit = slideOutVertically(tween(ONE_UI_SHORT)) { -it } + fadeOut(tween(160)),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                ) {
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 6.dp) {
                        Row(Modifier.padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Glyph(20.dp) { eyedropperGlyph(Color.White) }
                            Spacer(Modifier.width(10.dp))
                            Text("Element antippen, um seine Farbe zu übernehmen", color = MaterialTheme.colorScheme.inverseOnSurface, fontSize = 14.sp)
                            TextButton(onClick = vm::cancelColorPick) { Text("Abbrechen", color = MaterialTheme.colorScheme.inversePrimary) }
                        }
                    }
                }

                if (!vm.showLibrary) SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
            }
            }
        }

        // --- Schwebende Glas-Leiste: Position aus den Einstellungen, sonst oben mittig (bzw. unten) ---
        val margin8 = with(density) { 10.dp.toPx() }
        // Einstellung „oben/unten“ geändert oder Seitenleiste auf/zu: Leiste neu an ihren Standardplatz
        LaunchedEffect(vm.toolbarBottom, vm.showPageBar) { if (vm.barX < 0f) barPos = androidx.compose.ui.geometry.Offset.Unspecified }
        if (floatSize.width > 0 && rootSize.width > 0 && !draggingBar) {
            // Standard: mittig über der Zeichenfläche (nicht über der Seitenleiste)
            val canvasLeft = canvasOrigin.x.coerceIn(0f, rootSize.width.toFloat())
            val defX = canvasLeft + ((rootSize.width - canvasLeft) - floatSize.width) / 2f
            val defY = if (vm.toolbarBottom) rootSize.height - floatSize.height - with(density) { 24.dp.toPx() } else topBarsBottom + margin8
            val want = if (barPos.isSpecified) barPos
                else androidx.compose.ui.geometry.Offset(
                    if (vm.barX >= 0f) vm.barX * rootSize.width else defX,
                    if (vm.barY >= 0f) vm.barY * rootSize.height else defY,
                )
            val clamped = androidx.compose.ui.geometry.Offset(
                want.x.coerceIn(margin8, (rootSize.width - floatSize.width - margin8).coerceAtLeast(margin8)),
                want.y.coerceIn(topBarsBottom + margin8 / 2, (rootSize.height - floatSize.height - margin8).coerceAtLeast(topBarsBottom)),
            )
            if (clamped != barPos) barPos = clamped
        }
        bottomBarTop = if (barsAtBottom) barPos.y else Float.NaN
        val floatBottom = if (barPos.isSpecified) barPos.y + floatSize.height else topBarsBottom

        // --- Werkzeug-Pop-up (an der Leiste; Leiste unten → Pop-up darüber) ---
        val dismissTop = topBarsBottom
        val dismissBottom = rootSize.height.toFloat()
        if (openPanel != null) {
            // Tippen außerhalb schließt das Pop-up
            Box(
                Modifier
                    .offset { IntOffset(0, dismissTop.roundToInt()) }
                    .fillMaxWidth()
                    .height(with(density) { (dismissBottom - dismissTop).coerceAtLeast(0f).toDp() })
                    .pointerInput(openPanel) { detectTapGestures { openPanel = null } },
            )
        }
        if (!vm.config.readMode && !vm.showLibrary) {
            val lift by androidx.compose.animation.core.animateFloatAsState(if (draggingBar) 1.03f else 1f, label = "leisteHeben")
            Box(
                Modifier
                    .offset { IntOffset((if (barPos.isSpecified) barPos.x else -10000f).roundToInt(), (if (barPos.isSpecified) barPos.y else 0f).roundToInt()) }
                    .graphicsLayer { scaleX = lift; scaleY = lift }
                    .onSizeChanged { floatSize = it }
                    .widthIn(max = with(density) { (rootSize.width - 2 * margin8).coerceAtLeast(200f).toDp() }),
            ) { toolRow(Modifier) }
        }
        lastPanel?.let { panel ->
            val panelWidth = when (panel) {
                Panel.PEN, Panel.PAGE -> 392.dp
                Panel.HIGHLIGHTER -> 372.dp
                Panel.ERASER, Panel.ASSIST -> 340.dp
                Panel.SELECT -> 320.dp
                Panel.SHAPES -> 380.dp
                Panel.LASER -> 300.dp
                Panel.PRESET -> 320.dp
                Panel.COLORS -> 392.dp
                Panel.RULER -> 340.dp
                Panel.LIBRARY -> 420.dp
                Panel.MORE -> 320.dp
                Panel.FILL -> 360.dp
                Panel.PENTYPES -> 280.dp
            }
            val wPx = with(density) { panelWidth.toPx() }
            val margin = with(density) { 12.dp.toPx() }
            val gapPx = with(density) { 8.dp.toPx() }
            val cx = anchors[panel] ?: (rootSize.width / 2f)
            val x = (cx - wPx / 2).coerceIn(margin, (rootSize.width - wPx - margin).coerceAtLeast(margin))
            val bottomMode = barsAtBottom && panel != Panel.PAGE && !bottomBarTop.isNaN()
            val top = (if (panel == Panel.PAGE) topBarsBottom else maxOf(topBarsBottom, floatBottom)) + gapPx
            val maxH = with(density) {
                (if (bottomMode) bottomBarTop - gapPx - topBarsBottom - margin else rootSize.height - top - margin).coerceAtLeast(200f).toDp()
            }
            // Pop-up wächst aus dem Werkzeug heraus (One UI: schnell an, sanft aus)
            val origin = TransformOrigin(((cx - x) / wPx).coerceIn(0f, 1f), if (bottomMode) 1f else 0f)
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(bottom = with(density) { if (bottomMode) (rootSize.height - bottomBarTop + gapPx).coerceAtLeast(0f).toDp() else 0.dp }),
            ) {
                AnimatedVisibility(
                    visible = openPanel != null,
                    enter = fadeIn(tween(160)) + scaleIn(tween(ONE_UI_MEDIUM, easing = OneUiEasing), initialScale = 0.88f, transformOrigin = origin),
                    exit = fadeOut(tween(140)) + scaleOut(tween(ONE_UI_SHORT, easing = OneUiEasing), targetScale = 0.94f, transformOrigin = origin),
                    modifier = Modifier
                        .align(if (bottomMode) Alignment.BottomStart else Alignment.TopStart)
                        .offset { IntOffset(x.roundToInt(), if (bottomMode) 0 else top.roundToInt()) },
                ) {
                    Box(Modifier.heightIn(max = maxH).verticalScroll(rememberScrollState())) {
                        when (panel) {
                            Panel.PEN -> PenPanel(vm, onPick = ::startPick)
                            Panel.HIGHLIGHTER -> HighlighterPanel(vm, onPick = ::startPick)
                            Panel.ERASER -> EraserPanel(vm) { openPanel = null; confirmClear = true }
                            Panel.SELECT -> SelectPanel(
                                vm,
                                onSelectAll = { openPanel = null; view?.selectAll() },
                                onPaste = { openPanel = null; view?.paste(vm.clipboard) },
                            )
                            Panel.SHAPES -> ShapesPanel(vm, onPick = ::startPick)
                            Panel.ASSIST -> AssistPanel(vm, hasSelection = vm.selection != null, onStraighten = ::startCleanup)
                            Panel.LASER -> LaserPanel(vm)
                            Panel.PRESET -> PresetPanel(vm, presetIndex)
                            Panel.COLORS -> ColorsPanel(vm, slotIndex, onPick = ::startPick)
                            Panel.RULER -> RulerPanel(vm) { openPanel = null }
                            Panel.MORE -> MoreToolsPanel(
                                vm,
                                onAssist = { openPanel = Panel.ASSIST },
                                onDone = { openPanel = null },
                            )
                            Panel.PENTYPES -> PenTypesPanel(vm) { openPanel = null }
                            Panel.FILL -> PanelCard(360.dp, Modifier.testTag("menue_fuellung")) {
                                SectionLabel("Füllung (Rechteck, Ellipse, Dreieck, Raute)")
                                FillChooser(vm.fillBase, vm.fillAlpha) { base, alpha -> vm.setFill(base, alpha) }
                            }
                            Panel.LIBRARY -> LibraryPanel(
                                vm,
                                hasSelection = vm.selection != null,
                                onSaveSelection = { openPanel = null; saveObjectFor = view?.selectedItems().orEmpty() },
                                onInsert = { id -> insertObject(id) },
                                onEdit = { o -> editObject = o },
                            )
                            Panel.PAGE -> PagePanel(
                                vm,
                                onFormat = { f -> openPanel = null; if (vm.itemsOutside(f) > 0) pendingFormat = f else vm.setFormat(f) },
                                onRemoveLastPage = ::removeLastPage,
                                onAddTemplate = { pickTemplate.launch(arrayOf("image/*", "application/pdf")) },
                            )
                        }
                    }
                }
            }
        }

        // --- Stift-Pop-up an der Stiftspitze (Stifttaste beim Schweben) ---
        if (penPopupAt != null) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { penPopupAt = null } })
        }
        run {
            // Kleines Stift-Pop-up über der Stiftspitze (wie Samsung Notes), springt federnd auf
            val at = penPopupAt ?: lastPenPopupAt
            val gap = with(density) { 22.dp.toPx() }
            val margin = with(density) { 12.dp.toPx() }
            val w = penMenuSize.width.toFloat(); val h = penMenuSize.height.toFloat()
            val x = (at.x - w / 2f).coerceIn(margin, (rootSize.width - w - margin).coerceAtLeast(margin))
            val above = at.y - gap - h
            val y = if (above > topBarsBottom + margin) above else (at.y + gap).coerceAtMost((rootSize.height - h - margin).coerceAtLeast(margin))
            val origin = TransformOrigin(if (w > 0) ((at.x - x) / w).coerceIn(0f, 1f) else 0.5f, if (above > topBarsBottom + margin) 1f else 0f)
            Box(Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.onSizeChanged { penMenuSize = it }) {
                AnimatedVisibility(
                    visible = penPopupAt != null,
                    enter = fadeIn(tween(120)) + scaleIn(spring(dampingRatio = 0.62f, stiffness = 420f), initialScale = 0.6f, transformOrigin = origin),
                    exit = fadeOut(tween(110)) + scaleOut(tween(ONE_UI_SHORT, easing = OneUiEasing), targetScale = 0.85f, transformOrigin = origin),
                ) {
                    PenQuickMenu(vm, onClose = { penPopupAt = null })
                }
            }
        }

        // --- Startseite mit allen Notizen (wie Samsung Notes) ---
        AnimatedVisibility(
            visible = vm.showLibrary,
            enter = fadeIn(tween(ONE_UI_SHORT)) + scaleIn(tween(ONE_UI_MEDIUM, easing = OneUiEasing), initialScale = 0.96f),
            exit = fadeOut(tween(ONE_UI_SHORT)) + scaleOut(tween(ONE_UI_MEDIUM, easing = OneUiEasing), targetScale = 1.04f),
        ) {
            Box(Modifier.fillMaxSize()) {
                NotesHome(vm, onImport = { pickSdocx.launch(arrayOf("*/*")) })
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
            }
        }
        if (vm.importBusy) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)).testTag("importLaeuft"), contentAlignment = Alignment.Center) {
                Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp, shadowElevation = 12.dp) {
                    Row(Modifier.padding(horizontal = 28.dp, vertical = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.width(16.dp))
                        Text("Samsung-Notes-Datei wird geöffnet …", fontSize = 16.sp)
                    }
                }
            }
        }
        if (notice != null && !notice.ok) {
            AlertDialog(
                onDismissRequest = { vm.importNotice = null },
                title = { Text("Öffnen nicht möglich") },
                text = { Text(notice.text) },
                confirmButton = { TextButton(onClick = { vm.importNotice = null }) { Text("OK") } },
                modifier = Modifier.testTag("importFehler"),
            )
        }
        // Zurück-Taste im Editor führt zur Notizübersicht
        androidx.activity.compose.BackHandler(enabled = !vm.showLibrary && !showSettings) { openPanel = null; vm.openLibrary() }

        // --- Einstellungen (One UI: neue Seite schiebt sich von rechts herein) ---
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(tween(ONE_UI_MEDIUM + 60, easing = OneUiEasing)) { it / 3 } + fadeIn(tween(ONE_UI_SHORT)),
            exit = slideOutHorizontally(tween(ONE_UI_MEDIUM, easing = OneUiEasing)) { it / 3 } + fadeOut(tween(180)),
        ) {
            SettingsScreen(vm, version = appVersion(), onClose = { showSettings = false })
        }
    }

    // --- Dialoge ---
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Alles löschen?") },
            text = { Text("Alle Striche, Formen und Texte dieser Seite werden entfernt. Mit „Rückgängig“ holst du sie zurück.") },
            confirmButton = { TextButton(onClick = { vm.clear(); confirmClear = false }) { Text("Löschen", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        )
    }

    if (renameCurrent) {
        NameDialog("Notiz umbenennen", vm.currentNote?.title ?: "", onSave = { vm.renameNote(vm.currentNoteId, it) }, onDismiss = { renameCurrent = false })
    }

    editSticky?.let { n ->
        StickyDialog(
            initialText = n.text, initialColor = n.color,
            onSave = { text, color -> vm.rememberStickyColor(color); view?.updateSticky(n.id, text, color) },
            onDismiss = { editSticky = null },
        )
    }

    saveObjectFor?.let { items ->
        if (items.isEmpty()) { saveObjectFor = null } else ObjectNameDialog(
            title = "Als Objekt speichern",
            initial = vm.nextObjectName(),
            onSave = { name -> vm.saveObject(name, items); uiScope.launch { snackbar.showSnackbar("„$name“ liegt jetzt unter Objekte") } },
            onDelete = null,
            onDismiss = { saveObjectFor = null },
        )
    }
    editObject?.let { o ->
        ObjectNameDialog(
            title = "Objekt bearbeiten",
            initial = o.name,
            onSave = { name -> vm.renameObject(o.id, name) },
            onDelete = { vm.deleteObject(o.id) },
            onDismiss = { editObject = null },
        )
    }

    confirmDeletePage?.let { k ->
        val n = vm.itemsOnPage(k)
        AlertDialog(
            onDismissRequest = { confirmDeletePage = null },
            title = { Text("Seite ${k + 1} löschen?") },
            text = { Text("Auf der Seite ${if (n == 1) "liegt 1 Element" else "liegen $n Elemente"}. Mit „Rückgängig“ holst du sie zurück.") },
            confirmButton = { TextButton(onClick = { vm.deletePage(k); confirmDeletePage = null }) { Text("Löschen", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDeletePage = null }) { Text("Abbrechen") } },
        )
    }

    if (confirmRemovePage) {
        val n = vm.itemsOnLastPage()
        AlertDialog(
            onDismissRequest = { confirmRemovePage = false },
            title = { Text("Letzte Seite entfernen?") },
            text = { Text("Auf der letzten Seite ${if (n == 1) "liegt 1 Element" else "liegen $n Elemente"}. Sie ${if (n == 1) "wird" else "werden"} mit entfernt. Mit „Rückgängig“ holst du sie zurück.") },
            confirmButton = { TextButton(onClick = { vm.removeLastPage(); confirmRemovePage = false }) { Text("Entfernen", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmRemovePage = false }) { Text("Abbrechen") } },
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

    cleanup?.let { ink -> CleanupDialog(ink, onApply = { view?.replaceItems(it) }, onDismiss = { cleanup = null }) }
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

/** Vollbild: Statusleiste und Navigationsleiste ausblenden. */
@Composable
private fun FullscreenEffect(fullscreen: Boolean) {
    val view = LocalView.current
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(fullscreen) {
        val c = WindowCompat.getInsetsController(activity.window, view)
        if (fullscreen) {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }
}

// ---------------------------------------------------------------------------------------------
// Titelzeile (wie Samsung Notes: Titel links, Symbole rechts)
// ---------------------------------------------------------------------------------------------

@Composable
private fun TopBar(
    vm: SketchViewModel,
    busy: Boolean,
    actions: SketchActions,
    onPage: () -> Unit,
    onPageAnchor: (Float) -> Unit,
    onTemplates: () -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onFullscreen: () -> Unit,
    onHelp: () -> Unit,
    onSettings: () -> Unit,
    onLibrary: () -> Unit,
    onRename: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val ic = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().height(60.dp).padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Zurück zur Startseite (alle Notizen)
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onLibrary)
                .semantics { contentDescription = "Alle Notizen" }.testTag("zurNotizliste"),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
        // Eigenes Logo: zeigt, dass dies „Skizzenblock“ ist und nicht Samsung Notes
        AppLogo(28.dp, Modifier.semantics { contentDescription = "Skizzenblock-Logo" })
        Spacer(Modifier.width(12.dp))
        Text(
            vm.currentNote?.title ?: "Skizzenblock",
            fontSize = 21.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = onRename).padding(horizontal = 4.dp, vertical = 2.dp)
                .semantics { contentDescription = "Notiz umbenennen" },
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        BarIcon("Lesemodus", active = vm.config.readMode, onClick = vm::toggleReadMode) { bookGlyph(ic) }
        BarIcon("Seitenleiste", active = vm.showPageBar, modifier = Modifier.onGloballyPositioned { onPageAnchor(it.positionInRoot().x + it.size.width / 2f) }, onClick = onPage) { pageGlyph(ic) }
        Box(Modifier.testTag("inNotesOeffnen")) {
            if (busy) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            } else BarIcon("In Samsung Notes öffnen", enabled = !vm.empty, onClick = actions::openInNotes) { notesExportGlyph(ic) }
        }
        BarIcon("Vollbild", onClick = onFullscreen) { fullscreenGlyph(ic, exit = false) }
        Box {
            BarIcon("Mehr", onClick = { menu = true }) { moreGlyph(ic) }
            OneUiMenu(expanded = menu, onDismiss = { menu = false }) {
                MenuEntry("In Samsung Notes öffnen", enabled = !vm.empty) { menu = false; actions.openInNotes() }
                MenuEntry("Als Bild kopieren", enabled = !vm.empty) { menu = false; actions.copyImage() }
                MenuEntry("Als Bilder speichern (Galerie)", enabled = !vm.empty) { menu = false; actions.savePagesImages(null) }
                MenuEntry("Teilen", enabled = !vm.empty) { menu = false; actions.share() }
                MenuEntry("Einfügen", enabled = vm.clipboard.isNotEmpty()) { menu = false; onPaste() }
                MenuDivider()
                MenuEntry("Seite hinzufügen") { menu = false; vm.addPage() }
                MenuEntry("Seitenvorlage") { menu = false; onTemplates() }
                MenuSwitch("Mit Finger zeichnen", !vm.config.stylusOnly) { vm.changeStylusOnly(!vm.config.stylusOnly) }
                MenuDivider()
                MenuEntry("Alles löschen", enabled = !vm.empty, danger = true) { menu = false; onClear() }
                MenuEntry("Einstellungen") { menu = false; onSettings() }
                MenuEntry("So funktioniert's") { menu = false; onHelp() }
            }
        }
    }
}

@Composable
private fun BarIcon(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    glyph: DrawScope.() -> Unit,
) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (active) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.then(if (enabled) Modifier else Modifier.background(Color.Transparent))) {
            Glyph(26.dp) { if (enabled) glyph() else glyph() }
        }
        if (!enabled) Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)))
    }
}

/** Aufklappmenü im One-UI-Stil: weiße Karte mit runden Ecken, große Einträge ohne Symbole. */
@Composable
private fun OneUiMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = DpOffset((-8).dp, 4.dp),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        shadowElevation = 14.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(330.dp).padding(vertical = 6.dp),
    ) { content() }
}

@Composable
private fun MenuEntry(text: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text, fontSize = 16.sp,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                danger -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun MenuSwitch(text: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(onClick = onToggle)
            .padding(start = 24.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

// ---------------------------------------------------------------------------------------------
// Werkzeugleiste (wie Samsung Notes: Werkzeuge · 5 Farben · 3 Stärken · Rückgängig/Wiederholen · Zusatzwerkzeuge)
// ---------------------------------------------------------------------------------------------

@Composable
private fun ToolRow(
    vm: SketchViewModel,
    openPanel: Panel?,
    fullscreen: Boolean,
    onTool: (Tool) -> Unit,
    onLongTool: (Tool) -> Unit,
    onAnchor: (Panel, Float) -> Unit,
    onAssist: () -> Unit,
    onEditPreset: (Int) -> Unit,
    onEditSlot: (Int) -> Unit,
    onColorMenu: () -> Unit,
    onRuler: () -> Unit,
    onLibrary: () -> Unit,
    onSticky: () -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = vm.config
    val ic = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    fun anchorMod(p: Panel) = Modifier.onGloballyPositioned { onAnchor(p, it.positionInRoot().x + it.size.width / 2f) }
    Box(modifier) {
        Row(
            Modifier
                .height(54.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(8.dp))
            ToolButton(Tool.PEN, "Stift (${c.penType.label})", c.tool == Tool.PEN, openPanel == Panel.PEN, { onTool(Tool.PEN) }, { onLongTool(Tool.PEN) }, anchorMod(Panel.PEN)) {
                penGlyph(Color(c.penColor), ic)
            }
            ToolButton(Tool.HIGHLIGHTER, "Textmarker", c.tool == Tool.HIGHLIGHTER, openPanel == Panel.HIGHLIGHTER, { onTool(Tool.HIGHLIGHTER) }, { onLongTool(Tool.HIGHLIGHTER) }, anchorMod(Panel.HIGHLIGHTER)) {
                highlighterGlyph(Color(c.highlighterColor), ic)
            }
            ToolButton(Tool.ERASER, "Radierer", c.tool == Tool.ERASER, openPanel == Panel.ERASER, { onTool(Tool.ERASER) }, { onLongTool(Tool.ERASER) }, anchorMod(Panel.ERASER)) {
                eraserGlyph(ic)
            }
            ToolButton(Tool.SELECT, "Auswahl", c.tool == Tool.SELECT, openPanel == Panel.SELECT, { onTool(Tool.SELECT) }, { onLongTool(Tool.SELECT) }, anchorMod(Panel.SELECT)) {
                selectGlyph(ic)
            }
            ToolButton(Tool.SHAPES, "Formen", c.tool == Tool.SHAPES, openPanel == Panel.SHAPES, { onTool(Tool.SHAPES) }, { onLongTool(Tool.SHAPES) }, anchorMod(Panel.SHAPES)) {
                shapesGlyph(Color(if (c.shapeFill != 0) c.shapeFill else c.shapeColor), ic)
            }
            ToolDivider()
            BarIcon("Rückgängig", enabled = vm.canUndo, onClick = vm::undo) { undoGlyph(if (vm.canUndo) ic else muted) }
            BarIcon("Wiederholen", enabled = vm.canRedo, onClick = vm::redo) { redoGlyph(if (vm.canRedo) ic else muted) }
            Spacer(Modifier.width(14.dp))
            // Zusatzwerkzeuge: die drei häufigsten direkt, der Rest im ⊕
            BarIcon("Objekte", active = openPanel == Panel.LIBRARY, modifier = anchorMod(Panel.LIBRARY).testTag("objekte"), onClick = onLibrary) {
                objectsGlyph(ic, Color(0xFFFFC94D))
            }
            BarIcon("Notizzettel", modifier = Modifier.testTag("notizzettel"), onClick = onSticky) {
                stickyGlyph(ic, Color(0xFFFFE27A))
            }
            BarIcon("Lineal", active = c.ruler != RulerKind.NONE, onClick = onRuler) {
                if (c.ruler == RulerKind.SET_SQUARE) setSquareGlyph(ic) else rulerGlyph(ic)
            }
            BarIcon("Mehr Werkzeuge", active = openPanel == Panel.MORE, modifier = anchorMod(Panel.MORE).testTag("mehrWerkzeuge"), onClick = onAssist) {
                moreToolsGlyph(ic)
            }
            if (fullscreen) {
                ToolDivider()
                BarIcon("Vollbild beenden", onClick = onExitFullscreen) { fullscreenGlyph(ic, exit = true) }
            }
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun ToolDivider() {
    Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(30.dp).background(MaterialTheme.colorScheme.outlineVariant))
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
    glyph: DrawScope.() -> Unit,
) {
    val bg by animateColorAsState(
        if (selected || panelOpen) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
        tween(ONE_UI_SHORT, easing = OneUiEasing), label = "werkzeug",
    )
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
    ) { Glyph(28.dp, glyph) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColorDot(color: Color, selected: Boolean, index: Int, onClick: () -> Unit, onLongClick: () -> Unit, onAnchor: (Float) -> Unit) {
    Box(
        Modifier
            .padding(horizontal = 3.dp)
            .size(40.dp)
            .clip(CircleShape)
            .onGloballyPositioned { if (selected) onAnchor(it.positionInRoot().x + it.size.width / 2f) }
            .combinedClickable(
                role = Role.RadioButton,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics { contentDescription = "Farbe ${index + 1}" },
        contentAlignment = Alignment.Center,
    ) {
        val ring by animateColorAsState(
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (selected) 0.55f else 0f),
            tween(ONE_UI_SHORT, easing = OneUiEasing), label = "farbring",
        )
        Box(Modifier.size(34.dp).border(2.dp, ring, CircleShape))
        Box(Modifier.size(26.dp).clip(CircleShape).background(color).border(0.6.dp, Color.Black.copy(alpha = 0.12f), CircleShape))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThicknessLine(index: Int, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onAnchor: (Float) -> Unit) {
    val thickness = listOf(2.5.dp, 3.5.dp, 4.8.dp)[index]
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
        tween(ONE_UI_SHORT, easing = OneUiEasing), label = "staerke",
    )
    Box(
        Modifier
            .padding(horizontal = 2.dp)
            .size(width = 42.dp, height = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .onGloballyPositioned { if (selected) onAnchor(it.positionInRoot().x + it.size.width / 2f) }
            .combinedClickable(role = Role.RadioButton, onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = "Strichstärke ${index + 1}" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 26.dp, height = thickness)
                .clip(RoundedCornerShape(50))
                .background(if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Aktionsleiste über der Auswahl
// ---------------------------------------------------------------------------------------------

@Composable
private fun SelectionBar(
    sel: SelectionInfo, vm: SketchViewModel, view: SketchView?, onStraighten: () -> Unit, onSaveObject: () -> Unit, onEditSticky: (Long) -> Unit,
) {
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
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 10.dp,
        ) {
            Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    BarAction(Icons.Rounded.ContentCopy, "Kopieren") { view?.let { vm.copyToClipboard(it.selectedItems()) } }
                    BarAction(Icons.Rounded.ContentCut, "Ausschneiden") { view?.let { vm.copyToClipboard(it.selectedItems()); it.deleteSelection() } }
                    BarAction(Icons.Rounded.CopyAll, "Duplizieren") { view?.duplicateSelection() }
                    if (sel.stickyId != null) BarAction(Icons.Rounded.EditNote, "Notizzettel bearbeiten") { onEditSticky(sel.stickyId) }
                    BarAction(Icons.Rounded.BookmarkAdd, "Als Objekt speichern") { onSaveObject() }
                    BarAction(Icons.Rounded.Delete, "Löschen") { view?.deleteSelection() }
                    BarAction(Icons.Rounded.Palette, "Stil ändern", active = expanded == "stil") { expanded = if (expanded == "stil") null else "stil" }
                    if (sel.canFill) BarAction(Icons.Rounded.FormatColorFill, "Füllung", active = expanded == "fuellung") {
                        expanded = if (expanded == "fuellung") null else "fuellung"
                    }
                    if (sel.canArrow) BarAction(Icons.Rounded.East, "Pfeil") { view?.cycleArrowsSelection() }
                    if (sel.canAddPoint) BarAction(Icons.Rounded.AddCircleOutline, "Punkt +") { view?.addPointToSelection() }
                    if (sel.hasInk) BarAction(Icons.Rounded.Straighten, "Begradigen", onClick = onStraighten)
                    BarAction(Icons.Rounded.FlipToFront, "Nach vorne") { view?.bringSelectionToFront() }
                    BarAction(Icons.Rounded.FlipToBack, "Nach hinten") { view?.sendSelectionToBack() }
                }
                when (expanded) {
                    "stil" -> Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp).width(340.dp)) {
                        ColorRow(SketchViewModel.PALETTE.take(8) + SketchViewModel.PALETTE.drop(12).take(1)) { view?.recolorSelection(it) }
                        var w by remember { mutableFloatStateOf(2f) }
                        PanelSlider("Stärke", w, 0.5f..12f, { w = it; view?.restyleSelection(it) })
                    }
                    "fuellung" -> Box(Modifier.padding(8.dp).width(360.dp)) {
                        var alpha by remember { mutableFloatStateOf(vm.fillAlpha) }
                        var base by remember { mutableIntStateOf(-1) }
                        FillChooser(base, alpha) { b, a -> base = b; alpha = a; view?.fillSelection(SketchViewModel.fillColor(b, a)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .semantics { contentDescription = label },
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// Einfaches Schreibfeld
// ---------------------------------------------------------------------------------------------

@Composable
private fun WritingPad(vm: SketchViewModel, view: SketchView?, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().height(280.dp).padding(horizontal = 12.dp).testTag("schreibfeld"),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 16.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        var pad by remember { mutableStateOf<PadView?>(null) }
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Schreibfeld", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Groß schreiben – kurz pausieren überträgt es an die blaue Markierung. Seite antippen = Position setzen.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PadAction(Icons.Rounded.SpaceBar, "Leerzeichen") { pad?.commitNow(); view?.padSpace() }
                PadAction(Icons.Rounded.KeyboardReturn, "Neue Zeile") { pad?.commitNow(); view?.newPadLine() }
                PadAction(Icons.Rounded.Close, "Schreibfeld schließen") { pad?.commitNow(); vm.setPadActive(false) }
            }
            AndroidView(
                modifier = Modifier.fillMaxSize().padding(12.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                factory = { ctx ->
                    PadView(ctx).apply {
                        onCommit = { strokes, pressures, line, baseline -> view?.commitPad(strokes, pressures, line, baseline) }
                        pad = this
                    }
                },
                update = { p ->
                    p.penColor = vm.config.penColor
                    p.penSizeUnits = vm.config.penSize
                    p.stylusOnly = vm.config.stylusOnly
                    p.pageLineHeight = view?.padLineHeight ?: 26f
                },
            )
        }
    }
}

@Composable
private fun PadAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface) }
}

// ---------------------------------------------------------------------------------------------
// Dialoge: Begradigen (Vorschau) und Handschrift in Text
// ---------------------------------------------------------------------------------------------

@Composable
private fun CleanupDialog(ink: List<InkItem>, onApply: (Map<Long, InkItem>) -> Unit, onDismiss: () -> Unit) {
    val result = remember(ink) { HandwritingCleanup.straighten(ink) }
    val after = remember(result) { ink.map { result[it.id] ?: it } }
    val area = remember(ink, after) {
        val a = ItemRender.bounds(ink.flatMap { ItemRender.strokes(it) })
        val b = ItemRender.bounds(after.flatMap { ItemRender.strokes(it) })
        floatArrayOf(minOf(a[0], b[0]), minOf(a[1], b[1]), maxOf(a[2], b[2]), maxOf(a[3], b[3]))
    }
    val before = remember(ink) { NotesExport.renderItems(ink, area, 900)?.asImageBitmap() }
    val afterImg = remember(after) { NotesExport.renderItems(after, area, 900)?.asImageBitmap() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Handschrift begradigen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Zeilen werden gerade gerückt, Wörter auf eine gemeinsame Grundlinie gesetzt. Deine Handschrift bleibt erhalten.", fontSize = 13.sp)
                PreviewPair("Vorher", before, "Nachher", afterImg)
            }
        },
        confirmButton = { TextButton(onClick = { onApply(result); onDismiss() }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun PreviewPair(l1: String, a: androidx.compose.ui.graphics.ImageBitmap?, l2: String, b: androidx.compose.ui.graphics.ImageBitmap?) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(l1 to a, l2 to b).forEach { (label, img) ->
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).background(Color.White)) {
                    if (img != null) Image(img, null, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
                }
            }
        }
    }
}

@Composable
private fun Steps(vararg steps: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        steps.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) { Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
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
                "Zum Übernehmen in eine andere Notiz: Auswahl (Lasso) antippen, alles einkreisen und „Kopieren“ wählen.",
                "In deiner Ziel-Notiz lange tippen und „Einfügen“ wählen.",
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
                    "Zeichnen und am Ende kurz halten: Linien werden gerade, Kreise, Rechtecke, Dreiecke und Pfeile sauber, Kurven glatt. Ein „V“ an ein Linienende gezeichnet wird zur Pfeilspitze.",
                    "Blaue Punkte an Formen ziehen ändert die Form oder Kurve. Doppeltippen auf einen Punkt entfernt ihn.",
                    "Auswahl: einkreisen oder antippen, dann verschieben, an den Ecken skalieren, an den Kanten Breite/Höhe ändern, oben drehen.",
                    "„A“-Symbol: Handschrift begradigen, Schreibhilfe. Stift mit A: Handschrift in Text.",
                    "Schreibfeld: groß schreiben, es wird verkleinert an die Seite übertragen. Laserpointer: zeigen, ohne zu zeichnen. Lupe mit Schloss: Zoom sperren.",
                    "Blatt-Symbol oben: Skizze als echte Samsung-Notes-Notiz öffnen (Stiftstriche, keine Bilder).",
                )
                Text(
                    "Jede übertragene Skizze liegt zusätzlich unter $downloadsPath. Textmarker und Füllungen bleiben durchsichtig.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

/** Versionsname der App (für die Einstellungen). */
@Composable
private fun appVersion(): String {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
}
