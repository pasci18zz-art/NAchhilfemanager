package de.nachhilfemanager.skizze.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFFD9443F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD5),
    onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFF5B5F72),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B1F),
    onSurfaceVariant = Color(0xFF5A5D6B),
    surfaceVariant = Color(0xFFEEF0F5),
    surfaceContainerHigh = Color(0xFFF4F5F9),
    outline = Color(0xFFC6C8D2),
    outlineVariant = Color(0xFFE3E5EC),
    background = Color(0xFFE9ECF2),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF8A80),
    onPrimary = Color(0xFF5F1412),
    primaryContainer = Color(0xFF7D2A26),
    onPrimaryContainer = Color(0xFFFFDAD5),
    secondary = Color(0xFFC3C6D8),
    surface = Color(0xFF23252D),
    onSurface = Color(0xFFE4E4EA),
    onSurfaceVariant = Color(0xFFB4B7C4),
    surfaceVariant = Color(0xFF2E313A),
    surfaceContainerHigh = Color(0xFF2B2D35),
    outline = Color(0xFF5B5E6A),
    outlineVariant = Color(0xFF3B3E48),
    background = Color(0xFF15171D),
)

@Composable
fun SkizzeTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}

/** Eigene Symbole, die es in den Material-Icons nicht gibt. */
object SkizzeIcons {
    val Line: ImageVector by lazy {
        ImageVector.Builder("Linie", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(5f, 19f); lineTo(19f, 5f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(5f, 16.6f); arcToRelative(2.4f, 2.4f, 0f, true, true, 0f, 4.8f); arcToRelative(2.4f, 2.4f, 0f, true, true, 0f, -4.8f); close()
                moveTo(19f, 2.6f); arcToRelative(2.4f, 2.4f, 0f, true, true, 0f, 4.8f); arcToRelative(2.4f, 2.4f, 0f, true, true, 0f, -4.8f); close()
            }
        }.build()
    }

    val Eraser: ImageVector by lazy {
        ImageVector.Builder("Radierer", 24.dp, 24.dp, 24f, 24f).apply {
            // Radiergummi (schräg), vordere Hälfte gefüllt
            path(
                stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
                strokeLineJoin = StrokeJoin.Round, strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(14.2f, 3.8f); lineTo(20.2f, 9.8f); lineTo(11f, 19f); lineTo(7.4f, 19f); lineTo(4f, 15.6f); lineTo(4f, 14f); close()
                moveTo(12f, 20f); lineTo(20f, 20f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(8.6f, 9.4f); lineTo(14.6f, 15.4f); lineTo(11f, 19f); lineTo(7.4f, 19f); lineTo(4f, 15.6f); lineTo(4f, 14f); close()
            }
        }.build()
    }

    val Pen: ImageVector by lazy {
        ImageVector.Builder("Stift", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16.9f, 3.1f); curveTo(17.7f, 2.3f, 19f, 2.3f, 19.8f, 3.1f); lineTo(20.9f, 4.2f)
                curveTo(21.7f, 5f, 21.7f, 6.3f, 20.9f, 7.1f); lineTo(9.4f, 18.6f); lineTo(4.2f, 20.4f)
                curveTo(3.8f, 20.5f, 3.5f, 20.2f, 3.6f, 19.8f); lineTo(5.4f, 14.6f); close()
            }
        }.build()
    }
}
