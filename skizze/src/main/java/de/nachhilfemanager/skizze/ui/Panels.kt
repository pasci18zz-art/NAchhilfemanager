package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import de.nachhilfemanager.skizze.model.PageStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nachhilfemanager.skizze.PenFavorite
import de.nachhilfemanager.skizze.SketchViewModel
import de.nachhilfemanager.skizze.model.ItemRender
import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.PageFormat
import de.nachhilfemanager.skizze.model.PenType
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Bausteine im One-UI-Stil
// ---------------------------------------------------------------------------------------------

/** Karte für die Werkzeug-Menüs (weiß, runde Ecken, weicher Schatten – wie die Pop-ups in Samsung Notes). */
@Composable
fun PanelCard(width: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.width(width),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) { content() }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
    )
}

@Composable
fun PanelSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    format: (Float) -> String = { if (it % 1f == 0f) it.toInt().toString() else "%.1f".format(it) },
    step: Float = 0.5f,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 15.sp, modifier = Modifier.width(78.dp))
        Slider(
            value = value,
            onValueChange = { onChange(((it / step).roundToInt() * step).coerceIn(range.start, range.endInclusive)) },
            valueRange = range,
            modifier = Modifier.weight(1f).height(36.dp),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onSurface,
                activeTrackColor = MaterialTheme.colorScheme.onSurface,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
        Text(format(value), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(44.dp).padding(start = 8.dp))
    }
}

/** Vorschau eines Strichs im Maßstab der Seite (≈ 2,4 px pro Einheit auf dem Tab S10+). */
@Composable
fun StrokePreview(color: Color, width: Float) {
    Canvas(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp)) {
        val unit = 1.2.dp.toPx()
        val p = Path().apply {
            moveTo(0f, size.height * 0.65f)
            cubicTo(size.width * 0.3f, -size.height * 0.1f, size.width * 0.55f, size.height * 1.1f, size.width, size.height * 0.35f)
        }
        drawPath(p, color, style = Stroke(width = width * unit, cap = StrokeCap.Round))
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, hint: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onChange(!checked) }
            .padding(vertical = 6.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp)
            if (hint != null) Text(hint, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
fun Swatch(color: Color, selected: Boolean, size: Dp = 28.dp, onClick: () -> Unit) {
    val ring by animateDpAsState(if (selected) 2.dp else 0.dp, label = "ring")
    Box(
        Modifier
            .size(size + 8.dp)
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "Farbe" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .then(if (selected) Modifier.border(ring, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                .padding(if (selected) 3.5.dp else 0.dp)
                .clip(CircleShape)
                .background(color)
                .border(0.8.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
        )
        if (selected && color.luminanceApprox() > 0.85f) Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(14.dp))
    }
}

private fun Color.luminanceApprox() = 0.3f * red + 0.59f * green + 0.11f * blue

/** Farbpalette (2 Reihen wie in Samsung Notes) + Farbspektrum. */
@Composable
fun ColorPalette(colors: List<Int>, selected: Int, onColor: (Int) -> Unit, columns: Int = 8) {
    var spectrum by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        colors.chunked(columns).forEachIndexed { row, chunk ->
            Row {
                chunk.forEach { c -> Swatch(Color(c), (c and 0xFFFFFF) == (selected and 0xFFFFFF), size = 26.dp) { onColor(c) } }
                if (row == 0) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable { spectrum = !spectrum }
                            .semantics { contentDescription = "Farbspektrum" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).background(
                                Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)),
                            ),
                        )
                    }
                }
            }
        }
        if (spectrum) {
            Spacer(Modifier.height(8.dp))
            SpectrumPicker(selected, onColor)
        }
    }
}

/** Pipetten-Knopf: Farbe von der Seite übernehmen. */
@Composable
fun PipetteButton(onPick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onPick)
            .semantics { contentDescription = "Pipette" },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(22.dp) { eyedropperGlyph(Color(0xFF3A3A3A)) }
    }
}

/**
 * Farbsätze wie in Samsung Notes: Name, Punkte und Pfeile zum Blättern (auch durch Wischen über die Farben),
 * dazu die Pipette.
 */
@Composable
fun ColorSets(vm: SketchViewModel, selected: Int, onColor: (Int) -> Unit, onPick: () -> Unit) {
    val sets = SketchViewModel.COLOR_SETS
    val set = vm.colorSet
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp)) {
        Text(sets[set].first, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        sets.indices.forEach { i ->
            val dot by animateDpAsState(if (i == set) 14.dp else 6.dp, tween(220, easing = OneUiEasing), label = "punkt")
            Box(
                Modifier.padding(horizontal = 2.dp).height(6.dp).width(dot).clip(CircleShape)
                    .background(if (i == set) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            )
        }
        Spacer(Modifier.weight(1f))
        SmallArrow(Icons.Rounded.ChevronLeft, "Vorheriger Farbsatz", set > 0) { vm.selectColorSet(set - 1) }
        SmallArrow(Icons.Rounded.ChevronRight, "Nächster Farbsatz", set < sets.size - 1) { vm.selectColorSet(set + 1) }
        PipetteButton(onPick)
    }
    AnimatedContent(
        targetState = set,
        transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (slideInHorizontally(tween(260, easing = OneUiEasing)) { it * dir / 3 } + fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(260, easing = OneUiEasing)) { -it * dir / 3 } + fadeOut(tween(160)))
        },
        label = "farbsatz",
        modifier = Modifier.pointerInput(set) {
            var dx = 0f
            detectHorizontalDragGestures(
                onDragStart = { dx = 0f },
                onDragEnd = {
                    if (dx < -60f && set < sets.size - 1) vm.selectColorSet(set + 1)
                    if (dx > 60f && set > 0) vm.selectColorSet(set - 1)
                },
            ) { _, amount -> dx += amount }
        },
    ) { s ->
        ColorPalette(sets[s].second, selected, onColor)
    }
}

@Composable
private fun SmallArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.3f))
    }
}

/** Farbspektrum: Sättigung/Helligkeit-Feld und Farbton-Leiste. */
@Composable
fun SpectrumPicker(color: Int, onColor: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    fun emit() = onColor(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures { o -> sat = (o.x / size.width).coerceIn(0f, 1f); value = 1f - (o.y / size.height).coerceIn(0f, 1f); emit() }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        sat = (change.position.x / size.width).coerceIn(0f, 1f)
                        value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                        emit()
                    }
                },
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val c = Offset(sat * size.width, (1 - value) * size.height)
            drawCircle(Color.White, 9.dp.toPx(), c, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.4f), 10.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
                .pointerInput(Unit) { detectTapGestures { hue = (it.x / size.width).coerceIn(0f, 1f) * 360f; emit() } }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ -> hue = (change.position.x / size.width).coerceIn(0f, 1f) * 360f; emit() }
                },
        ) {
            drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }))
            drawCircle(Color.White, 8.dp.toPx(), Offset(hue / 360f * size.width, size.height / 2), style = Stroke(3.dp.toPx()))
        }
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp),
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            val bg by animateColorAsState(
                if (sel) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0f),
                tween(220, easing = OneUiEasing), label = "segment",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(bg)
                    .clickable(role = Role.RadioButton) { onSelect(i) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

@Composable
fun PanelButton(label: String, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 1f else 0.5f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                danger -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Menüs der Werkzeuge
// ---------------------------------------------------------------------------------------------

/** Größe als Wert 0–100 (wie der Regler in Samsung Notes). */
@Composable
fun PercentSlider(label: String, percent: Int, onChange: (Int) -> Unit) {
    PanelSlider(label, percent.toFloat(), 0f..100f, { onChange(it.roundToInt()) }, format = { it.roundToInt().toString() }, step = 1f)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PenPanel(vm: SketchViewModel, onPick: () -> Unit) {
    val c = vm.config
    val body = Color(0xFF5E6168)
    var typeList by remember { mutableStateOf(false) }
    PanelCard(392.dp, Modifier.testTag("menue_stift")) {
        AnimatedContent(
            targetState = typeList,
            transitionSpec = {
                val dir = if (targetState) 1 else -1
                (slideInHorizontally(tween(ONE_UI_MEDIUM, easing = OneUiEasing)) { it * dir / 4 } + fadeIn(tween(ONE_UI_SHORT))) togetherWith
                    (slideOutHorizontally(tween(ONE_UI_SHORT, easing = OneUiEasing)) { -it * dir / 4 } + fadeOut(tween(140)))
            },
            label = "stiftmenue",
        ) { listOpen ->
            if (listOpen) {
                // Untermenü „Stift“: alle Stiftarten als Liste, wie in Samsung Notes
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).clickable { typeList = false }.semantics { contentDescription = "Zurück" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.ChevronLeft, null) }
                        Text("Stift", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                    listOf(PenType.FUELLER, PenType.STIFT, PenType.BLEISTIFT, PenType.KALLIGRAFIE, PenType.PINSEL).forEach { p ->
                        val sel = c.penType == p
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (sel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                .clickable(role = Role.RadioButton) { vm.selectPenType(p); typeList = false }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .semantics { contentDescription = p.label },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(width = 30.dp, height = 58.dp)) {
                                PenIllustration(p, Color(if (sel) c.penColor else 0xFF2B2B2B.toInt()), body, Modifier.width(26.dp).height(56.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Text(p.label, fontSize = 17.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                            if (sel) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            } else {
                Column {
                    // Aktueller Stift: antippen öffnet das Untermenü mit allen Stiften
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { typeList = true }
                            .padding(vertical = 4.dp, horizontal = 4.dp)
                            .semantics { contentDescription = "Stiftart wählen" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(width = 34.dp, height = 62.dp)) {
                            PenIllustration(c.penType, Color(c.penColor), body, Modifier.width(30.dp).height(60.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Stift", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(c.penType.label, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    // Favoriten: Stern speichert den aktuellen Stift, lange drücken entfernt
                    val current = PenFavorite(c.penType, c.penColor, c.penSize)
                    val isFavorite = current in vm.favorites
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Favoriten", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                            if (vm.favorites.isEmpty()) {
                                Text("Stern antippen speichert diesen Stift", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            vm.favorites.forEach { f -> FavoriteChip(f, onClick = { vm.applyFavorite(f) }, onLongClick = { vm.removeFavorite(f) }) }
                        }
                        val starColor by animateColorAsState(if (isFavorite) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant, tween(220), label = "stern")
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { if (isFavorite) vm.removeFavorite(current) else vm.addFavorite() }
                                .semantics { contentDescription = if (isFavorite) "Aus Favoriten entfernen" else "Als Favorit speichern" },
                            contentAlignment = Alignment.Center,
                        ) { Glyph(24.dp) { starGlyph(starColor, filled = isFavorite) } }
                    }
                    Spacer(Modifier.height(6.dp))
                    PercentSlider("Größe", vm.currentPercent(), vm::setPercent)
                    StrokePreview(Color(c.penColor).copy(alpha = if (c.penType == PenType.BLEISTIFT) 0.75f else 1f), c.penSize)
                    ColorSets(vm, c.penColor, vm::setPenColor, onPick)
                    HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchRow("Formen automatisch korrigieren", c.autoShape, vm::setAutoShape, "Kreise, Rechtecke, Linien und Pfeile werden beim Loslassen sauber")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteChip(f: PenFavorite, onClick: () -> Unit, onLongClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 6.dp)
            .size(34.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = "Favorit ${f.pen.label}" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size((6f + f.size * 1.4f).coerceAtMost(22f).dp).clip(CircleShape).background(Color(f.color)))
    }
}

@Composable
fun HighlighterPanel(vm: SketchViewModel, onPick: () -> Unit) {
    val c = vm.config
    PanelCard(372.dp, Modifier.testTag("menue_marker")) {
        PercentSlider("Größe", vm.currentPercent(), vm::setPercent)
        PanelSlider("Deckkraft", c.highlighterAlpha, 0.15f..0.8f, vm::setHighlighterAlpha, format = { "${(it * 100).roundToInt()} %" }, step = 0.05f)
        StrokePreview(Color(ItemRender.withAlpha(c.highlighterColor, c.highlighterAlpha)), c.highlighterSize)
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Farbe")
            Spacer(Modifier.weight(1f))
            PipetteButton(onPick)
        }
        ColorPalette(SketchViewModel.HIGHLIGHTER_COLORS + SketchViewModel.PALETTE.drop(4).take(10), c.highlighterColor, vm::setHighlighterColor)
        HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        SwitchRow("Gerade Linien", c.highlighterStraight, vm::setHighlighterStraight, "Jeder Strich wird gerade – zum Markieren von Text")
        Text(
            "Durchsichtig – die Schrift darunter bleibt lesbar.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
fun EraserPanel(vm: SketchViewModel, onClearAll: () -> Unit) {
    val c = vm.config
    PanelCard(340.dp, Modifier.testTag("menue_radierer")) {
        Segmented(listOf("Strich-Radierer", "Bereichs-Radierer"), c.eraserMode.ordinal) { vm.setEraserMode(EraserMode.entries[it]) }
        Spacer(Modifier.height(10.dp))
        PanelSlider("Größe", c.eraserSize, 6f..40f, vm::setEraserSize, step = 1f)
        SwitchRow("Nur Textmarker radieren", c.eraseHighlighterOnly, vm::setEraseHighlighterOnly)
        SwitchRow("Formen auch radieren", c.eraseShapes, vm::setEraseShapes, "Sonst bleiben Formen und Text geschützt")
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        PanelButton("Alles löschen", Modifier.fillMaxWidth(), danger = true, enabled = !vm.empty, onClick = onClearAll)
    }
}

@Composable
fun SelectPanel(vm: SketchViewModel, onSelectAll: () -> Unit, onPaste: () -> Unit) {
    val c = vm.config
    PanelCard(320.dp, Modifier.testTag("menue_auswahl")) {
        Segmented(listOf("Lasso", "Rechteck"), c.selectMode.ordinal) { vm.setSelectMode(SelectMode.entries[it]) }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelButton("Alles auswählen", Modifier.weight(1f), enabled = !vm.empty, onClick = onSelectAll)
            PanelButton("Einfügen", Modifier.weight(1f), enabled = vm.clipboard.isNotEmpty(), onClick = onPaste)
        }
    }
}

@Composable
fun ShapesPanel(vm: SketchViewModel, onPick: () -> Unit) {
    val c = vm.config
    PanelCard(380.dp, Modifier.testTag("menue_formen")) {
        ShapeTool.entries.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { st ->
                    val sel = c.shapeTool == st
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                            .clickable(role = Role.RadioButton) { vm.setShapeTool(st) }
                            .padding(vertical = 6.dp)
                            .semantics { contentDescription = st.label },
                    ) {
                        ShapeGlyph(st, MaterialTheme.colorScheme.onSurface)
                        Text(if (st == ShapeTool.AXES) "Achsen" else st.label, fontSize = 11.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        PercentSlider("Linie", vm.currentPercent(), vm::setPercent)
        ColorSets(vm, c.shapeColor, vm::setShapeColor, onPick)
        SectionLabel("Füllung (Rechteck, Ellipse, Dreieck, Raute)")
        FillChooser(vm.fillBase, vm.fillAlpha) { base, alpha -> vm.setFill(base, alpha) }
    }
}

/** Füllung: keine oder Farbe mit Deckkraft (durchsichtig, damit Linien und Text darunter lesbar bleiben). */
@Composable
fun FillChooser(base: Int, alpha: Float, onChange: (Int, Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onChange(0, alpha) }
                    .semantics { contentDescription = "Keine Füllung" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(26.dp)) {
                    drawCircle(Color(0xFFB0B4C0), style = Stroke(1.5.dp.toPx()))
                    drawLine(Color(0xFFE53935), Offset(size.width * 0.2f, size.height * 0.8f), Offset(size.width * 0.8f, size.height * 0.2f), 2.dp.toPx())
                    if (base == 0) drawCircle(Color(0xFF2B2B2B), radius = size.minDimension / 2 + 3.dp.toPx(), style = Stroke(2.dp.toPx()))
                }
            }
            listOf(0xFF0D4B9B, 0xFFE00000, 0xFF077D55, 0xFFFDD835, 0xFFFB8C00, 0xFF8E24AA, 0xFF9E9E9E).map { it.toInt() }.forEach { b ->
                Swatch(Color(b).copy(alpha = alpha.coerceAtLeast(0.25f)), base == b, size = 26.dp) { onChange(b, alpha) }
            }
        }
        if (base != 0) PanelSlider("Deckkraft", alpha, 0.1f..1f, { onChange(base, it) }, format = { "${(it * 100).roundToInt()} %" }, step = 0.05f)
    }
}

/** Schrift-Assistent: Handschrift begradigen und Schreibhilfe. */
@Composable
fun AssistPanel(vm: SketchViewModel, hasSelection: Boolean, onStraighten: () -> Unit) {
    val c = vm.config
    PanelCard(340.dp, Modifier.testTag("menue_assistent")) {
        Text("Schrift-Assistent", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (hasSelection) "Gilt für die Auswahl." else "Gilt für die ganze Seite – oder vorher mit der Auswahl eingrenzen.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 10.dp),
        )
        PanelButton("Begradigen …", Modifier.fillMaxWidth(), onClick = onStraighten)
        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        SectionLabel("Schreibhilfe")
        SwitchRow("Hilfslinien beim Schreiben", c.guides, vm::setGuides, "Ober-, Mittel- und Grundlinie der aktuellen Zeile")
        SwitchRow("Zeilen automatisch ausrichten", c.autoAlign, vm::setAutoAlign, "Begradigt eine Zeile, sobald du in der nächsten weiterschreibst")
    }
}

@Composable
fun LaserPanel(vm: SketchViewModel) {
    PanelCard(300.dp, Modifier.testTag("menue_laser")) {
        Text("Laserpointer", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text("Zeigt auf etwas, ohne die Notiz zu verändern.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row { SketchViewModel.LASER_COLORS.forEach { col -> Swatch(Color(col), col == vm.config.laserColor) { vm.setLaserColor(col) } } }
    }
}

/** Seiteneinstellungen: Hintergrund und Format. */
@Composable
fun PagePanel(vm: SketchViewModel, onFormat: (PageFormat) -> Unit, onRemoveLastPage: () -> Unit, onAddTemplate: () -> Unit) {
    PanelCard(392.dp, Modifier.testTag("menue_seite")) {
        SectionLabel("Seitenvorlage ${vm.templateTargetLabel()}")
        PageBackground.entries.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { bg ->
                    val sel = vm.shownTemplate.background == bg && vm.shownTemplate.custom == null
                    val ring by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, tween(200), label = "vorlage")
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.RadioButton) { vm.selectBackground(bg) }
                            .padding(vertical = 4.dp)
                            .semantics { contentDescription = bg.label },
                    ) {
                        TemplatePreview(
                            bg, Color(vm.pageColor),
                            Modifier.width(40.dp).height(54.dp).border(if (sel) 2.dp else 1.dp, ring, RoundedCornerShape(5.dp)).clip(RoundedCornerShape(5.dp)),
                        )
                        Text(bg.label, fontSize = 10.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        SectionLabel("Eigene Vorlagen")
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.Top) {
            vm.customTemplates.forEach { name -> CustomTemplateTile(vm, name) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onAddTemplate)
                    .padding(vertical = 4.dp)
                    .semantics { contentDescription = "Vorlage hinzufügen" },
            ) {
                Box(
                    Modifier.width(40.dp).height(54.dp).clip(RoundedCornerShape(5.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, null, Modifier.size(20.dp)) }
                Text("Hinzufügen", fontSize = 10.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            "Bild oder PDF (erste Seite). Samsung-Notes-Vorlagen: leere Seite mit Vorlage in Samsung Notes als PDF teilen " +
                "und hier hinzufügen. Eigene Vorlagen bleiben in dieser App. Lange drücken entfernt eine Vorlage.",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
        )
        SectionLabel("Papierfarbe")
        Row { SketchViewModel.PAPER_COLORS.forEach { pc -> Swatch(Color(pc), pc == vm.pageColor, size = 26.dp) { vm.selectPageColor(pc) } } }
        SectionLabel("Seitenstil")
        Segmented(PageStyle.entries.map { it.label }, vm.pageStyle.ordinal) { vm.changePageStyle(PageStyle.entries[it]) }
        SectionLabel("Seitenformat")
        Segmented(listOf("Hochformat", "Querformat"), vm.format.ordinal) { onFormat(PageFormat.entries[it]) }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (vm.pageCount == 1) "1 Seite" else "${vm.pageCount} Seiten",
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            PanelButton("Entfernen", enabled = vm.pageCount > 1, onClick = onRemoveLastPage)
            Spacer(Modifier.width(8.dp))
            PanelButton("+ Seite", onClick = vm::addPage)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomTemplateTile(vm: SketchViewModel, name: String) {
    val sel = vm.shownTemplate.custom == name
    val ring by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, tween(200), label = "eigeneVorlage")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(56.dp)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = { vm.selectCustomTemplate(name) }, onLongClick = { vm.deleteCustomTemplate(name) })
            .padding(vertical = 4.dp)
            .semantics { contentDescription = "Eigene Vorlage" },
    ) {
        Box(
            Modifier.width(40.dp).height(54.dp).clip(RoundedCornerShape(5.dp))
                .border(if (sel) 2.dp else 1.dp, ring, RoundedCornerShape(5.dp))
                .background(Color(vm.pageColor)),
        ) {
            vm.templateThumbs[name]?.let { bmp ->
                androidx.compose.foundation.Image(
                    bmp.asImageBitmap(), null, Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                )
            }
        }
        Text("Eigene", fontSize = 10.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Kleine Vorschau einer Seitenvorlage. */
@Composable
fun TemplatePreview(bg: PageBackground, paper: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.background(paper)) {
        val w = size.width; val h = size.height
        val line = Color(0xFFC9D3E3); val st = 1f
        fun hl(gap: Float, from: Float = gap, x0: Float = 0f) { var y = from; while (y < h) { drawLine(line, Offset(x0, y), Offset(w, y), st); y += gap } }
        fun vl(gap: Float) { var x = gap; while (x < w) { drawLine(line, Offset(x, 0f), Offset(x, h), st); x += gap } }
        val g = w / 7f
        when (bg) {
            PageBackground.PLAIN -> Unit
            PageBackground.GRID -> { hl(g); vl(g) }
            PageBackground.GRID_SMALL -> { hl(g / 2); vl(g / 2) }
            PageBackground.LINES -> hl(g * 1.3f)
            PageBackground.LINES_NARROW -> hl(g)
            PageBackground.LINES_MARGIN -> { hl(g * 1.3f, g * 2.5f); drawLine(Color(0xFFF2A7A7), Offset(g * 1.6f, 0f), Offset(g * 1.6f, h), st) }
            PageBackground.DOTS -> { var y = g; while (y < h) { var x = g; while (x < w) { drawCircle(Color(0xFFB0BBCC), 1.4f, Offset(x, y)); x += g }; y += g } }
            PageBackground.ISO_DOTS -> { var y = g; var r = 0; while (y < h) { var x = if (r % 2 == 1) g / 2 else g; while (x < w) { drawCircle(Color(0xFFB0BBCC), 1.4f, Offset(x, y)); x += g }; y += g * 0.87f; r++ } }
            PageBackground.CORNELL -> {
                hl(g * 1.1f, g * 2f, w * 0.3f)
                drawLine(Color(0xFF9DB4D6), Offset(0f, g * 1.4f), Offset(w, g * 1.4f), 1.5f)
                drawLine(Color(0xFF9DB4D6), Offset(w * 0.28f, g * 1.4f), Offset(w * 0.28f, h * 0.8f), 1.5f)
                drawLine(Color(0xFF9DB4D6), Offset(0f, h * 0.8f), Offset(w, h * 0.8f), 1.5f)
            }
            PageBackground.MUSIC -> { var y = g * 1.2f; while (y + g < h) { for (l in 0 until 5) drawLine(Color(0xFFA9B3C2), Offset(g / 2, y + l * g / 5), Offset(w - g / 2, y + l * g / 5), st); y += g * 1.6f } }
            PageBackground.MILLIMETER -> { hl(g / 2); vl(g / 2); hl(g * 2); vl(g * 2) }
            PageBackground.TODO -> { hl(g * 1.4f, g * 2f); var y = g * 1.1f; while (y < h) { drawRect(Color(0xFF9AA6B8), Offset(g * 0.6f, y), androidx.compose.ui.geometry.Size(g * 0.6f, g * 0.6f), style = Stroke(1f)); y += g * 1.4f } }
        }
    }
}

/** Stärke einer der drei Stufen der Leiste festlegen (Wert 0–100). */
@Composable
fun PresetPanel(vm: SketchViewModel, index: Int) {
    val size = vm.sizePresets()[index.coerceIn(0, 2)]
    val c = vm.config
    val color = when (c.tool) {
        Tool.HIGHLIGHTER -> Color(ItemRender.withAlpha(c.highlighterColor, c.highlighterAlpha))
        Tool.SHAPES -> Color(c.shapeColor)
        else -> Color(c.penColor)
    }
    PanelCard(320.dp, Modifier.testTag("menue_staerke")) {
        Text("Stärke ${index + 1} festlegen", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text("Der Wert bleibt gespeichert.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
        PercentSlider("Größe", vm.percentOf(size)) { vm.setPreset(index, it) }
        StrokePreview(color, size)
    }
}

/**
 * Farb-Menü (Dropdown neben den vier festen Farben) im One-UI-Stil: Reiter „Farbfelder“ und „Spektrum“,
 * Vorschau der aktuellen Farbe mit Farbcode, eigene gespeicherte Farben und die Pipette.
 * Mit [slot] ersetzt die gewählte Farbe diesen Platz der Leiste, sonst wird sie nur benutzt.
 */
@Composable
fun ColorsPanel(vm: SketchViewModel, slot: Int?, onPick: () -> Unit) {
    val c = vm.config
    val current = when (c.tool) {
        Tool.HIGHLIGHTER -> c.highlighterColor
        Tool.SHAPES -> c.shapeColor
        Tool.LASER -> c.laserColor
        else -> c.penColor
    }
    val onColor: (Int) -> Unit = { col -> if (slot != null) vm.setSlot(slot, col) else vm.quickColor(col) }
    var tab by remember { mutableIntStateOf(0) }
    val sets = SketchViewModel.COLOR_SETS
    PanelCard(392.dp, Modifier.testTag("menue_farben")) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(if (slot != null) "Farbe ${slot + 1} festlegen" else "Farben", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                if (slot != null) Text("Ersetzt diesen Platz in der Leiste", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PipetteButton(onPick)
        }
        Spacer(Modifier.height(12.dp))
        Segmented(listOf("Farbfelder", "Spektrum"), tab) { tab = it }
        Spacer(Modifier.height(14.dp))
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(ONE_UI_MEDIUM, easing = OneUiEasing)) { it * dir / 4 } + fadeIn(tween(ONE_UI_SHORT))) togetherWith
                    (slideOutHorizontally(tween(ONE_UI_SHORT, easing = OneUiEasing)) { -it * dir / 4 } + fadeOut(tween(140)))
            },
            label = "farbreiter",
        ) { t ->
            if (t == 0) {
                Column {
                    val set = vm.colorSet
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        SmallArrow(Icons.Rounded.ChevronLeft, "Vorheriger Farbsatz", set > 0) { vm.selectColorSet(set - 1) }
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(sets[set].first, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Row(Modifier.padding(top = 4.dp)) {
                                sets.indices.forEach { i ->
                                    val dot by animateDpAsState(if (i == set) 16.dp else 6.dp, tween(220, easing = OneUiEasing), label = "punkt")
                                    Box(
                                        Modifier.padding(horizontal = 2.dp).height(6.dp).width(dot).clip(CircleShape)
                                            .background(if (i == set) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        SmallArrow(Icons.Rounded.ChevronRight, "Nächster Farbsatz", set < sets.size - 1) { vm.selectColorSet(set + 1) }
                    }
                    Spacer(Modifier.height(8.dp))
                    AnimatedContent(
                        targetState = set,
                        transitionSpec = {
                            val dir = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(tween(260, easing = OneUiEasing)) { it * dir / 3 } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(260, easing = OneUiEasing)) { -it * dir / 3 } + fadeOut(tween(160)))
                        },
                        label = "farbsatz",
                        modifier = Modifier.pointerInput(set) {
                            var dx = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dx = 0f },
                                onDragEnd = {
                                    if (dx < -60f && set < sets.size - 1) vm.selectColorSet(set + 1)
                                    if (dx > 60f && set > 0) vm.selectColorSet(set - 1)
                                },
                            ) { _, amount -> dx += amount }
                        },
                    ) { sIndex ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            sets[sIndex].second.chunked(8).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    row.forEach { col -> SwatchCell(col, (col and 0xFFFFFF) == (current and 0xFFFFFF)) { onColor(col) } }
                                }
                            }
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth()) { SpectrumPicker(current, onColor) }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
        // Aktuelle Farbe mit Farbcode; „Speichern“ legt sie bei den eigenen Farben ab
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            val shown by animateColorAsState(Color(current), tween(ONE_UI_SHORT), label = "aktuell")
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(shown)
                    .border(0.8.dp, Color.Black.copy(alpha = 0.15f), CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Aktuelle Farbe", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("#%06X".format(current and 0xFFFFFF), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            val saved = (current or 0xFF000000.toInt()) in vm.customColors
            PanelButton(if (saved) "Gespeichert" else "Speichern", enabled = !saved) { vm.addCustomColor(current) }
        }
        SectionLabel("Eigene Farben")
        if (vm.customColors.isEmpty()) {
            Text(
                "Noch keine. „Speichern“ legt die aktuelle Farbe hier ab.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                vm.customColors.forEach { col ->
                    CustomSwatch(col, (col and 0xFFFFFF) == (current and 0xFFFFFF), onClick = { onColor(col) }, onLongClick = { vm.removeCustomColor(col) })
                }
            }
            Text("Lange drücken entfernt eine eigene Farbe.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Großes Farbfeld mit Ring und Häkchen, wenn ausgewählt (One-UI-Farbauswahl). */
@Composable
private fun SwatchCell(color: Int, selected: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0f),
        tween(ONE_UI_SHORT, easing = OneUiEasing), label = "feldring",
    )
    val inner by animateDpAsState(if (selected) 28.dp else 34.dp, tween(ONE_UI_SHORT, easing = OneUiEasing), label = "feldgroesse")
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .border(2.dp, ring, CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "Farbe" },
        contentAlignment = Alignment.Center,
    ) {
        val c = Color(color)
        Box(Modifier.size(inner).clip(CircleShape).background(c).border(0.8.dp, Color.Black.copy(alpha = 0.12f), CircleShape))
        if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = if (c.luminanceApprox() > 0.6f) Color.Black else Color.White)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomSwatch(color: Int, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 6.dp)
            .size(34.dp)
            .clip(CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = "Eigene Farbe" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(Color(color))
                .border(if (selected) 2.dp else 0.6.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Black.copy(alpha = 0.15f), CircleShape),
        )
    }
}

/** Lineal und Geodreieck ein- und ausschalten. */
@Composable
fun RulerPanel(vm: SketchViewModel, onDone: () -> Unit) {
    PanelCard(340.dp, Modifier.testTag("menue_lineal")) {
        Text("Lineal und Geodreieck", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Segmented(RulerKind.entries.map { it.label }, vm.config.ruler.ordinal) { vm.setRuler(RulerKind.entries[it]); onDone() }
        Text(
            "Ein Finger verschiebt, zwei Finger drehen – bei 0°, 15°, 30° … rastet es ein. Setzt du den Stift an einer " +
                "Kante an, läuft der Strich genau an ihr entlang. Lineal: 30 cm mit mm-Skala, Geodreieck: 16 cm mit Winkelskala.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** Untermenü Stiftarten (vom aktuellen Stift in der Einstellungsleiste). */
@Composable
fun PenTypesPanel(vm: SketchViewModel, onDone: () -> Unit) {
    val c = vm.config
    val body = Color(0xFF5E6168)
    PanelCard(280.dp, Modifier.testTag("menue_stiftarten")) {
        listOf(PenType.FUELLER, PenType.STIFT, PenType.BLEISTIFT, PenType.KALLIGRAFIE, PenType.PINSEL).forEach { p ->
            val sel = c.penType == p
            val bg by animateColorAsState(if (sel) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f), tween(ONE_UI_SHORT), label = "stiftart")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg)
                    .clickable(role = Role.RadioButton) { vm.selectPenType(p); onDone() }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .semantics { contentDescription = p.label },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(width = 22.dp, height = 50.dp)) {
                    PenIllustration(p, Color(if (sel) c.penColor else 0xFF2B2B2B.toInt()), body, Modifier.width(18.dp).height(48.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text(p.label, fontSize = 16.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                if (sel) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** ⊕ Weitere Werkzeuge: Kacheln mit Namen (Schrift-Assistent, Schreibfeld, Laserpointer, Zoom-Sperre). */
@Composable
fun MoreToolsPanel(vm: SketchViewModel, onAssist: () -> Unit, onDone: () -> Unit) {
    val c = vm.config
    val ic = MaterialTheme.colorScheme.onSurface
    PanelCard(320.dp, Modifier.testTag("menue_mehr_werkzeuge")) {
        Text("Weitere Werkzeuge", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ToolTile("Schrift-Assistent", false, onAssist) { assistGlyph(Color(0xFFD7F1F3), Color(0xFF1C9AA6)) }
            ToolTile("Schreibfeld", c.padActive, { vm.setPadActive(!c.padActive); onDone() }) { padGlyph(ic) }
            ToolTile("Laserpointer", c.tool == Tool.LASER, { vm.selectTool(if (c.tool == Tool.LASER) Tool.PEN else Tool.LASER); onDone() }) { laserGlyph(Color(c.laserColor), ic) }
            ToolTile(if (c.zoomLocked) "Zoom frei" else "Zoom-Sperre", c.zoomLocked, { vm.toggleZoomLock(); onDone() }) { zoomLockGlyph(ic, c.zoomLocked) }
        }
    }
}

@Composable
private fun ToolTile(label: String, active: Boolean, onClick: () -> Unit, glyph: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    val bg by animateColorAsState(
        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant, tween(ONE_UI_SHORT), label = "kachel",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(66.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }.padding(vertical = 4.dp),
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) { Glyph(26.dp, glyph) }
        Text(label, fontSize = 11.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Kleine Farbreihe für die Auswahl-Aktionsleiste. */
@Composable
fun ColorRow(colors: List<Int>, onColor: (Int) -> Unit) {
    Row { colors.forEach { c -> Swatch(Color(c), false, size = 24.dp) { onColor(c) } } }
}
