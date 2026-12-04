package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.skizze.SketchViewModel
import de.nachhilfemanager.skizze.model.PenType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Außenradius des runden Stift-Menüs. */
val PEN_MENU_RADIUS: Dp = 172.dp
private val INNER_RING = 80.dp
private val OUTER_RING = 136.dp
private val DIVIDER = 108.dp

/**
 * Rundes Stift-Menü an der Stiftspitze (Stifttaste beim Schweben).
 *
 * - Mitte: aktueller Stift in seiner Farbe, antippen öffnet die Stift-Einstellungen.
 * - Innerer Ring: Werkzeuge, Rückgängig und Wiederholen.
 * - Äußerer Ring: oben die fünf Stiftarten (Spitze nach außen), rechts die vier Farben und „Mehr Farben“,
 *   unten links die drei Stärken.
 *
 * Beim Öffnen wächst die Scheibe federnd auf, die Knöpfe fliegen nacheinander aus der Mitte heraus;
 * Antippen drückt den Knopf sichtbar ein und gibt eine kurze Vibration.
 *
 * @param center Mittelpunkt in px relativ zum Elternlayout (bereits so verschoben, dass alles sichtbar ist).
 */
@Composable
fun RadialPenMenu(
    vm: SketchViewModel,
    visible: Boolean,
    center: Offset,
    onClose: () -> Unit,
    onPenSettings: () -> Unit,
    onMoreColors: () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) progress.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 320f))
        else progress.animateTo(0f, tween(170, easing = OneUiEasing))
    }
    if (!visible && progress.value <= 0.001f) return

    val c = vm.config
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val r = with(density) { PEN_MENU_RADIUS.toPx() }
    val p = progress.value
    fun tap(action: () -> Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        action()
    }

    Box(
        Modifier
            .offset { IntOffset((center.x - r).roundToInt(), (center.y - r).roundToInt()) }
            .size(PEN_MENU_RADIUS * 2)
            .testTag("stiftPopup"),
    ) {
        // Scheibe: wächst federnd aus der Stiftspitze, leicht gedreht → dreht sich in Position
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = p.coerceAtLeast(0f)
                    scaleX = 0.35f + 0.65f * s; scaleY = scaleX
                    alpha = p.coerceIn(0f, 1f)
                    rotationZ = (1f - s) * -24f
                }
                .shadow(18.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
        ) {
            val ring = MaterialTheme.colorScheme.outlineVariant
            val inner = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            Canvas(Modifier.fillMaxSize()) {
                val m = Offset(size.width / 2, size.height / 2)
                drawCircle(inner, DIVIDER.toPx(), m)
                drawCircle(ring, DIVIDER.toPx(), m, style = Stroke(1.dp.toPx()))
                // Weiche Bögen hinter den Gruppen des äußeren Rings: Stifte, Farben, Stärken
                val rr = OUTER_RING.toPx()
                val tl = Offset(m.x - rr, m.y - rr)
                val sz = androidx.compose.ui.geometry.Size(rr * 2, rr * 2)
                val band = Stroke(46.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                listOf(-141f to 102f, -24f to 102f, 116f to 52f).forEach { (start, sweep) ->
                    drawArc(inner, start, sweep, false, tl, sz, style = band)
                }
            }
        }

        // Knöpfe: fliegen gestaffelt aus der Mitte
        var order = 0
        @Composable
        fun Item(
            angleDeg: Float, radius: Dp, size: Dp, label: String, selected: Boolean, enabled: Boolean = true, filled: Boolean = false,
            onClick: () -> Unit, content: @Composable () -> Unit,
        ) {
            val i = order++
            // Gestaffelt: jeder Knopf startet etwas später, endet aber genau auf seinem Platz (Feder schwingt leicht über)
            val delay = i * 0.03f
            val local = ((p - delay) / (1f - delay)).coerceAtLeast(0f)
            val rr = with(density) { radius.toPx() } * local.coerceAtMost(1.04f)
            val a = Math.toRadians(angleDeg.toDouble())
            val half = with(density) { size.toPx() } / 2f
            val x = r + rr * cos(a).toFloat() - half
            val y = r + rr * sin(a).toFloat() - half
            val src = remember { MutableInteractionSource() }
            val pressed by src.collectIsPressedAsState()
            val press by animateFloatAsState(if (pressed) 0.84f else 1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "druck")
            val idle = if (filled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
            val bg by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f).compositeOver(MaterialTheme.colorScheme.surface) else idle,
                tween(ONE_UI_SHORT, easing = OneUiEasing), label = "auswahl",
            )
            val ringColor by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                tween(ONE_UI_SHORT, easing = OneUiEasing), label = "ring",
            )
            Box(
                Modifier
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .size(size)
                    .graphicsLayer {
                        val s = local.coerceAtMost(1.12f) * press
                        scaleX = s; scaleY = s
                        alpha = local.coerceIn(0f, 1f) * (if (enabled) 1f else 0.4f)
                    }
                    .clip(CircleShape)
                    .background(bg)
                    .border(1.5.dp, ringColor, CircleShape)
                    .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button) { tap(onClick) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) { content() }
        }

        val ic = MaterialTheme.colorScheme.onSurface
        val muted = MaterialTheme.colorScheme.onSurfaceVariant

        // --- Innerer Ring: Werkzeuge, Rückgängig, Wiederholen (8 Plätze, oben beginnend) ---
        fun innerAngle(k: Int) = -90f + k * 45f
        Item(innerAngle(0), INNER_RING, 46.dp, filled = true, label = "Stift", selected = c.tool == Tool.PEN, onClick = { vm.selectTool(Tool.PEN); onClose() }) { Glyph(26.dp) { penGlyph(Color(c.penColor), ic) } }
        Item(innerAngle(1), INNER_RING, 46.dp, filled = true, label = "Textmarker", selected = c.tool == Tool.HIGHLIGHTER, onClick = { vm.selectTool(Tool.HIGHLIGHTER); onClose() }) { Glyph(26.dp) { highlighterGlyph(Color(c.highlighterColor), ic) } }
        Item(innerAngle(2), INNER_RING, 46.dp, filled = true, label = "Radierer", selected = c.tool == Tool.ERASER, onClick = { vm.selectTool(Tool.ERASER); onClose() }) { Glyph(26.dp) { eraserGlyph(ic) } }
        Item(innerAngle(3), INNER_RING, 46.dp, filled = true, label = "Auswahl", selected = c.tool == Tool.SELECT, onClick = { vm.selectTool(Tool.SELECT); onClose() }) { Glyph(26.dp) { selectGlyph(ic) } }
        Item(innerAngle(4), INNER_RING, 46.dp, filled = true, label = "Formen", selected = c.tool == Tool.SHAPES, onClick = { vm.selectTool(Tool.SHAPES); onClose() }) { Glyph(26.dp) { shapesGlyph(Color(c.shapeColor), ic) } }
        Item(innerAngle(5), INNER_RING, 46.dp, filled = true, label = "Laserpointer", selected = c.tool == Tool.LASER, onClick = { vm.selectTool(Tool.LASER); onClose() }) { Glyph(26.dp) { laserGlyph(Color(c.laserColor), ic) } }
        Item(innerAngle(6), INNER_RING, 46.dp, filled = true, label = "Rückgängig", selected = false, enabled = vm.canUndo, onClick = { vm.undo() }) { Glyph(24.dp) { undoGlyph(ic) } }
        Item(innerAngle(7), INNER_RING, 46.dp, filled = true, label = "Wiederholen", selected = false, enabled = vm.canRedo, onClick = { vm.redo() }) { Glyph(24.dp) { redoGlyph(ic) } }

        // --- Äußerer Ring oben: Stiftarten, Spitze zeigt nach außen ---
        val body = Color(0xFF5E6168)
        val pens = listOf(PenType.FUELLER, PenType.STIFT, PenType.BLEISTIFT, PenType.KALLIGRAFIE, PenType.PINSEL)
        pens.forEachIndexed { k, pen ->
            val angle = -135f + k * 22.5f
            val sel = c.tool == Tool.PEN && c.penType == pen
            Item(angle, OUTER_RING, 46.dp, "Stift ${pen.label}", sel, onClick = { vm.selectPenType(pen); onClose() }) {
                PenIllustration(
                    pen, Color(if (sel) c.penColor else 0xFF2B2B2B.toInt()), body,
                    Modifier.graphicsLayer { rotationZ = angle + 90f }.width(13.dp).height(36.dp),
                )
            }
        }

        // --- Äußerer Ring rechts: vier feste Farben + Mehr Farben ---
        val current = when (c.tool) {
            Tool.HIGHLIGHTER -> c.highlighterColor
            Tool.SHAPES -> c.shapeColor
            Tool.LASER -> c.laserColor
            else -> c.penColor
        }
        val colorTool = c.tool != Tool.ERASER && c.tool != Tool.SELECT
        vm.slots().forEachIndexed { k, col ->
            val sel = colorTool && (col and 0xFFFFFF) == (current and 0xFFFFFF)
            Item(-18f + k * 22.5f, OUTER_RING, 42.dp, "Farbe", sel, onClick = { vm.quickColor(col) }) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(col)).border(0.7.dp, Color.Black.copy(alpha = 0.14f), CircleShape))
            }
        }
        Item(-18f + 4 * 22.5f, OUTER_RING, 42.dp, "Mehr Farben", false, onClick = onMoreColors) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(
                    Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)),
                ),
            )
        }

        // --- Äußerer Ring links unten: drei Stärken ---
        val size = vm.currentSize()
        vm.sizePresets().forEachIndexed { k, st ->
            val sel = colorTool && abs(st - size) < 0.01f
            Item(118f + k * 24f, OUTER_RING, 42.dp, "Stärke ${k + 1}", sel, onClick = { vm.quickSize(st) }) {
                val dot = listOf(7.dp, 12.dp, 18.dp)[k]
                Box(Modifier.size(dot).clip(CircleShape).background(if (sel) Color(current or 0xFF000000.toInt()) else muted))
            }
        }

        // --- Mitte: aktueller Stift, öffnet die Stift-Einstellungen ---
        Item(0f, 0.dp, 58.dp, "Stift-Einstellungen", true, onClick = onPenSettings) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(22.dp)) { gearDot(Color(current or 0xFF000000.toInt()), ic) }
            }
        }
    }
}

/** Mitte des Menüs: Farbtupfer des aktuellen Stifts mit feinem Zahnrad-Kranz (= Einstellungen). */
private fun DrawScope.gearDot(color: Color, ring: Color) {
    val m = Offset(size.width / 2, size.height / 2)
    val rOut = size.minDimension / 2
    for (k in 0 until 8) {
        val a = k * Math.PI / 4
        val p0 = Offset(m.x + (rOut * 0.78f) * cos(a).toFloat(), m.y + (rOut * 0.78f) * sin(a).toFloat())
        val p1 = Offset(m.x + rOut * cos(a).toFloat(), m.y + rOut * sin(a).toFloat())
        drawLine(ring, p0, p1, strokeWidth = rOut * 0.2f)
    }
    drawCircle(ring, rOut * 0.78f, m, style = Stroke(rOut * 0.14f))
    drawCircle(color, rOut * 0.5f, m)
}

/**
 * Einfaches Stift-Pop-up an der Stiftspitze (Stifttaste beim Schweben), wie in Samsung Notes: eine kleine Glas-Pille
 * mit den Favoriten-Stiften, den vier wichtigsten Werkzeugen und den vier Farben. Antippen wählt und schließt.
 */
@Composable
fun PenQuickMenu(vm: SketchViewModel, onClose: () -> Unit) {
    val c = vm.config
    val ic = MaterialTheme.colorScheme.onSurface
    val haptic = LocalHapticFeedback.current
    fun pick(a: () -> Unit) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); a(); onClose() }
    GlassPill(Modifier.testTag("stiftPopup")) {
        androidx.compose.foundation.layout.Row(
            Modifier.padding(horizontal = 10.dp).height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
        ) {
            // Favoriten als Stifte; ohne Favoriten die drei Grundstifte
            val pens = vm.favorites.take(5).ifEmpty {
                listOf(PenType.STIFT, PenType.FUELLER, PenType.BLEISTIFT).map { de.nachhilfemanager.skizze.PenFavorite(it, c.penColor, c.penSize) }
            }
            pens.forEach { f ->
                val active = c.tool == Tool.PEN && c.penType == f.pen && (vm.favorites.isEmpty() || (c.penColor == f.color && c.penSize == f.size))
                Box(
                    Modifier.width(30.dp).height(50.dp).clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { pick { if (vm.favorites.isEmpty()) vm.selectPenType(f.pen) else vm.applyFavorite(f) } }
                        .semantics { contentDescription = "Stift ${f.pen.label}" },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    PenIllustration(
                        f.pen, Color(f.color), Color(0xFF5E6168),
                        Modifier.offset(y = if (active) 2.dp else 9.dp).width(13.dp).height(42.dp),
                    )
                }
            }
            Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outlineVariant))
            QuickIcon("Stift", c.tool == Tool.PEN, { pick { vm.selectTool(Tool.PEN) } }) { penGlyph(Color(c.penColor), ic) }
            QuickIcon("Textmarker", c.tool == Tool.HIGHLIGHTER, { pick { vm.selectTool(Tool.HIGHLIGHTER) } }) { highlighterGlyph(Color(c.highlighterColor), ic) }
            QuickIcon("Radierer", c.tool == Tool.ERASER, { pick { vm.selectTool(Tool.ERASER) } }) { eraserGlyph(ic) }
            QuickIcon("Auswahl", c.tool == Tool.SELECT, { pick { vm.selectTool(Tool.SELECT) } }) { selectGlyph(ic) }
            QuickIcon("Rückgängig", false, { vm.undo() }, enabled = vm.canUndo) { undoGlyph(ic) }
            Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outlineVariant))
            val current = when (c.tool) { Tool.HIGHLIGHTER -> c.highlighterColor; Tool.SHAPES -> c.shapeColor; else -> c.penColor }
            vm.slots().forEach { col ->
                val sel = (col and 0xFFFFFF) == (current and 0xFFFFFF)
                Box(
                    Modifier.size(34.dp).clip(CircleShape).clickable(role = Role.RadioButton) { pick { vm.quickColor(col) } }
                        .semantics { contentDescription = "Farbe" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (sel) Box(Modifier.size(30.dp).border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), CircleShape))
                    Box(Modifier.size(22.dp).clip(CircleShape).background(Color(col)).border(0.6.dp, Color.Black.copy(alpha = 0.12f), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun QuickIcon(label: String, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true, glyph: DrawScope.() -> Unit) {
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f), tween(ONE_UI_SHORT), label = "quick",
    )
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(bg).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Glyph(24.dp, glyph) }
}
