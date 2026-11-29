package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.core.animateDpAsState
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
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (sel) MaterialTheme.colorScheme.surface else Color.Transparent)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PenPanel(vm: SketchViewModel) {
    val c = vm.config
    val body = Color(0xFF5E6168)
    PanelCard(372.dp, Modifier.testTag("menue_stift")) {
        // Stiftarten wie in Samsung Notes (ausgewählter Stift steht höher)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            listOf(PenType.FUELLER, PenType.STIFT, PenType.BLEISTIFT, PenType.PINSEL).forEach { p ->
                val sel = c.penType == p
                val lift by animateDpAsState(if (sel) 0.dp else 12.dp, label = "lift")
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.RadioButton) { vm.selectPenType(p) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .semantics { contentDescription = p.label },
                ) {
                    Box(Modifier.height(78.dp).width(28.dp)) {
                        PenIllustration(p, Color(if (sel) c.penColor else 0xFF2B2B2B.toInt()), body, Modifier.offset(y = lift).width(28.dp).height(66.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        p.label, fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        // Favoriten
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Text("Favoriten", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            vm.favorites.forEach { f -> FavoriteChip(f, onClick = { vm.applyFavorite(f) }, onLongClick = { vm.removeFavorite(f) }) }
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { vm.addFavorite() }
                    .semantics { contentDescription = "Als Favorit speichern" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(6.dp))
        PanelSlider("Größe", c.penSize, 0.5f..14f, vm::setPenSize)
        StrokePreview(Color(c.penColor).copy(alpha = if (c.penType == PenType.BLEISTIFT) 0.75f else 1f), c.penSize)
        SectionLabel("Farbe")
        ColorPalette(SketchViewModel.PALETTE, c.penColor, vm::setPenColor)
        HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        SwitchRow("Formen automatisch korrigieren", c.autoShape, vm::setAutoShape, "Kreise, Rechtecke, Linien und Pfeile werden beim Loslassen sauber")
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
fun HighlighterPanel(vm: SketchViewModel) {
    val c = vm.config
    PanelCard(360.dp, Modifier.testTag("menue_marker")) {
        PanelSlider("Größe", c.highlighterSize, 4f..40f, vm::setHighlighterSize)
        PanelSlider("Deckkraft", c.highlighterAlpha, 0.15f..0.8f, vm::setHighlighterAlpha, format = { "${(it * 100).roundToInt()} %" }, step = 0.05f)
        StrokePreview(Color(ItemRender.withAlpha(c.highlighterColor, c.highlighterAlpha)), c.highlighterSize)
        SectionLabel("Farbe")
        ColorPalette(SketchViewModel.HIGHLIGHTER_COLORS + SketchViewModel.PALETTE.drop(4).take(10), c.highlighterColor, vm::setHighlighterColor)
        Text(
            "Durchsichtig – die Schrift darunter bleibt lesbar. Am Ende halten = gerade Linie.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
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
fun ShapesPanel(vm: SketchViewModel) {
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
        PanelSlider("Linie", c.shapeWidth, 0.5f..12f, vm::setShapeWidth)
        ColorPalette(SketchViewModel.PALETTE, c.shapeColor, vm::setShapeColor)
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
fun AssistPanel(vm: SketchViewModel, hasSelection: Boolean, onStraighten: () -> Unit, onToText: () -> Unit) {
    val c = vm.config
    PanelCard(340.dp, Modifier.testTag("menue_assistent")) {
        Text("Schrift-Assistent", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (hasSelection) "Gilt für die Auswahl." else "Gilt für die ganze Seite – oder vorher mit der Auswahl eingrenzen.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 10.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelButton("Begradigen …", Modifier.weight(1f), onClick = onStraighten)
            PanelButton("In Text …", Modifier.weight(1f), onClick = onToText)
        }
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
fun PagePanel(vm: SketchViewModel, onFormat: (PageFormat) -> Unit) {
    PanelCard(320.dp, Modifier.testTag("menue_seite")) {
        SectionLabel("Hintergrund (nur in dieser App)")
        Segmented(listOf("Leer", "Kariert", "Liniert", "Punkte"), vm.background.ordinal) { vm.selectBackground(PageBackground.entries[it]) }
        SectionLabel("Seitenformat")
        Segmented(listOf("Hochformat", "Querformat"), vm.format.ordinal) { onFormat(PageFormat.entries[it]) }
    }
}

/** Kleine Farbreihe für die Auswahl-Aktionsleiste. */
@Composable
fun ColorRow(colors: List<Int>, onColor: (Int) -> Unit) {
    Row { colors.forEach { c -> Swatch(Color(c), false, size = 24.dp) { onColor(c) } } }
}
