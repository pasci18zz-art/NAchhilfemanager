package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import de.nachhilfemanager.skizze.model.PenType
import kotlin.math.abs
import kotlin.math.roundToInt

/** Was die Einstellungsleiste gerade zeigt: das gewählte Werkzeug oder das Lineal. */
enum class BarFocus { TOOL, RULER }

/**
 * Feste Einstellungsleiste unter der Werkzeugleiste: immer die Einstellungen des gewählten Werkzeugs, ohne
 * herunterklappendes Menü. Wechselt das Werkzeug, gleitet der Inhalt weich über.
 */
@Composable
fun ContextBar(
    vm: SketchViewModel,
    focus: BarFocus,
    onColorMenu: (slot: Int?, anchorX: Float) -> Unit,
    onFillMenu: (anchorX: Float) -> Unit,
    onClearAll: () -> Unit,
    onSelectAll: () -> Unit,
    onPaste: () -> Unit,
    onCenterRuler: () -> Unit,
    onPenMenu: (anchorX: Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = vm.config
    val key = if (focus == BarFocus.RULER) "lineal" else c.tool.name
    AnimatedContent(
        targetState = key,
        transitionSpec = {
            (fadeIn(tween(ONE_UI_SHORT)) + slideInVertically(tween(ONE_UI_MEDIUM, easing = OneUiEasing)) { it / 3 }) togetherWith
                (fadeOut(tween(120)) + slideOutVertically(tween(ONE_UI_SHORT)) { -it / 4 })
        },
        label = "einstellungsleiste",
        modifier = modifier,
    ) { k ->
        Row(
            Modifier.height(50.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)
                .testTag("einstellungen_$k"),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                k == "lineal" -> RulerSettings(vm, onCenterRuler)
                c.tool == Tool.PEN -> {
                    Box(Modifier.testTag("menue_stift")) { CurrentPen(vm, onPenMenu) }
                    Favorites(vm)
                    BarDivider()
                    Slots(vm, onColorMenu)
                    BarDivider()
                    SizeControls(vm)
                }
                c.tool == Tool.HIGHLIGHTER -> {
                    Box(Modifier.testTag("menue_marker")) { Slots(vm, onColorMenu) }
                    BarDivider()
                    SizeControls(vm)
                    BarDivider()
                    BarSlider("Deckkraft", (c.highlighterAlpha * 100).roundToInt(), 15..80, 120.dp) { vm.setHighlighterAlpha(it / 100f) }
                    Chip("Gerade Linien", c.highlighterStraight) { vm.setHighlighterStraight(!c.highlighterStraight) }
                }
                c.tool == Tool.ERASER -> {
                    Box(Modifier.testTag("menue_radierer")) {
                        MiniSegmented(listOf("Strich", "Bereich"), c.eraserMode.ordinal) { vm.setEraserMode(EraserMode.entries[it]) }
                    }
                    BarDivider()
                    BarSlider("Größe", c.eraserSize.roundToInt(), 6..60, 150.dp) { vm.setEraserSize(it.toFloat()) }
                    BarDivider()
                    Chip("Nur Textmarker", c.eraseHighlighterOnly) { vm.setEraseHighlighterOnly(!c.eraseHighlighterOnly) }
                    Chip("Formen auch", c.eraseShapes) { vm.setEraseShapes(!c.eraseShapes) }
                    BarDivider()
                    TextAction("Alles löschen", danger = true, enabled = !vm.empty, onClick = onClearAll)
                }
                c.tool == Tool.SELECT -> {
                    MiniSegmented(listOf("Lasso", "Rechteck"), c.selectMode.ordinal) { vm.setSelectMode(SelectMode.entries[it]) }
                    BarDivider()
                    TextAction("Alles auswählen", enabled = !vm.empty, onClick = onSelectAll)
                    TextAction("Einfügen", enabled = vm.clipboard.isNotEmpty(), onClick = onPaste)
                }
                c.tool == Tool.SHAPES -> {
                    Row(Modifier.testTag("menue_formen")) {
                        ShapeTool.entries.forEach { st ->
                            BarChoice(st.label, c.shapeTool == st, { vm.setShapeTool(st) }) { ShapeGlyph(st, MaterialTheme.colorScheme.onSurface, 26.dp) }
                        }
                    }
                    BarDivider()
                    Slots(vm, onColorMenu)
                    BarDivider()
                    SizeControls(vm, withPresets = false)
                    BarDivider()
                    FillButton(vm, onFillMenu)
                }
                c.tool == Tool.LASER -> {
                    Text("Laserpointer", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slots(vm, onColorMenu)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Bausteine
// ---------------------------------------------------------------------------------------------

@Composable
fun BarDivider() {
    Box(Modifier.padding(horizontal = 8.dp).width(1.dp).height(26.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

/** Der aktuelle Stift; antippen öffnet das Untermenü mit allen Stiftarten. */
@Composable
private fun CurrentPen(vm: SketchViewModel, onPenMenu: (Float) -> Unit) {
    val c = vm.config
    val x = remember { floatArrayOf(0f) }
    Row(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .onGloballyPositioned { x[0] = it.positionInRoot().x + it.size.width / 2f }
            .clickable { onPenMenu(x[0]) }
            .padding(start = 8.dp, end = 4.dp)
            .height(44.dp)
            .semantics { contentDescription = "Stiftart wählen" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PenIllustration(c.penType, Color(c.penColor), Color(0xFF5E6168), Modifier.offset(y = 6.dp).width(14.dp).height(44.dp))
        Spacer(Modifier.width(8.dp))
        Text(c.penType.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(20.dp))
    }
}

/** Stiftarten als kleine Stifte – der gewählte steht höher (wie in Samsung Notes). */
@Suppress("unused")
@Composable
private fun PenTypes(vm: SketchViewModel) {
    val c = vm.config
    val body = Color(0xFF5E6168)
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.height(46.dp)) {
        listOf(PenType.FUELLER, PenType.STIFT, PenType.BLEISTIFT, PenType.KALLIGRAFIE, PenType.PINSEL).forEach { p ->
            val sel = c.penType == p
            val lift by animateDpAsState(if (sel) 0.dp else 9.dp, tween(ONE_UI_MEDIUM, easing = OneUiEasing), label = "stiftHoehe")
            Box(
                Modifier
                    .width(34.dp).height(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.RadioButton) { vm.selectPenType(p) }
                    .semantics { contentDescription = p.label },
                contentAlignment = Alignment.TopCenter,
            ) {
                PenIllustration(p, Color(if (sel) c.penColor else 0xFF2B2B2B.toInt()), body, Modifier.offset(y = lift).width(14.dp).height(44.dp))
            }
        }
    }
}

/** Die vier festen Farben (ausgewählte nochmal antippen = Farbe ändern) und das Farb-Menü. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Slots(vm: SketchViewModel, onColorMenu: (Int?, Float) -> Unit) {
    val c = vm.config
    val current = when (c.tool) {
        Tool.HIGHLIGHTER -> c.highlighterColor
        Tool.SHAPES -> c.shapeColor
        Tool.LASER -> c.laserColor
        else -> c.penColor
    }
    vm.slots().forEachIndexed { i, col ->
        val sel = (col and 0xFFFFFF) == (current and 0xFFFFFF)
        val ring by animateColorAsState(
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (sel) 0.6f else 0f), tween(ONE_UI_SHORT), label = "slotRing",
        )
        val x = remember { floatArrayOf(0f) }
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .onGloballyPositioned { x[0] = it.positionInRoot().x + it.size.width / 2f }
                .combinedClickable(
                    role = Role.RadioButton,
                    onClick = { if (sel && c.tool != Tool.LASER) onColorMenu(i, x[0]) else vm.quickColor(col) },
                    onLongClick = { if (c.tool != Tool.LASER) { vm.quickColor(col); onColorMenu(i, x[0]) } },
                )
                .semantics { contentDescription = "Farbe ${i + 1}" },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(32.dp).border(2.dp, ring, CircleShape))
            Box(Modifier.size(24.dp).clip(CircleShape).background(Color(col)).border(0.6.dp, Color.Black.copy(alpha = 0.12f), CircleShape))
        }
    }
    if (c.tool != Tool.LASER) {
        val x = remember { floatArrayOf(0f) }
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .onGloballyPositioned { x[0] = it.positionInRoot().x + it.size.width / 2f }
                .clickable(role = Role.Button) { onColorMenu(null, x[0]) }
                .semantics { contentDescription = "Mehr Farben" }
                .testTag("farbMenue"),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))))
            Box(Modifier.size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(12.dp))
            }
        }
    }
}

/** Größe 0–100 als schmaler Regler, dazu die drei festen Stufen (antippen = wählen, lange drücken = festlegen). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SizeControls(vm: SketchViewModel, withPresets: Boolean = true) {
    BarSlider("Größe", vm.currentPercent(), 0..100, 150.dp) { vm.setPercent(it) }
    if (!withPresets) return
    val size = vm.currentSize()
    vm.sizePresets().forEachIndexed { i, st ->
        val sel = abs(st - size) < 0.01f
        val bg by animateColorAsState(
            if (sel) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f), tween(ONE_UI_SHORT), label = "stufe",
        )
        Box(
            Modifier
                .size(width = 38.dp, height = 36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .combinedClickable(
                    role = Role.RadioButton,
                    onClick = { vm.quickSize(st) },
                    onLongClick = { vm.setPreset(i, vm.currentPercent()) },
                )
                .semantics { contentDescription = "Strichstärke ${i + 1}" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(width = 22.dp, height = listOf(2.5.dp, 3.5.dp, 4.8.dp)[i]).clip(RoundedCornerShape(50))
                    .background(if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Favorites(vm: SketchViewModel) {
    val c = vm.config
    val current = PenFavorite(c.penType, c.penColor, c.penSize)
    val fav = current in vm.favorites
    val star by animateColorAsState(if (fav) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant, tween(220), label = "stern")
    Box(
        Modifier.size(38.dp).clip(CircleShape)
            .clickable { if (fav) vm.removeFavorite(current) else vm.addFavorite() }
            .semantics { contentDescription = if (fav) "Aus Favoriten entfernen" else "Als Favorit speichern" },
        contentAlignment = Alignment.Center,
    ) { Glyph(22.dp) { starGlyph(star, filled = fav) } }
    // Favoriten als echte Stifte in ihrer Farbe (wie in Samsung Notes); der aktive steht höher
    vm.favorites.forEach { f ->
        val active = f == current
        val lift by animateDpAsState(if (active) 0.dp else 8.dp, tween(ONE_UI_MEDIUM, easing = OneUiEasing), label = "favHoehe")
        Box(
            Modifier.width(26.dp).height(46.dp).clip(RoundedCornerShape(8.dp))
                .combinedClickable(onClick = { vm.applyFavorite(f) }, onLongClick = { vm.removeFavorite(f) })
                .semantics { contentDescription = "Favorit ${f.pen.label}" },
            contentAlignment = Alignment.TopCenter,
        ) {
            PenIllustration(f.pen, Color(f.color), Color(f.color).copy(alpha = 0.85f).compositeOverWhite(), Modifier.offset(y = lift + 4.dp).width(13.dp).height(42.dp))
        }
    }
}

@Composable
private fun FillButton(vm: SketchViewModel, onFillMenu: (Float) -> Unit) {
    val x = remember { floatArrayOf(0f) }
    Row(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .onGloballyPositioned { x[0] = it.positionInRoot().x + it.size.width / 2f }
            .clickable { onFillMenu(x[0]) }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics { contentDescription = "Füllung" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val f = vm.config.shapeFill
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                .background(if (f == 0) Color.Transparent else Color(f))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(8.dp))
        Text(if (f == 0) "Keine Füllung" else "Füllung", fontSize = 14.sp)
        Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp))
    }
}

/** Lineal-Einstellungen: zwischen Lineal und Geodreieck wischen, Position sperren, ausblenden. */
@Composable
private fun RulerSettings(vm: SketchViewModel, onCenter: () -> Unit) {
    val c = vm.config
    val kinds = listOf(RulerKind.RULER, RulerKind.SET_SQUARE)
    val idx = kinds.indexOf(c.ruler).coerceAtLeast(0)
    Row(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(idx) {
                var dx = 0f
                detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                    if (dx < -40f && idx == 0) vm.setRuler(RulerKind.SET_SQUARE)
                    if (dx > 40f && idx == 1) vm.setRuler(RulerKind.RULER)
                }) { _, a -> dx += a }
            }
            .padding(3.dp)
            .testTag("linealWechsel"),
    ) {
        kinds.forEachIndexed { i, k ->
            val sel = i == idx
            val bg by animateColorAsState(
                if (sel) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0f), tween(ONE_UI_SHORT, easing = OneUiEasing), label = "linealArt",
            )
            Row(
                Modifier.clip(RoundedCornerShape(17.dp)).background(bg).clickable { vm.setRuler(k) }
                    .padding(horizontal = 14.dp, vertical = 6.dp).semantics { contentDescription = k.label },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(20.dp) { if (k == RulerKind.RULER) rulerGlyph(Color(0xFF2B2B2B)) else setSquareGlyph(Color(0xFF2B2B2B)) }
                Spacer(Modifier.width(6.dp))
                Text(k.label, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
    Text("← wischen →", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    BarDivider()
    Chip("Position sperren", c.rulerLocked) { vm.setRulerLocked(!c.rulerLocked) }
    TextAction("In die Mitte", onClick = onCenter)
    TextAction("Ausblenden", onClick = { vm.setRuler(RulerKind.NONE) })
}

@Composable
fun BarSlider(label: String, value: Int, range: IntRange, width: Dp, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(range)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier = Modifier.width(width).height(36.dp).semantics { contentDescription = label },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onSurface,
                activeTrackColor = MaterialTheme.colorScheme.onSurface,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        )
        Text("$value", fontSize = 13.sp, modifier = Modifier.width(30.dp))
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(
        if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant, tween(ONE_UI_SHORT), label = "chip",
    )
    Row(
        Modifier.clip(RoundedCornerShape(18.dp)).background(bg).clickable(role = Role.Switch, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp).semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(4.dp)) }
        Text(label, fontSize = 13.sp, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun TextAction(label: String, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(18.dp)).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp).semantics { contentDescription = label },
    ) {
        Text(
            label, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                danger -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun MiniSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(3.dp)) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            val bg by animateColorAsState(
                if (sel) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0f), tween(ONE_UI_SHORT, easing = OneUiEasing), label = "mini",
            )
            Box(
                Modifier.clip(RoundedCornerShape(17.dp)).background(bg).clickable(role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 6.dp).semantics { contentDescription = o },
            ) { Text(o, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal) }
        }
    }
}

@Composable
private fun BarChoice(label: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f), tween(ONE_UI_SHORT), label = "wahl",
    )
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Farbe mit Deckkraft auf Weiß (für Stiftschäfte in Favoritenfarbe). */
private fun Color.compositeOverWhite(): Color = Color(
    red = red * alpha + (1 - alpha), green = green * alpha + (1 - alpha), blue = blue * alpha + (1 - alpha), alpha = 1f,
)
