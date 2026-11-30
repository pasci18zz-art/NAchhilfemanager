package de.nachhilfemanager.skizze.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF3E7BFA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FF),
    onPrimaryContainer = Color(0xFF0B2A66),
    secondary = Color(0xFF5B5F72),
    surface = Color(0xFFFCFCFC),
    onSurface = Color(0xFF1E1E1E),
    onSurfaceVariant = Color(0xFF6B6B6B),
    surfaceVariant = Color(0xFFEBEBEB),
    surfaceContainerHigh = Color(0xFFF4F4F4),
    outline = Color(0xFFC9C9C9),
    outlineVariant = Color(0xFFE2E2E2),
    background = Color(0xFFEDEDED),
    error = Color(0xFFD93025),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FA7FF),
    onPrimary = Color(0xFF0B2A66),
    primaryContainer = Color(0xFF213A6E),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFFC3C6D8),
    surface = Color(0xFF1F1F1F),
    onSurface = Color(0xFFEDEDED),
    onSurfaceVariant = Color(0xFFAAAAAA),
    surfaceVariant = Color(0xFF333333),
    surfaceContainerHigh = Color(0xFF2A2A2A),
    outline = Color(0xFF5A5A5A),
    outlineVariant = Color(0xFF3A3A3A),
    background = Color(0xFF121212),
    error = Color(0xFFFF6B5E),
)

@Composable
fun SkizzeTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}

/**
 * Bewegungskurve im One-UI-Stil: schnell anlaufen, dann sanft auslaufen (Samsungs Bewegungsrichtlinien:
 * „beschleunigt schnell und bremst allmählich“, 100–500 ms).
 */
val OneUiEasing = androidx.compose.animation.core.CubicBezierEasing(0.33f, 0f, 0.1f, 1f)

/** Kurze Dauer für Pop-ups und Auswahlwechsel. */
const val ONE_UI_SHORT = 220
const val ONE_UI_MEDIUM = 320
