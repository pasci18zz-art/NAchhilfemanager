package de.nachhilfemanager.app.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import de.nachhilfemanager.app.ui.theme.AppTheme
import kotlin.math.max
import kotlin.random.Random

/**
 * Atmosphärischer Hintergrund: sanfter Verlauf mit großen, weichen Farbflächen,
 * deren Farbe sich beim Kurswechsel weich an die Kursfarbe anpasst.
 * Im dunklen Modus kommt ein dezenter Sternenhimmel hinzu.
 * Bewusst statisch (keine Dauer-Animation), damit der Glas-Blur nicht ständig neu berechnet wird.
 */
@Composable
fun AppBackdrop(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val accent = AppTheme.accent
    val mix = if (colors.isDark) 0.38f else 0.30f
    val b0 by animateColorAsState(lerp(colors.blobs[0], accent, mix), tween(700), label = "b0")
    val b1 by animateColorAsState(lerp(colors.blobs[1], accent, mix * 0.5f), tween(900), label = "b1")
    val b2 by animateColorAsState(colors.blobs[2], tween(700), label = "b2")
    val b3 by animateColorAsState(lerp(colors.blobs[3], accent, mix * 0.6f), tween(800), label = "b3")
    val top by animateColorAsState(colors.bgTop, tween(500), label = "top")
    val bottom by animateColorAsState(colors.bgBottom, tween(500), label = "bottom")
    val stars = remember { List(70) { Triple(Random.nextFloat(), Random.nextFloat() * 0.75f, Random.nextFloat()) } }
    val dark = colors.isDark
    val glow = colors.bgGlow

    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(top, bottom)))
        val d = max(size.width, size.height)
        blob(b0, Offset(size.width * 0.05f, size.height * 0.02f), d * 0.55f, if (dark) 0.55f else 0.85f)
        blob(b1, Offset(size.width * 0.98f, size.height * 0.28f), d * 0.50f, if (dark) 0.40f else 0.75f)
        blob(b2, Offset(size.width * 0.75f, size.height * 0.95f), d * 0.55f, if (dark) 0.35f else 0.80f)
        blob(b3, Offset(size.width * 0.10f, size.height * 0.80f), d * 0.45f, if (dark) 0.45f else 0.70f)
        if (dark) {
            blob(glow, Offset(size.width * 1.0f, size.height * 1.0f), d * 0.6f, 0.65f)
            for ((x, y, s) in stars) {
                val r = 0.8f + s * 1.6f
                drawCircle(Color.White.copy(alpha = 0.25f + s * 0.5f), r, Offset(x * size.width, y * size.height))
            }
        } else {
            // weiches Licht oben
            blob(Color.White, Offset(size.width * 0.55f, -size.height * 0.05f), d * 0.45f, 0.6f)
        }
    }
}

private fun DrawScope.blob(color: Color, center: Offset, radius: Float, alpha: Float) {
    drawCircle(
        Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            0.55f to color.copy(alpha = alpha * 0.45f),
            1f to Color.Transparent,
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

// ---------------------------------------------------------------------------------------------
// Haptik
// ---------------------------------------------------------------------------------------------

val LocalHapticsEnabled = compositionLocalOf { true }

class Haptics(private val view: android.view.View, private val enabled: Boolean) {
    fun tick() { if (enabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    fun longPress() { if (enabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
    fun confirm() { if (enabled) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
    fun reject() { if (enabled) view.performHapticFeedback(HapticFeedbackConstants.REJECT) }
    fun segment() { if (enabled) view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK) }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    val enabled = LocalHapticsEnabled.current
    return remember(view, enabled) { Haptics(view, enabled) }
}

fun Modifier.combinedClickableCompat(
    interaction: MutableInteractionSource,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
): Modifier = combinedClickable(
    interactionSource = interaction,
    indication = null,
    enabled = enabled,
    onLongClick = onLongClick,
    onClick = onClick,
)
