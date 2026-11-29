package de.nachhilfemanager.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.app.data.settings.GlassLevel
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.LocalGlassLevel
import de.nachhilfemanager.app.ui.theme.LocalHazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Stärke/Charakter eines Glas-Elements. */
enum class GlassKind {
    /** Inhaltskarten – zarter Frost. */
    Card,
    /** Schwebende Bedienelemente (Navigation, Toolbars, FAB) – kräftiger Blur, stärkerer Glanz. */
    Floating,
    /** Kleine Elemente (Chips, Icon-Buttons). */
    Chip,
}

val CardShape = RoundedCornerShape(32.dp)
val CardShapeSmall = RoundedCornerShape(24.dp)
val InnerShape = RoundedCornerShape(20.dp)
val PillShape = RoundedCornerShape(percent = 50)

/**
 * Echtes "Frosted Glass": Hintergrundunschärfe (RenderEffect via Haze), getönte Füllung,
 * Lichtkante (Verlaufsrand), Glanzreflex und weicher Schatten.
 */
fun Modifier.glass(
    shape: Shape = CardShape,
    kind: GlassKind = GlassKind.Card,
    tint: Color = Color.Unspecified,
    shadow: Boolean = true,
    strong: Boolean = false,
): Modifier = composed {
    val colors = AppTheme.colors
    val haze = LocalHazeState.current
    val level = LocalGlassLevel.current
    val useBlur = haze != null && (level == GlassLevel.FULL || kind == GlassKind.Floating)

    val baseFill = if (strong) colors.glassFillStrong else colors.glassFill
    val fill = if (tint.isSpecified()) tint.copy(alpha = if (colors.isDark) 0.22f else 0.16f).compositeOver(baseFill) else baseFill
    val blurRadius: Dp = when (kind) {
        GlassKind.Card -> 26.dp
        GlassKind.Floating -> 34.dp
        GlassKind.Chip -> 18.dp
    }
    val shadowRadius = when (kind) {
        GlassKind.Card -> 30.dp
        GlassKind.Floating -> 36.dp
        GlassKind.Chip -> 14.dp
    }
    val shadowOffset = when (kind) {
        GlassKind.Card -> 12.dp
        GlassKind.Floating -> 14.dp
        GlassKind.Chip -> 4.dp
    }

    var m: Modifier = this
    if (shadow) {
        m = m.dropShadow(
            shape,
            Shadow(radius = shadowRadius, color = colors.shadow, offset = DpOffset(0.dp, shadowOffset)),
        )
    }
    m = m.clip(shape)
    m = if (useBlur) {
        m.hazeEffect(
            state = haze,
            style = HazeStyle(
                backgroundColor = colors.bgTop,
                tints = listOf(HazeTint(fill)),
                blurRadius = blurRadius,
                noiseFactor = if (colors.isDark) 0.06f else 0.10f,
            ),
        )
    } else {
        // Reduzierte Effekte: kein Blur, dafür deckendere Füllung für gute Lesbarkeit.
        val solid = fill.copy(alpha = (fill.alpha + 0.32f).coerceAtMost(0.94f)).compositeOver(colors.bgTop.copy(alpha = 0.6f))
        m.background(solid)
    }
    val highlight = colors.glassHighlight
    m = m.drawBehind {
        // Glanzreflex oben links (Licht fällt auf die Glasfläche)
        drawRect(
            Brush.radialGradient(
                colors = listOf(highlight, Color.Transparent),
                center = Offset(size.width * 0.12f, -size.height * 0.15f),
                radius = maxOf(size.width, size.height) * 0.75f,
            ),
        )
        // sanfter vertikaler Schimmer
        drawRect(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (colors.isDark) 0.05f else 0.18f),
                0.45f to Color.Transparent,
            ),
        )
    }
    m.border(
        width = if (kind == GlassKind.Floating) 1.2.dp else 1.dp,
        brush = Brush.linearGradient(
            colors = listOf(colors.glassBorderTop, colors.glassBorderBottom, colors.glassBorderTop.copy(alpha = colors.glassBorderTop.alpha * 0.4f)),
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape = shape,
    )
}

private fun Color.isSpecified() = this != Color.Unspecified

/** Federnde Skalierung beim Drücken – kleine, hochwertige Rückmeldung. */
fun Modifier.pressScale(interaction: MutableInteractionSource, pressedScale: Float = 0.965f): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Klickbar mit Feder-Skalierung und ohne Material-Ripple (passend zur Glas-Optik). */
fun Modifier.springClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    pressScale(interaction, pressedScale).then(
        if (onLongClick != null) {
            Modifier.combinedClickableCompat(interaction, enabled, onClick, {
                haptics.longPress()
                onLongClick()
            })
        } else {
            Modifier.clickable(interaction, indication = null, enabled = enabled) {
                haptics.tick()
                onClick()
            }
        },
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    tint: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(24.dp),
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    strong: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = if (onClick != null) modifier.springClick(pressedScale = 0.985f, onLongClick = onLongClick, onClick = onClick) else modifier
    Column(
        base
            .glass(shape = shape, kind = GlassKind.Card, tint = tint, strong = strong)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun GlassBox(
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    kind: GlassKind = GlassKind.Card,
    tint: Color = Color.Unspecified,
    strong: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(shape = shape, kind = kind, tint = tint, strong = strong), content = content)
}

val CircleGlassShape = CircleShape
