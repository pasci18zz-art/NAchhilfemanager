package de.nachhilfemanager.skizze.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown

/** Eckenradius der schwebenden Leisten. */
val GLASS_RADIUS: Dp = 26.dp

/**
 * Frosted-Glass-Pille: milchige, durchscheinende Tönung mit hellem Glanz oben und feinem Lichtrand. Die echte
 * Unschärfe der Seite dahinter zeichnet die Zeichenfläche selbst (siehe SketchView.glassRects).
 */
@Composable
fun GlassPill(modifier: Modifier = Modifier, lifted: Boolean = false, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(GLASS_RADIUS)
    val tint = if (dark) Color(0xFF1C1D22).copy(alpha = 0.66f) else Color.White.copy(alpha = 0.64f)
    val sheen = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (dark) 0.10f else 0.42f), Color.White.copy(alpha = 0f)),
    )
    val rim = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (dark) 0.28f else 0.95f), Color.White.copy(alpha = if (dark) 0.06f else 0.35f)),
    )
    Box(
        modifier
            .shadow(if (lifted) 22.dp else 10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.22f))
            .clip(shape)
            .background(tint)
            .background(sheen)
            .border(1.dp, rim, shape),
    ) { content() }
}

/**
 * Lange drücken und ziehen verschiebt (die Leiste). Kurzes Antippen geht wie gewohnt an die Knöpfe darin.
 */
fun Modifier.longPressDrag(onStart: () -> Unit, onDrag: (Offset) -> Unit, onEnd: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = down.position
        val moved = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val c = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                if (!c.pressed) return@withTimeoutOrNull true
                if ((c.position - start).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull true
            }
            @Suppress("UNREACHABLE_CODE")
            true
        }
        if (moved == null) {
            onStart()
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) { c.consume(); break }
                onDrag(c.positionChange())
                c.consume()
            }
            onEnd()
        }
    }
}
