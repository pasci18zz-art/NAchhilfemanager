package de.nachhilfemanager.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import de.nachhilfemanager.app.R
import de.nachhilfemanager.app.data.settings.GlassLevel
import de.nachhilfemanager.app.data.settings.ThemeMode
import dev.chrisbanes.haze.HazeState

@Immutable
data class AppColors(
    val isDark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val bgGlow: Color,
    val blobs: List<Color>,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val glassHighlight: Color,
    val chipFill: Color,
    val chipSelected: Color,
    val divider: Color,
    val shadow: Color,
    val defaultAccent: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val paper: Color,
)

val LightAppColors = AppColors(
    isDark = false,
    bgTop = Color(0xFFE6F3EB),
    bgBottom = Color(0xFFF3F6EA),
    bgGlow = Color(0xFFFFFFFF),
    blobs = listOf(Color(0xFF9FE2C0), Color(0xFFBCD8F6), Color(0xFFEFF3B5), Color(0xFFD9D0F6)),
    textPrimary = Color(0xFF0F1E18),
    textSecondary = Color(0xFF475A52),
    textTertiary = Color(0xFF7B8A84),
    glassFill = Color.White.copy(alpha = 0.50f),
    glassFillStrong = Color.White.copy(alpha = 0.80f),
    glassBorderTop = Color.White.copy(alpha = 0.95f),
    glassBorderBottom = Color.White.copy(alpha = 0.30f),
    glassHighlight = Color.White.copy(alpha = 0.55f),
    chipFill = Color.White.copy(alpha = 0.55f),
    chipSelected = Color.White,
    divider = Color(0xFF0F1E18).copy(alpha = 0.07f),
    shadow = Color(0xFF1E3B2E).copy(alpha = 0.10f),
    defaultAccent = Color(0xFF1E7A52),
    danger = Color(0xFFD93D42),
    success = Color(0xFF1E9E63),
    warning = Color(0xFFDB8A12),
    paper = Color(0xFFF7F8F6),
)

val DarkAppColors = AppColors(
    isDark = true,
    bgTop = Color(0xFF16214F),
    bgBottom = Color(0xFF261A2C),
    bgGlow = Color(0xFF5A2F1F),
    blobs = listOf(Color(0xFF3446C9), Color(0xFF6B3FB0), Color(0xFFB0592B), Color(0xFF2A7FA8)),
    textPrimary = Color(0xFFF2F3FA),
    textSecondary = Color(0xFFB9BDD9),
    textTertiary = Color(0xFF8A8FB2),
    glassFill = Color(0xFF1A2042).copy(alpha = 0.42f),
    glassFillStrong = Color(0xFF1B2144).copy(alpha = 0.86f),
    glassBorderTop = Color.White.copy(alpha = 0.22f),
    glassBorderBottom = Color.White.copy(alpha = 0.05f),
    glassHighlight = Color.White.copy(alpha = 0.10f),
    chipFill = Color.White.copy(alpha = 0.08f),
    chipSelected = Color.White.copy(alpha = 0.20f),
    divider = Color.White.copy(alpha = 0.08f),
    shadow = Color.Black.copy(alpha = 0.32f),
    defaultAccent = Color(0xFF8E95FF),
    danger = Color(0xFFFF6B6F),
    success = Color(0xFF4FD394),
    warning = Color(0xFFFFB547),
    paper = Color(0xFF2A2D36),
)

val Jakarta = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
    Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
)

@Immutable
data class AppType(
    val display: TextStyle,
    val headline: TextStyle,
    val title: TextStyle,
    val titleSmall: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val labelSmall: TextStyle,
    val number: TextStyle,
)

val DefaultAppType = AppType(
    display = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-1.2).sp, lineBreak = LineBreak.Heading, hyphens = Hyphens.Auto),
    headline = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp, lineBreak = LineBreak.Heading, hyphens = Hyphens.Auto),
    title = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.2).sp),
    titleSmall = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 23.sp),
    body = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    bodySmall = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    label = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    number = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1).sp),
)

/** Kompaktere Überschriften für schmale Bildschirme (Smartphone). */
val CompactAppType = DefaultAppType.copy(
    display = DefaultAppType.display.copy(fontSize = 31.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp),
    headline = DefaultAppType.headline.copy(fontSize = 24.sp, lineHeight = 30.sp),
    number = DefaultAppType.number.copy(fontSize = 28.sp, lineHeight = 32.sp),
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }
val LocalAppType = staticCompositionLocalOf { DefaultAppType }
/** Aktuelle Akzentfarbe (Farbe des ausgewählten Kurses, animiert). */
val LocalAccent = compositionLocalOf { LightAppColors.defaultAccent }
/** Gemeinsamer Haze-Zustand für echte Hintergrundunschärfe. */
val LocalHazeState = compositionLocalOf<HazeState?> { null }
val LocalGlassLevel = compositionLocalOf { GlassLevel.FULL }

object AppTheme {
    val colors: AppColors @Composable get() = LocalAppColors.current
    val type: AppType @Composable get() = LocalAppType.current
    val accent: Color @Composable get() = LocalAccent.current
}

/** Lesbare Variante einer (Fach-/Kurs-)Farbe als Textfarbe auf dem jeweiligen Hintergrund. */
fun Color.readableOn(colors: AppColors): Color =
    if (colors.isDark) lerp(this, Color.White, 0.30f) else lerp(this, Color.Black, if (luminance() > 0.5f) 0.45f else 0.12f)

/** Sanfter, transparenter Hintergrund einer Farbe (z. B. für Icon-Kacheln). */
fun Color.softFill(colors: AppColors, strength: Float = 1f): Color =
    copy(alpha = (if (colors.isDark) 0.24f else 0.16f) * strength).compositeOver(Color.Transparent)

fun Color.contentColor(): Color = if (luminance() > 0.62f) Color(0xFF14201B) else Color.White

@Composable
fun NachhilfeTheme(
    themeMode: ThemeMode,
    glassLevel: GlassLevel,
    accent: Color?,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkAppColors else LightAppColors
    val targetAccent = accent ?: colors.defaultAccent
    val animatedAccent by animateColorAsState(targetAccent, tween(650), label = "accent")
    val scheme = if (dark) {
        darkColorScheme(
            primary = animatedAccent.readableOn(colors),
            onPrimary = Color(0xFF0E1230),
            secondary = animatedAccent,
            background = colors.bgTop,
            surface = colors.glassFillStrong.compositeOver(colors.bgTop),
            surfaceVariant = Color(0xFF262C52),
            surfaceContainerHigh = Color(0xFF232A50),
            surfaceContainerHighest = Color(0xFF2A3158),
            surfaceContainer = Color(0xFF1F2548),
            onSurface = colors.textPrimary,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.textTertiary,
            outlineVariant = colors.divider,
            error = colors.danger,
        )
    } else {
        lightColorScheme(
            primary = animatedAccent,
            onPrimary = Color.White,
            secondary = animatedAccent,
            background = colors.bgTop,
            surface = Color(0xFFF9FBF8),
            surfaceVariant = Color(0xFFE9EFEA),
            surfaceContainerHigh = Color(0xFFF0F4F1),
            surfaceContainerHighest = Color(0xFFE8EEEA),
            surfaceContainer = Color(0xFFF4F7F4),
            onSurface = colors.textPrimary,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.textTertiary,
            outlineVariant = colors.divider,
            error = colors.danger,
        )
    }
    val t = DefaultAppType
    val typography = Typography(
        displayLarge = t.display, displayMedium = t.display, displaySmall = t.headline,
        headlineLarge = t.headline, headlineMedium = t.headline, headlineSmall = t.title,
        titleLarge = t.title, titleMedium = t.titleSmall, titleSmall = t.label,
        bodyLarge = t.body, bodyMedium = t.bodySmall, bodySmall = t.bodySmall,
        labelLarge = t.label, labelMedium = t.labelSmall, labelSmall = t.labelSmall,
    )
    CompositionLocalProvider(
        LocalAppColors provides colors,
        LocalAppType provides t,
        LocalAccent provides animatedAccent,
        LocalGlassLevel provides glassLevel,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
