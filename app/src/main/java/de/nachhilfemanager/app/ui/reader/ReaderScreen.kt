package de.nachhilfemanager.app.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import de.nachhilfemanager.app.data.ink.InkStroke
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.ConfirmDialog
import de.nachhilfemanager.app.ui.components.EmptyState
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassKind
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.glass
import de.nachhilfemanager.app.ui.components.rememberHaptics
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.screens.materials.exportToCache
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.LocalHazeState
import de.nachhilfemanager.app.ui.theme.readableOn
import de.nachhilfemanager.app.ui.util.appContainer
import de.nachhilfemanager.app.ui.util.appViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PenColors = listOf(0xFF1F2A44, 0xFF2D6CDF, 0xFFE03A3E, 0xFF1F9D55, 0xFF7B4DD8, 0xFFF08A24).map { it.toInt() }
private val HighlighterColors = listOf(0x66FFE14D, 0x6670E08A, 0x66FF8FC7, 0x6670C6FF, 0x66FFB45C)
private val PenWidths = listOf(0.8f, 1.2f, 1.6f, 2.4f, 3.6f)
private val HighlighterWidths = listOf(7f, 10f, 14f, 20f)

@Composable
fun ReaderScreen(ids: List<Long>, index: Int, stylusOnly: Boolean) {
    val vm = appViewModel(key = "reader-${ids.joinToString(",")}") { ReaderViewModel(it, ids, index) }
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var fullscreen by remember { mutableStateOf(false) }
    var chromeVisible by remember { mutableStateOf(true) }
    var thumbs by remember { mutableStateOf(false) }
    var jumpTo by remember { mutableStateOf<Int?>(null) }
    var widthPopup by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val canvasRef = remember { arrayOfNulls<PdfCanvasView>(1) }

    // Beim Pausieren (z. B. Tablet sperren) sofort speichern
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE || e == Lifecycle.Event.ON_STOP) {
                vm.saveNow()
                vm.persistToolSettings()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            vm.saveNow()
        }
    }

    // Vollbild: Systemleisten ausblenden
    DisposableEffect(fullscreen) {
        val window = context.findActivity()?.window
        if (window != null) {
            val ctl = WindowCompat.getInsetsController(window, view)
            if (fullscreen) {
                ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ctl.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                ctl.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars()) }
        }
    }
    BackHandler(enabled = fullscreen) { fullscreen = false }

    val showChrome = !fullscreen || chromeVisible
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val doc = vm.currentDocument
        if (uri != null && doc != null) {
            vm.saveNow()
            val container = (context.applicationContext as de.nachhilfemanager.app.NachhilfeApp).container
            container.appScope.launch {
                val ok = runCatching {
                    withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "wt")!!.use { PdfExporter.export(container, doc, it) } }
                }.isSuccess
                withContext(Dispatchers.Main) { actions.toast(if (ok) "PDF mit Notizen exportiert" else "Export fehlgeschlagen", !ok) }
            }
        }
    }
    val container = appContainer()
    val scope = rememberCoroutineScope()

    // Im Reader: zurückhaltendes Glas ohne Blur, damit Dokumente gut lesbar bleiben
    CompositionLocalProvider(LocalHazeState provides null) {
        Box(Modifier.fillMaxSize().background(if (colors.isDark) Color(0xFF1B1E2A) else Color(0xFFE7E9EE))) {
            AndroidView(
                factory = { ctx ->
                    PdfCanvasView(ctx).also { v ->
                        canvasRef[0] = v
                        v.keepScreenOn = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { v ->
                    v.listener = object : PdfCanvasView.Listener {
                        override fun onStrokeAdded(page: Int, stroke: InkStroke) = vm.onStrokeAdded(page, stroke)
                        override fun onStrokesErased(removed: Map<Int, List<InkStroke>>) = vm.onStrokesErased(removed)
                        override fun onPageChanged(page: Int) = vm.onPageChanged(page)
                        override fun onSingleTap() { if (fullscreen) chromeVisible = !chromeVisible }
                    }
                    v.darkBackground = colors.isDark
                    v.tool = vm.tool
                    v.penColor = vm.penColor
                    v.penWidth = vm.penWidth
                    v.highlighterColor = vm.highlighterColor
                    v.highlighterWidth = vm.highlighterWidth
                    v.highlighterStraight = vm.highlighterStraight
                    v.stylusOnly = stylusOnly
                    v.setDocument(vm.session, vm.ink, vm.startPage)
                },
            )
            LaunchedEffect(vm.inkVersion) { canvasRef[0]?.inkChanged() }
            LaunchedEffect(jumpTo) { jumpTo?.let { canvasRef[0]?.scrollToPage(it); jumpTo = null } }

            if (vm.loading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = AppTheme.accent)
            }
            vm.error?.let { err ->
                EmptyState(
                    Icons.Rounded.PictureAsPdf, "PDF kann nicht geöffnet werden", err,
                    Modifier.align(Alignment.Center),
                    action = { GlassButton("Zurück", { actions.back() }, icon = Icons.AutoMirrored.Rounded.ArrowBack) },
                )
            }

            // Kopfleiste
            AnimatedVisibility(
                showChrome,
                modifier = Modifier.align(Alignment.TopCenter),
                enter = slideInVertically(spring(0.85f, Spring.StiffnessMediumLow)) { -it } + fadeIn(),
                exit = slideOutVertically(tween(200)) { -it } + fadeOut(),
            ) {
                TopBar(
                    vm = vm,
                    fullscreen = fullscreen,
                    thumbs = thumbs,
                    onBack = { vm.saveNow(); actions.back() },
                    onThumbs = { thumbs = !thumbs },
                    onFullscreen = { fullscreen = !fullscreen; chromeVisible = !fullscreen },
                    onExport = {
                        vm.saveNow()
                        vm.currentDocument?.let { exportLauncher.launch(it.displayName.removeSuffix(".pdf") + " (mit Notizen).pdf") }
                    },
                    onShare = {
                        vm.saveNow()
                        val doc = vm.currentDocument ?: return@TopBar
                        scope.launch(Dispatchers.Main) {
                            val f = runCatching { exportToCache(container, doc) }.getOrNull()
                            if (f == null) { actions.toast("Teilen fehlgeschlagen", true); return@launch }
                            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    },
                                    "PDF teilen",
                                ),
                            )
                        }
                    },
                )
            }

            // Seitenübersicht
            AnimatedVisibility(
                thumbs && showChrome && vm.session != null,
                modifier = Modifier.align(Alignment.CenterStart),
                enter = slideInHorizontally(spring(0.85f, Spring.StiffnessMediumLow)) { -it } + fadeIn(),
                exit = slideOutHorizontally(tween(200)) { -it } + fadeOut(),
            ) {
                vm.session?.let { s -> ThumbnailRail(s, vm.currentPage) { jumpTo = it } }
            }

            // Werkzeugleiste
            AnimatedVisibility(
                showChrome && vm.session != null,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(spring(0.8f, Spring.StiffnessMediumLow)) { it } + fadeIn(),
                exit = slideOutVertically(tween(200)) { it } + fadeOut(),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.navigationBarsPadding().padding(bottom = 14.dp, start = 12.dp, end = 12.dp)) {
                    AnimatedVisibility(widthPopup, enter = fadeIn() + slideInVertically { it / 3 }, exit = fadeOut() + slideOutVertically { it / 3 }) {
                        WidthPopup(vm, onClearPage = { confirmClear = true }) { widthPopup = false }
                    }
                    Spacer(Modifier.height(10.dp))
                    ToolBar(vm, widthPopup) { widthPopup = !widthPopup }
                }
            }

            if (fullscreen && !chromeVisible) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(14.dp)
                        .size(44.dp)
                        .alpha(0.55f)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.35f))
                        .springClick { fullscreen = false },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.FullscreenExit, "Vollbild beenden", tint = Color.White) }
            }
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Notizen dieser Seite löschen?",
            message = "Alle Striche und Markierungen auf Seite ${vm.currentPage + 1} werden entfernt. Rückgängig ist möglich.",
            confirmText = "Löschen",
            danger = true,
            onConfirm = { confirmClear = false; vm.clearPage(vm.currentPage) },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun TopBar(
    vm: ReaderViewModel,
    fullscreen: Boolean,
    thumbs: Boolean,
    onBack: () -> Unit,
    onThumbs: () -> Unit,
    onFullscreen: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
) {
    val colors = AppTheme.colors
    Row(
        Modifier
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(26.dp), GlassKind.Floating, strong = true)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", onClick = onBack)
        Spacer(Modifier.width(6.dp))
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            if (vm.documents.size <= 1) {
                Text(
                    vm.currentDocument?.displayName?.removeSuffix(".pdf") ?: "",
                    style = AppTheme.type.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 520.dp),
                )
            } else {
                vm.documents.forEachIndexed { i, d ->
                    val sel = i == vm.index
                    Text(
                        d.displayName.removeSuffix(".pdf"),
                        style = AppTheme.type.label,
                        color = if (sel) AppTheme.accent.readableOn(colors) else colors.textSecondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .widthIn(max = 240.dp)
                            .clip(PillShape)
                            .background(if (sel) AppTheme.accent.copy(alpha = 0.16f) else Color.Transparent)
                            .springClick { if (!sel) vm.open(i) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
        val count = vm.session?.pageCount ?: 0
        if (count > 0) {
            Text(
                "${vm.currentPage + 1} / $count",
                style = AppTheme.type.label, color = colors.textSecondary,
                modifier = Modifier.clip(PillShape).background(colors.chipFill).padding(horizontal = 12.dp, vertical = 7.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        BarButton(Icons.Rounded.GridView, "Seitenübersicht", selected = thumbs, onClick = onThumbs)
        BarButton(Icons.Rounded.IosShare, "Teilen", onClick = onShare)
        BarButton(Icons.Rounded.FileDownload, "Exportieren", onClick = onExport)
        BarButton(if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, "Vollbild", onClick = onFullscreen)
    }
}

@Composable
private fun BarButton(icon: ImageVector, desc: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val accent = AppTheme.accent
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (selected) accent.copy(alpha = 0.18f) else Color.Transparent)
            .springClick(enabled = enabled, pressedScale = 0.85f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = if (!enabled) colors.textTertiary.copy(alpha = 0.4f) else if (selected) accent.readableOn(colors) else colors.textPrimary, modifier = Modifier.size(23.dp))
    }
}

@Composable
private fun ToolBar(vm: ReaderViewModel, widthOpen: Boolean, onWidth: () -> Unit) {
    val colors = AppTheme.colors
    val haptics = rememberHaptics()
    Row(
        Modifier
            .glass(PillShape, GlassKind.Floating, strong = true)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ToolButton(Icons.Rounded.PanTool, "Hand", vm.tool == ReaderTool.HAND) { vm.tool = ReaderTool.HAND }
        ToolButton(Icons.Rounded.Draw, "Stift", vm.tool == ReaderTool.PEN) { vm.tool = ReaderTool.PEN }
        ToolButton(Icons.Rounded.BorderColor, "Marker", vm.tool == ReaderTool.HIGHLIGHTER) { vm.tool = ReaderTool.HIGHLIGHTER }
        ToolButton(Icons.Rounded.FormatUnderlined, "Linie", vm.tool == ReaderTool.LINE) { vm.tool = ReaderTool.LINE }
        ToolButton(EraserIcon, "Radierer", vm.tool == ReaderTool.ERASER) { vm.tool = ReaderTool.ERASER }
        Divider()
        val hl = vm.tool == ReaderTool.HIGHLIGHTER
        val palette = if (hl) HighlighterColors else PenColors
        val current = if (hl) vm.highlighterColor else vm.penColor
        palette.forEach { c ->
            val sel = c == current
            val scale by animateFloatAsState(if (sel) 1.15f else 1f, spring(0.5f), label = "c")
            Box(
                Modifier
                    .size((30 * scale).dp)
                    .clip(CircleShape)
                    .background(Color(c).copy(alpha = 1f))
                    .border(if (sel) 3.dp else 1.dp, if (sel) colors.textPrimary.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.7f), CircleShape)
                    .springClick(pressedScale = 0.8f) {
                        haptics.tick()
                        if (hl) vm.highlighterColor = c else {
                            vm.penColor = c
                            if (vm.tool != ReaderTool.PEN && vm.tool != ReaderTool.LINE) vm.tool = ReaderTool.PEN
                        }
                    },
            )
        }
        Divider()
        WidthPreview(if (hl) vm.highlighterWidth / 4f else vm.penWidth, Color(current).copy(alpha = 1f), widthOpen, onWidth)
        Divider()
        BarButton(Icons.AutoMirrored.Rounded.Undo, "Rückgängig", enabled = vm.canUndo) { vm.undo() }
        BarButton(Icons.AutoMirrored.Rounded.Redo, "Wiederholen", enabled = vm.canRedo) { vm.redo() }
    }
}

@Composable
private fun Divider() {
    Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(28.dp).background(AppTheme.colors.divider))
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val accent = AppTheme.accent
    val lift by animateFloatAsState(if (selected) -4f else 0f, spring(0.5f, Spring.StiffnessMedium), label = "lift")
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) accent.copy(alpha = 0.18f) else Color.Transparent)
            .springClick(pressedScale = 0.88f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = if (selected) accent.readableOn(colors) else colors.textPrimary, modifier = Modifier.offset(y = lift.dp).size(24.dp))
        Text(label, style = AppTheme.type.labelSmall, color = if (selected) accent.readableOn(colors) else colors.textSecondary)
    }
}

@Composable
private fun WidthPreview(width: Float, color: Color, open: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (open) AppTheme.accent.copy(alpha = 0.18f) else colors.chipFill)
            .springClick(pressedScale = 0.85f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size((4 + width * 5).coerceIn(4f, 26f).dp).clip(CircleShape).background(color))
    }
}

@Composable
private fun WidthPopup(vm: ReaderViewModel, onClearPage: () -> Unit, onClose: () -> Unit) {
    val colors = AppTheme.colors
    val hl = vm.tool == ReaderTool.HIGHLIGHTER
    Column(
        Modifier
            .widthIn(max = 420.dp)
            .glass(RoundedCornerShape(26.dp), GlassKind.Floating, strong = true)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (hl) "Marker-Stärke" else "Strichstärke", style = AppTheme.type.titleSmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
            BarButton(Icons.Rounded.Close, "Schließen", onClick = onClose)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val options = if (hl) HighlighterWidths else PenWidths
            options.forEach { w ->
                val sel = if (hl) vm.highlighterWidth == w else vm.penWidth == w
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (sel) AppTheme.accent.copy(alpha = 0.18f) else colors.chipFill)
                        .springClick { if (hl) vm.highlighterWidth = w else vm.penWidth = w },
                    contentAlignment = Alignment.Center,
                ) {
                    val d = if (hl) w / 1.2f else 3f + w * 4.2f
                    Box(Modifier.size(d.coerceIn(3f, 22f).dp).clip(CircleShape).background(colors.textPrimary))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Slider(
            value = if (hl) vm.highlighterWidth else vm.penWidth,
            onValueChange = { if (hl) vm.highlighterWidth = it else vm.penWidth = it },
            valueRange = if (hl) 4f..28f else 0.5f..6f,
            colors = SliderDefaults.colors(thumbColor = AppTheme.accent, activeTrackColor = AppTheme.accent),
        )
        if (hl) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).springClick { vm.highlighterStraight = !vm.highlighterStraight }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (vm.highlighterStraight) AppTheme.accent else colors.chipFill),
                    contentAlignment = Alignment.Center,
                ) { if (vm.highlighterStraight) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                Spacer(Modifier.width(10.dp))
                Text("Gerade Markierungen (ideal für Textzeilen)", style = AppTheme.type.body, color = colors.textPrimary)
            }
        }
        Spacer(Modifier.height(6.dp))
        GlassButton("Notizen dieser Seite löschen", onClearPage, icon = Icons.Rounded.LayersClear, contentColor = colors.danger, compact = true)
    }
}

@Composable
private fun ThumbnailRail(session: PdfPages, current: Int, onJump: (Int) -> Unit) {
    val colors = AppTheme.colors
    val listState = rememberLazyListState()
    LaunchedEffect(current) { listState.animateScrollToItem((current - 1).coerceAtLeast(0)) }
    BoxWithConstraints(Modifier.fillMaxHeight().padding(start = 12.dp, top = 92.dp, bottom = 100.dp)) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .width(170.dp)
                .fillMaxHeight()
                .glass(RoundedCornerShape(26.dp), GlassKind.Floating, strong = true),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(session.pageSizes) { i, size ->
                val bmp by produceState<android.graphics.Bitmap?>(null, session, i) { value = session.thumbnail(i, 240) }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().springClick { onJump(i) }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(size.width / size.height)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White)
                            .border(if (i == current) 3.dp else 1.dp, if (i == current) AppTheme.accent else colors.divider, RoundedCornerShape(10.dp)),
                    ) {
                        bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("${i + 1}", style = AppTheme.type.labelSmall, color = if (i == current) AppTheme.accent.readableOn(colors) else colors.textSecondary)
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Radiergummi-Symbol (in Material Icons nicht als "Ink Eraser" enthalten). */
private val EraserIcon: ImageVector by lazy {
    ImageVector.Builder("Eraser", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = androidx.compose.ui.graphics.vector.addPathNodes(
                "M15.14,3.59a2,2 0 0,1 2.83,0l3.44,3.44a2,2 0 0,1 0,2.83L12.66,18.6H20a1,1 0 0,1 0,2H8.4a2,2 0 0,1 -1.41,-0.59L2.59,15.6a2,2 0 0,1 0,-2.83ZM9.7,9.03 4,14.73 8.4,19.13h1.43l4.17,-4.17Z",
            ),
            fill = androidx.compose.ui.graphics.SolidColor(Color.Black),
        )
    }.build()
}
