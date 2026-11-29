package de.nachhilfemanager.skizze.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFFEC6232),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE2D6),
    onPrimaryContainer = Color(0xFF4A1500),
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
    primary = Color(0xFFFF8F62),
    onPrimary = Color(0xFF4A1500),
    primaryContainer = Color(0xFF6E2A10),
    onPrimaryContainer = Color(0xFFFFE2D6),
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
