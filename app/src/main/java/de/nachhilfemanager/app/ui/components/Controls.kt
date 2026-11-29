package de.nachhilfemanager.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.contentColor
import de.nachhilfemanager.app.ui.theme.readableOn
import de.nachhilfemanager.app.ui.theme.softFill

// ---------------------------------------------------------------------------------------------
// Buttons
// ---------------------------------------------------------------------------------------------

@Composable
fun AccentButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = AppTheme.accent,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val fg = color.contentColor()
    val c = if (enabled) color else color.copy(alpha = 0.4f)
    Row(
        modifier
            .springClick(enabled = enabled, onClick = onClick)
            .dropShadow(PillShape, Shadow(radius = 18.dp, color = c.copy(alpha = 0.35f), offset = DpOffset(0.dp, 8.dp)))
            .clip(PillShape)
            .background(Brush.linearGradient(listOf(lerp(c, Color.White, 0.12f), c, lerp(c, Color.Black, 0.08f))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f))), PillShape)
            .heightIn(min = if (compact) 42.dp else 52.dp)
            .padding(horizontal = if (compact) 16.dp else 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(if (compact) 18.dp else 21.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = AppTheme.type.label, color = fg, maxLines = 1)
    }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    contentColor: Color = AppTheme.colors.textPrimary,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    Row(
        modifier
            .springClick(enabled = enabled, onClick = onClick)
            .glass(PillShape, GlassKind.Chip)
            .heightIn(min = if (compact) 42.dp else 50.dp)
            .padding(horizontal = if (compact) 14.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val c = if (enabled) contentColor else contentColor.copy(alpha = 0.4f)
        if (icon != null) {
            Icon(icon, null, tint = c, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = AppTheme.type.label, color = c, maxLines = 1)
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    tint: Color = AppTheme.accent.readableOn(AppTheme.colors),
    kind: GlassKind = GlassKind.Chip,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(size)
            .springClick(enabled = enabled, pressedScale = 0.9f, onClick = onClick)
            .glass(CircleShape, kind),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(size * 0.44f))
    }
}

/** Großer, schwebender Aktionsknopf mit Farbverlauf und Leuchten. */
@Composable
fun AccentFab(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    color: Color = AppTheme.accent,
) {
    Box(
        modifier
            .size(size)
            .springClick(pressedScale = 0.88f, onClick = onClick)
            .dropShadow(CircleShape, Shadow(radius = 22.dp, color = color.copy(alpha = 0.45f), offset = DpOffset(0.dp, 10.dp)))
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.18f), color, lerp(color, Color.Black, 0.12f))))
            .border(1.2.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.05f))), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = color.contentColor(), modifier = Modifier.size(size * 0.46f))
    }
}

// ---------------------------------------------------------------------------------------------
// Segmentierte Auswahl (wie "Woche | Monat | Jahr")
// ---------------------------------------------------------------------------------------------

@Composable
fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
) {
    val colors = AppTheme.colors
    val haptics = rememberHaptics()
    BoxWithConstraints(
        modifier
            .height(height)
            .clip(PillShape)
            .background(colors.chipFill)
            .border(1.dp, colors.divider, PillShape)
            .padding(4.dp),
    ) {
        val segW = maxWidth / options.size
        val index = options.indexOf(selected).coerceAtLeast(0)
        val offset by animateDpAsState(segW * index, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "seg")
        Box(
            Modifier
                .offset(x = offset)
                .width(segW)
                .fillMaxHeight()
                .dropShadow(PillShape, Shadow(radius = 10.dp, color = colors.shadow, offset = DpOffset(0.dp, 3.dp)))
                .clip(PillShape)
                .background(colors.chipSelected),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEach { opt ->
                val isSel = opt == selected
                val c by animateColorAsState(if (isSel) colors.textPrimary else colors.textSecondary, label = "segc")
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(PillShape)
                        .springClick(pressedScale = 0.94f) {
                            if (!isSel) { haptics.segment(); onSelect(opt) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(opt), style = AppTheme.type.label, color = c, maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Chips, Kacheln, Avatare
// ---------------------------------------------------------------------------------------------

@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = AppTheme.accent,
    icon: ImageVector? = null,
    trailing: ImageVector? = null,
) {
    val colors = AppTheme.colors
    val bg by animateColorAsState(if (selected) color.softFill(colors, 1.6f) else colors.chipFill, label = "chipbg")
    val border by animateColorAsState(if (selected) color.copy(alpha = 0.65f) else colors.divider, label = "chipb")
    val fg = if (selected) color.readableOn(colors) else colors.textSecondary
    Row(
        modifier
            .springClick(pressedScale = 0.93f, onClick = onClick)
            .clip(PillShape)
            .background(bg)
            .border(1.dp, border, PillShape)
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) color.readableOn(colors) else color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(label, style = AppTheme.type.label, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            Icon(trailing, null, tint = fg, modifier = Modifier.size(16.dp))
        }
    }
}

/** Abgerundete Kachel mit getönter Fläche und farbigem Symbol (wie im Referenzdesign). */
@Composable
fun IconTile(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    solid: Boolean = false,
) {
    val colors = AppTheme.colors
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.34f))
            .background(
                if (solid) Brush.linearGradient(listOf(lerp(color, Color.White, 0.15f), color))
                else SolidColor(color.softFill(colors, 1.2f)),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, null,
            tint = if (solid) color.contentColor() else color.readableOn(colors),
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

@Composable
fun Avatar(name: String, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.25f), color)))
            .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials,
            color = color.contentColor(),
            style = AppTheme.type.labelSmall.copy(fontSize = (size.value * 0.36f).sp, fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
fun StatusBadge(status: LessonStatus, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val (label, color) = when (status) {
        LessonStatus.PLANNED -> "Geplant" to AppTheme.accent
        LessonStatus.DONE -> "Abgeschlossen" to colors.success
        LessonStatus.CANCELLED -> "Ausgefallen" to colors.danger
    }
    Text(
        label,
        style = AppTheme.type.labelSmall,
        color = color.readableOn(colors),
        modifier = modifier
            .clip(PillShape)
            .background(color.softFill(colors, 1.3f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = AppTheme.type.title, color = AppTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** Kleiner Textlink-Knopf, z. B. "Alle anzeigen". */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val c = AppTheme.accent.readableOn(AppTheme.colors)
    Row(
        modifier
            .clip(PillShape)
            .springClick(pressedScale = 0.92f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = AppTheme.type.label, color = c)
        if (icon != null) {
            Spacer(Modifier.width(4.dp))
            Icon(icon, null, tint = c, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Texteingabe
// ---------------------------------------------------------------------------------------------

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    textStyle: TextStyle = AppTheme.type.body,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    leading: ImageVector? = null,
) {
    val colors = AppTheme.colors
    Column(modifier) {
        if (label != null) {
            Text(label, style = AppTheme.type.labelSmall, color = colors.textSecondary, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else minLines,
            textStyle = textStyle.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(AppTheme.accent),
            keyboardOptions = KeyboardOptions(capitalization = capitalization),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(InnerShape)
                        .background(colors.chipFill)
                        .border(1.dp, colors.divider, InnerShape)
                        .padding(horizontal = 16.dp, vertical = if (singleLine) 14.dp else 16.dp),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                ) {
                    if (leading != null) {
                        Icon(leading, null, tint = colors.textTertiary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                    }
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text(placeholder, style = textStyle, color = colors.textTertiary)
                        inner()
                    }
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Leere Zustände
// ---------------------------------------------------------------------------------------------

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    color: Color = AppTheme.accent,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = AppTheme.colors
    Column(
        modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FloatingIllustration(icon, color)
        Spacer(Modifier.height(22.dp))
        Text(title, style = AppTheme.type.title, color = colors.textPrimary)
        Spacer(Modifier.height(8.dp))
        Text(
            message, style = AppTheme.type.body, color = colors.textSecondary,
            modifier = Modifier.widthIn(max = 420.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(22.dp))
            action()
        }
    }
}

/** Kleine schwebende Illustration aus Glasformen. */
@Composable
fun FloatingIllustration(icon: ImageVector, color: Color, modifier: Modifier = Modifier, size: Dp = 132.dp) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "float")
    val y by t.animateFloat(
        initialValue = -5f, targetValue = 5f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(2400, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "y",
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size * 0.42f)
                .offset(x = size * 0.30f, y = -size * 0.28f + (y * 0.6f).dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(color.copy(alpha = 0.55f), color.copy(alpha = 0.15f)))),
        )
        Box(
            Modifier
                .size(size * 0.26f)
                .offset(x = -size * 0.34f, y = size * 0.30f - (y * 0.8f).dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.30f)),
        )
        Box(
            Modifier
                .offset(y = y.dp)
                .size(size * 0.66f)
                .glass(RoundedCornerShape(size * 0.22f), GlassKind.Floating, tint = color),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = color.readableOn(AppTheme.colors), modifier = Modifier.size(size * 0.30f))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Kleine Helfer
// ---------------------------------------------------------------------------------------------

@Composable
fun CountUpText(value: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = value,
        transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith (fadeOut() + scaleOut(targetScale = 1.1f)) },
        label = "count",
        modifier = modifier,
    ) { v -> Text(v.toString(), style = style, color = color) }
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

val DefaultScreenPadding = PaddingValues(horizontal = 24.dp)
