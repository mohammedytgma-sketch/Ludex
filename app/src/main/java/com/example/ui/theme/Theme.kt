package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

enum class AccentTheme(
    val displayName: String,
    val isProOnly: Boolean,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
    val darkSecondary: Color,
    val darkSecondaryContainer: Color,
    val darkOnSecondaryContainer: Color,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val lightSecondary: Color,
    val lightSecondaryContainer: Color,
    val lightOnSecondaryContainer: Color
) {
    LIME(
        displayName = "Electric Lime",
        isProOnly = false,
        darkPrimary = DarkPrimary,
        darkOnPrimary = DarkOnPrimary,
        darkPrimaryContainer = DarkPrimaryContainer,
        darkOnPrimaryContainer = DarkOnPrimaryContainer,
        darkSecondary = DarkSecondary,
        darkSecondaryContainer = DarkSecondaryContainer,
        darkOnSecondaryContainer = DarkOnSecondaryContainer,
        lightPrimary = LightPrimary,
        lightOnPrimary = LightOnPrimary,
        lightPrimaryContainer = LightPrimaryContainer,
        lightOnPrimaryContainer = LightOnPrimaryContainer,
        lightSecondary = LightSecondary,
        lightSecondaryContainer = LightSecondaryContainer,
        lightOnSecondaryContainer = LightOnSecondaryContainer
    ),
    CYAN(
        displayName = "Cyber Cyan",
        isProOnly = true,
        darkPrimary = Color(0xFF5CE1E6),
        darkOnPrimary = Color(0xFF041D1F),
        darkPrimaryContainer = Color(0xFF0D3336),
        darkOnPrimaryContainer = Color(0xFFB3F7FA),
        darkSecondary = Color(0xFF93C5FD),
        darkSecondaryContainer = Color(0xFF172540),
        darkOnSecondaryContainer = Color(0xFFDBEAFE),
        lightPrimary = Color(0xFF006972),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFC2F0F5),
        lightOnPrimaryContainer = Color(0xFF002024),
        lightSecondary = Color(0xFF2563EB),
        lightSecondaryContainer = Color(0xFFDBEAFE),
        lightOnSecondaryContainer = Color(0xFF0B2559)
    ),
    AMBER(
        displayName = "Solar Amber",
        isProOnly = true,
        darkPrimary = Color(0xFFFFC145),
        darkOnPrimary = Color(0xFF241700),
        darkPrimaryContainer = Color(0xFF3A2804),
        darkOnPrimaryContainer = Color(0xFFFFE5A6),
        darkSecondary = Color(0xFFFF9B73),
        darkSecondaryContainer = Color(0xFF3B2016),
        darkOnSecondaryContainer = Color(0xFFFFDBCC),
        lightPrimary = Color(0xFF9A5B00),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFFFE5B8),
        lightOnPrimaryContainer = Color(0xFF2E1800),
        lightSecondary = Color(0xFFB54708),
        lightSecondaryContainer = Color(0xFFFEE4E2),
        lightOnSecondaryContainer = Color(0xFF3B1200)
    ),
    VIOLET(
        displayName = "Arcane Violet",
        isProOnly = true,
        darkPrimary = Color(0xFFC4A1FF),
        darkOnPrimary = Color(0xFF1E0B3D),
        darkPrimaryContainer = Color(0xFF2E1D52),
        darkOnPrimaryContainer = Color(0xFFE7DAFF),
        darkSecondary = Color(0xFFF497C5),
        darkSecondaryContainer = Color(0xFF3D192D),
        darkOnSecondaryContainer = Color(0xFFFFD8EB),
        lightPrimary = Color(0xFF6035B0),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFEADFFF),
        lightOnPrimaryContainer = Color(0xFF21074D),
        lightSecondary = Color(0xFF9D174D),
        lightSecondaryContainer = Color(0xFFFCE7F3),
        lightOnSecondaryContainer = Color(0xFF3D0620)
    )
}

@Immutable
data class LudexExtendedColors(
    val scoreAcclaim: Color,
    val scoreAcclaimBg: Color,
    val scoreGood: Color,
    val scoreGoodBg: Color,
    val scoreLow: Color,
    val scoreLowBg: Color,
    val hairlineBorder: Color,
    val subtleDivider: Color,
    val mutedText: Color,
    val isDark: Boolean
)

private val DarkExtendedColors = LudexExtendedColors(
    scoreAcclaim = ScoreAcclaimDark,
    scoreAcclaimBg = ScoreAcclaimBgDark,
    scoreGood = ScoreGoodDark,
    scoreGoodBg = ScoreGoodBgDark,
    scoreLow = ScoreLowDark,
    scoreLowBg = ScoreLowBgDark,
    hairlineBorder = DarkOutline,
    subtleDivider = DarkOutlineSubtle,
    mutedText = DarkTextTertiary,
    isDark = true
)

private val LightExtendedColors = LudexExtendedColors(
    scoreAcclaim = ScoreAcclaimLight,
    scoreAcclaimBg = ScoreAcclaimBgLight,
    scoreGood = ScoreGoodLight,
    scoreGoodBg = ScoreGoodBgLight,
    scoreLow = ScoreLowLight,
    scoreLowBg = ScoreLowBgLight,
    hairlineBorder = LightOutline,
    subtleDivider = LightOutlineSubtle,
    mutedText = LightTextTertiary,
    isDark = false
)

val LocalLudexColors = staticCompositionLocalOf { DarkExtendedColors }

private fun buildDarkColorScheme(accent: AccentTheme) = darkColorScheme(
    primary = accent.darkPrimary,
    onPrimary = accent.darkOnPrimary,
    primaryContainer = accent.darkPrimaryContainer,
    onPrimaryContainer = accent.darkOnPrimaryContainer,
    secondary = accent.darkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = accent.darkSecondaryContainer,
    onSecondaryContainer = accent.darkOnSecondaryContainer,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceElevated,
    surfaceContainerHigh = DarkSurfaceHighest,
    surfaceContainerHighest = DarkSurfaceHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineSubtle,
    error = ErrorDark,
    onError = Color(0xFF2B0705)
)

private fun buildLightColorScheme(accent: AccentTheme) = lightColorScheme(
    primary = accent.lightPrimary,
    onPrimary = accent.lightOnPrimary,
    primaryContainer = accent.lightPrimaryContainer,
    onPrimaryContainer = accent.lightOnPrimaryContainer,
    secondary = accent.lightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = accent.lightSecondaryContainer,
    onSecondaryContainer = accent.lightOnSecondaryContainer,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = LightSurfaceHighest,
    surfaceContainerHighest = LightSurfaceHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineSubtle,
    error = ErrorLight,
    onError = Color.White
)

private val LudexShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LudexTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentTheme: AccentTheme = AccentTheme.LIME,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = if (useDark) buildDarkColorScheme(accentTheme) else buildLightColorScheme(accentTheme)
    val extendedColors = if (useDark) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(view, useDark) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(LocalLudexColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LudexTypography,
            shapes = LudexShapes,
            content = content
        )
    }
}

object LudexThemeExtras {
    val colors: LudexExtendedColors
        @Composable
        get() = LocalLudexColors.current
}
