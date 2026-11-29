package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import de.nachhilfemanager.skizze.SketchViewModel
import de.nachhilfemanager.skizze.model.ItemRender
import de.nachhilfemanager.skizze.model.PenType
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Bausteine
// ---------------------------------------------------------------------------------------------

/** Karte im One-UI-Stil für die Werkzeug-Menüs. */
@Composable
fun PanelCard(width: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.width(width),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 10.dp,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) { content() }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
    )
}

@Composable
fun SizeSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    color: Color,
    onChange: (Float) -> Unit,
    preview: Boolean = true,
    label: String = "Größe",
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(56.dp))
        Slider(
            value = value,
            onValueChange = { onChange((it * 2).roundToInt() / 2f) },
            valueRange = range,
            modifier = Modifier.weight(1f).height(36.dp),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
        Text(
            if (value % 1f == 0f) value.toInt().toString() else "%.1f".format(value),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(36.dp).padding(start = 6.dp),
        )
    }
    if (preview) {
        // Vorschau im Maßstab der Seite auf dem Tablet (≈ 2,4 px pro Einheit)
        Canvas(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 6.dp)) {
            val unit = 1.2.dp.toPx()
            val p = Path().apply {
                moveTo(0f, size.height * 0.65f)
                cubicTo(size.width * 0.3f, -size.height * 0.1f, size.width * 0.55f, size.height * 1.1f, size.width, size.height * 0.35f)
            }
            drawPath(p, color, style = Stroke(width = value * unit, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun Swatch(color: Color, selected: Boolean, size: Dp = 30.dp, onClick: () -> Unit) {
    val ring by animateDpAsState(if (selected) 2.5.dp else 0.dp, label = "ring")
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
                .then(if (selected) Modifier.border(ring, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                .padding(if (selected) 4.dp else 1.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
        )
        if (selected && color == Color.White) Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(14.dp))
    }
}

/** Farbpalette (2 Reihen wie in Samsung Notes) + Farbspektrum. */
@Composable
fun ColorPalette(colors: List<Int>, selected: Int, onColor: (Int) -> Unit, columns: Int = 8) {
    var spectrum by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        colors.chunked(columns).forEachIndexed { row, chunk ->
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                chunk.forEach { c -> Swatch(Color(c), c == selected, size = 28.dp) { onColor(c) } }
                if (row == 0) {
                    // Farbspektrum-Knopf (Regenbogen) am Ende der ersten Reihe
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { spectrum = !spectrum }
                            .semantics { contentDescription = "Farbspektrum" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(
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
                .height(130.dp)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    fun at(o: Offset) {
                        sat = (o.x / size.width).coerceIn(0f, 1f); value = 1f - (o.y / size.height).coerceIn(0f, 1f); emit()
                    }
                    detectTapGestures { at(it) }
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
            val x = hue / 360f * size.width
            drawCircle(Color.White, 8.dp.toPx(), Offset(x, size.height / 2), style = Stroke(3.dp.toPx()))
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
                    .clickable(role = Role.RadioButton) { onSelect(i) },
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

// ---------------------------------------------------------------------------------------------
// Menüs der Werkzeuge
// ---------------------------------------------------------------------------------------------

@Composable
fun PenPanel(vm: SketchViewModel) {
    val c = vm.config
    val body = MaterialTheme.colorScheme.onSurfaceVariant
    PanelCard(360.dp, Modifier.testTag("menue_stift")) {
        // Stiftarten wie in Samsung Notes: Füller, Stift, Bleistift
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            listOf(PenType.FUELLER, PenType.STIFT, PenType.BLEISTIFT).forEach { p ->
                val sel = c.penType == p
                val lift by animateDpAsState(if (sel) 0.dp else 12.dp, label = "lift")
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.RadioButton) { vm.selectPenType(p) }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .semantics { contentDescription = p.label },
                ) {
                    // ausgewählter Stift steht höher (wie in Samsung Notes)
                    Box(Modifier.height(82.dp).width(30.dp)) {
                        PenIllustration(
                            p, Color(c.penColor), body,
                            Modifier.offset(y = lift).width(30.dp).height(68.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        p.label, fontSize = 13.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        SizeSlider(c.penSize, 0.5f..12f, Color(c.penColor).copy(alpha = if (c.penType == PenType.BLEISTIFT) 0.75f else 1f), vm::setPenSize)
        SectionLabel("Farbe")
        ColorPalette(SketchViewModel.PALETTE, c.penColor, vm::setPenColor)
    }
}

@Composable
fun HighlighterPanel(vm: SketchViewModel) {
    val c = vm.config
    PanelCard(360.dp, Modifier.testTag("menue_marker")) {
        Text("Textmarker", style = MaterialTheme.typography.titleMedium)
        Text(
            "Liegt immer unter der Schrift. Am Ende halten = gerade Linie.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        SizeSlider(c.highlighterSize, 4f..40f, Color(ItemRender.composite(c.highlighterColor, ItemRender.HIGHLIGHT_ALPHA)), vm::setHighlighterSize)
        SectionLabel("Farbe")
        ColorPalette(SketchViewModel.HIGHLIGHTER_COLORS + SketchViewModel.PALETTE.drop(4).take(10), c.highlighterColor, vm::setHighlighterColor)
    }
}

@Composable
fun EraserPanel(vm: SketchViewModel, onClearAll: () -> Unit) {
    val c = vm.config
    PanelCard(340.dp, Modifier.testTag("menue_radierer")) {
        Segmented(listOf("Strich-Radierer", "Bereichs-Radierer"), c.eraserMode.ordinal) { vm.setEraserMode(EraserMode.entries[it]) }
        Text(
            if (c.eraserMode == EraserMode.STROKE) "Entfernt ganze Striche und Formen." else "Entfernt nur, worüber du radierst (Formen ganz).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(6.dp))
        SizeSlider(c.eraserSize, 6f..40f, MaterialTheme.colorScheme.onSurfaceVariant, vm::setEraserSize, preview = false)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("Nur Textmarker radieren", modifier = Modifier.weight(1f))
            Switch(checked = c.eraseHighlighterOnly, onCheckedChange = vm::setEraseHighlighterOnly)
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
        TextButton(onClick = onClearAll, modifier = Modifier.fillMaxWidth(), enabled = !vm.document.isEmpty) {
            Text("Alles löschen", color = if (vm.document.isEmpty) Color.Unspecified else MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SelectPanel(vm: SketchViewModel, onSelectAll: () -> Unit, onPaste: () -> Unit) {
    val c = vm.config
    PanelCard(320.dp, Modifier.testTag("menue_auswahl")) {
        Segmented(listOf("Lasso", "Rechteck"), c.selectMode.ordinal) { vm.setSelectMode(SelectMode.entries[it]) }
        Text(
            "Einkreisen oder antippen. Ziehen verschiebt, Ecken skalieren, der runde Griff oben dreht. " +
                "Bei Formen und Kurven die blauen Punkte ziehen.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onSelectAll, enabled = !vm.document.isEmpty) {
                Icon(Icons.Rounded.SelectAll, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Alles auswählen")
            }
            TextButton(onClick = onPaste, enabled = vm.clipboard.isNotEmpty()) {
                Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Einfügen")
            }
        }
    }
}

@Composable
fun ShapesPanel(vm: SketchViewModel) {
    val c = vm.config
    PanelCard(380.dp, Modifier.testTag("menue_formen")) {
        val rows = ShapeTool.entries.chunked(5)
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { st ->
                    val sel = c.shapeTool == st
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(66.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable(role = Role.RadioButton) { vm.setShapeTool(st) }
                            .padding(vertical = 6.dp)
                            .semantics { contentDescription = st.label },
                    ) {
                        ShapeGlyph(st, if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                        Text(
                            if (st == ShapeTool.AXES) "Achsen" else st.label,
                            fontSize = 11.sp, maxLines = 1,
                            color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        SizeSlider(c.shapeWidth, 0.5f..12f, Color(c.shapeColor), vm::setShapeWidth, preview = false, label = "Linie")
        ColorPalette(SketchViewModel.PALETTE, c.shapeColor, vm::setShapeColor)
        SectionLabel("Füllung (Rechteck, Ellipse, Dreieck, Raute)")
        FillChooser(vm.fillBase, vm.fillLevel) { base, level -> vm.setFill(base, level) }
        Text(
            "Tipp: Mit dem Stift zeichnen und am Ende kurz halten – Linien werden gerade, Kreise und Ecken sauber.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** Auswahl der Füllung: keine oder Farbe in drei Stufen. */
@Composable
fun FillChooser(base: Int, level: Int, onChange: (Int, Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // „Keine“
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onChange(0, level) }
                    .semantics { contentDescription = "Keine Füllung" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(26.dp)) {
                    drawCircle(Color(0xFFB0B4C0), style = Stroke(1.5.dp.toPx()))
                    drawLine(Color(0xFFE53935), Offset(size.width * 0.2f, size.height * 0.8f), Offset(size.width * 0.8f, size.height * 0.2f), 2.dp.toPx())
                    if (base == 0) drawCircle(Color(0xFF2F7CF6), radius = size.minDimension / 2 + 3.dp.toPx(), style = Stroke(2.dp.toPx()))
                }
            }
            listOf(0xFF1E5BD8, 0xFFE53935, 0xFF2E7D32, 0xFFFDD835, 0xFFFB8C00, 0xFF8E24AA, 0xFF9E9E9E).map { it.toInt() }.forEach { b ->
                Swatch(Color(SketchViewModel.tintedFill(b, level)), base == b, size = 28.dp) { onChange(b, level) }
            }
        }
        if (base != 0) Segmented(SketchViewModel.FILL_LEVEL_NAMES, level) { onChange(base, it) }
    }
}

/** Kleine Farbreihe für die Auswahl-Aktionsleiste. */
@Composable
fun ColorRow(colors: List<Int>, onColor: (Int) -> Unit) {
    Row { colors.forEach { c -> Swatch(Color(c), false, size = 26.dp) { onColor(c) } } }
}
