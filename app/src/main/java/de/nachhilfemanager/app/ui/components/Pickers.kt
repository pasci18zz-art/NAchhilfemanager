package de.nachhilfemanager.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.app.ui.theme.AppPalette
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.IconOption
import de.nachhilfemanager.app.ui.theme.contentColor
import de.nachhilfemanager.app.ui.theme.readableOn

@Composable
fun ColorPicker(selected: Color, onSelect: (Color) -> Unit, modifier: Modifier = Modifier) {
    val inPalette = AppPalette.colors.any { it.toArgb() == selected.toArgb() }
    var custom by remember { mutableStateOf(!inPalette) }
    Column(modifier) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppPalette.colors.forEach { c ->
                ColorDot(c, selected.toArgb() == c.toArgb()) { custom = false; onSelect(c) }
            }
            // Eigene Farbe
            val customSel = custom || !inPalette
            Box(
                Modifier
                    .size(44.dp)
                    .springClick(pressedScale = 0.85f) { custom = !custom }
                    .clip(CircleShape)
                    .background(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                    .border(if (customSel) 3.dp else 1.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Colorize, "Eigene Farbe", tint = Color.White, modifier = Modifier.size(20.dp)) }
        }
        AnimatedVisibility(custom, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 16.dp)) {
                HueSlider(selected, onSelect)
            }
        }
    }
}

@Composable
private fun ColorDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    val s by animateFloatAsState(if (selected) 1.12f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "dot")
    Box(
        Modifier
            .size(44.dp)
            .scale(s)
            .springClick(pressedScale = 0.85f, onClick = onClick)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.85f), color)))
            .border(if (selected) 3.dp else 1.dp, Color.White.copy(alpha = if (selected) 0.95f else 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = color.contentColor(), modifier = Modifier.size(22.dp))
    }
}

/** Farbton-Regler für freie Farbwahl. */
@Composable
fun HueSlider(selected: Color, onSelect: (Color) -> Unit) {
    val hsv = remember(selected) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(selected.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var tone by remember { mutableFloatStateOf(0.5f) }
    fun emit() {
        val sat = 0.45f + 0.4f * (1f - tone * 0.3f)
        val v = 0.98f - tone * 0.35f
        onSelect(Color.hsv(hue, sat.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))
    }
    val hues = remember { (0..12).map { Color.hsv(it * 30f % 360f, 0.7f, 0.92f) } }
    Column {
        SliderTrack(
            brush = Brush.horizontalGradient(hues),
            fraction = hue / 360f,
            onFraction = { hue = it * 359.9f; emit() },
        )
        Spacer(Modifier.height(14.dp))
        SliderTrack(
            brush = Brush.horizontalGradient(listOf(Color.hsv(hue, 0.45f, 0.98f), Color.hsv(hue, 0.8f, 0.63f))),
            fraction = tone,
            onFraction = { tone = it; emit() },
        )
    }
}

@Composable
private fun SliderTrack(brush: Brush, fraction: Float, onFraction: (Float) -> Unit) {
    val colors = AppTheme.colors
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { onFraction((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ -> onFraction((change.position.x / size.width).coerceIn(0f, 1f)) }
            },
    ) {
        val h = size.height * 0.55f
        val top = (size.height - h) / 2
        drawRoundRect(brush, topLeft = Offset(0f, top), size = androidx.compose.ui.geometry.Size(size.width, h), cornerRadius = CornerRadius(h / 2))
        val x = fraction.coerceIn(0f, 1f) * size.width
        drawCircle(Color.White, radius = size.height / 2.2f, center = Offset(x.coerceIn(size.height / 2, size.width - size.height / 2), size.height / 2))
        drawCircle(colors.shadow.copy(alpha = 0.3f), radius = size.height / 2.2f, center = Offset(x.coerceIn(size.height / 2, size.width - size.height / 2), size.height / 2), style = Stroke(1.5f))
    }
}

@Composable
fun IconPicker(
    options: List<IconOption>,
    selectedKey: String,
    color: Color,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEach { opt ->
            val sel = opt.key == selectedKey
            val s by animateFloatAsState(if (sel) 1.08f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "ic")
            Box(
                Modifier
                    .size(54.dp)
                    .scale(s)
                    .springClick(pressedScale = 0.88f) { onSelect(opt.key) }
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (sel) Brush.linearGradient(listOf(color.copy(alpha = 0.85f), color)) else Brush.linearGradient(listOf(colors.chipFill, colors.chipFill)))
                    .border(1.dp, if (sel) Color.White.copy(alpha = 0.6f) else colors.divider, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(opt.vector, opt.label, tint = if (sel) color.contentColor() else color.readableOn(colors), modifier = Modifier.size(26.dp))
            }
        }
    }
}
