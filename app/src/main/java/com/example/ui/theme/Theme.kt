package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import java.util.Locale

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

enum class DarkSurfaceStyle(val displayName: String, val subtitle: String) {
    SLATE("Ludex Slate", "Default charcoal slate"),
    AMOLED("AMOLED Pitch Black", "True #000000 for OLED")
}

enum class CardDensity(val displayName: String, val subtitle: String) {
    COMFORTABLE("Comfortable", "Full artwork cards"),
    COMPACT("Compact", "Slim horizontal rows")
}

enum class TextScaleOption(val displayName: String, val scaleFactor: Float) {
    SMALL("Small", 0.88f),
    DEFAULT("Default", 1.0f),
    LARGE("Large", 1.15f)
}

@Immutable
data class LudexAppearance(
    val darkSurfaceStyle: DarkSurfaceStyle = DarkSurfaceStyle.SLATE,
    val cardDensity: CardDensity = CardDensity.COMFORTABLE,
    val textScale: TextScaleOption = TextScaleOption.DEFAULT,
    val customAccentHue: Float = 84f,
    val customAccentSaturation: Float = 0.78f
)

enum class AccentTheme(
    val displayName: String,
    val shortName: String,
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
    val lightOnSecondaryContainer: Color,
    val isCloudSynced: Boolean = false
) {
    LIME(
        displayName = "Electric Lime",
        shortName = "Lime",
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
        lightOnSecondaryContainer = LightOnSecondaryContainer,
        isCloudSynced = true
    ),
    CYAN(
        displayName = "Cyber Cyan",
        shortName = "Cyan",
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
        lightOnSecondaryContainer = Color(0xFF0B2559),
        isCloudSynced = true
    ),
    AMBER(
        displayName = "Solar Amber",
        shortName = "Amber",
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
        lightOnSecondaryContainer = Color(0xFF3B1200),
        isCloudSynced = true
    ),
    VIOLET(
        displayName = "Arcane Violet",
        shortName = "Violet",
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
        lightOnSecondaryContainer = Color(0xFF3D0620),
        isCloudSynced = true
    ),
    CRIMSON(
        displayName = "Crimson Red",
        shortName = "Crimson",
        isProOnly = true,
        darkPrimary = Color(0xFFFF5C6C),
        darkOnPrimary = Color(0xFF2C0309),
        darkPrimaryContainer = Color(0xFF471219),
        darkOnPrimaryContainer = Color(0xFFFFD9DC),
        darkSecondary = Color(0xFFFF9E7D),
        darkSecondaryContainer = Color(0xFF3E2017),
        darkOnSecondaryContainer = Color(0xFFFFE1D6),
        lightPrimary = Color(0xFFB81D32),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFFFDAD9),
        lightOnPrimaryContainer = Color(0xFF40000A),
        lightSecondary = Color(0xFFB54708),
        lightSecondaryContainer = Color(0xFFFFE5D5),
        lightOnSecondaryContainer = Color(0xFF3A1300)
    ),
    NEON_PINK(
        displayName = "Neon Pink",
        shortName = "Pink",
        isProOnly = true,
        darkPrimary = Color(0xFFFF66C4),
        darkOnPrimary = Color(0xFF2E001E),
        darkPrimaryContainer = Color(0xFF4A1135),
        darkOnPrimaryContainer = Color(0xFFFFD8EE),
        darkSecondary = Color(0xFFC4A1FF),
        darkSecondaryContainer = Color(0xFF2E1D52),
        darkOnSecondaryContainer = Color(0xFFE7DAFF),
        lightPrimary = Color(0xFFB51B75),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFFFD8EC),
        lightOnPrimaryContainer = Color(0xFF3D0024),
        lightSecondary = Color(0xFF6035B0),
        lightSecondaryContainer = Color(0xFFEADFFF),
        lightOnSecondaryContainer = Color(0xFF21074D)
    ),
    EMERALD(
        displayName = "Emerald",
        shortName = "Emerald",
        isProOnly = true,
        darkPrimary = Color(0xFF3EE6A2),
        darkOnPrimary = Color(0xFF002416),
        darkPrimaryContainer = Color(0xFF0B3A27),
        darkOnPrimaryContainer = Color(0xFFB7FBE0),
        darkSecondary = Color(0xFF67E8F9),
        darkSecondaryContainer = Color(0xFF0E343D),
        darkOnSecondaryContainer = Color(0xFFCFFAFE),
        lightPrimary = Color(0xFF047857),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFC6F6E5),
        lightOnPrimaryContainer = Color(0xFF002116),
        lightSecondary = Color(0xFF0E7490),
        lightSecondaryContainer = Color(0xFFCFFAFE),
        lightOnSecondaryContainer = Color(0xFF083344)
    ),
    CUSTOM(
        displayName = "Custom Color",
        shortName = "Custom",
        isProOnly = true,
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
    )
}

@Immutable
data class ResolvedAccentColors(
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
)

fun customAccentPreviewColor(hue: Float, saturation: Float): Color {
    val safeHue = ((hue % 360f) + 360f) % 360f
    val safeSat = saturation.coerceIn(0.2f, 1f)
    return Color.hsv(safeHue, safeSat, 0.96f)
}

fun Color.toHexRgbString(): String =
    String.format(Locale.US, "#%06X", toArgb() and 0xFFFFFF)

fun resolveAccentColors(
    accent: AccentTheme,
    customHue: Float,
    customSaturation: Float
): ResolvedAccentColors {
    if (accent != AccentTheme.CUSTOM) {
        return ResolvedAccentColors(
            darkPrimary = accent.darkPrimary,
            darkOnPrimary = accent.darkOnPrimary,
            darkPrimaryContainer = accent.darkPrimaryContainer,
            darkOnPrimaryContainer = accent.darkOnPrimaryContainer,
            darkSecondary = accent.darkSecondary,
            darkSecondaryContainer = accent.darkSecondaryContainer,
            darkOnSecondaryContainer = accent.darkOnSecondaryContainer,
            lightPrimary = accent.lightPrimary,
            lightOnPrimary = accent.lightOnPrimary,
            lightPrimaryContainer = accent.lightPrimaryContainer,
            lightOnPrimaryContainer = accent.lightOnPrimaryContainer,
            lightSecondary = accent.lightSecondary,
            lightSecondaryContainer = accent.lightSecondaryContainer,
            lightOnSecondaryContainer = accent.lightOnSecondaryContainer
        )
    }

    val safeHue = ((customHue % 360f) + 360f) % 360f
    val safeSat = customSaturation.coerceIn(0.2f, 1f)
    val altHue = (safeHue + 36f) % 360f

    val darkPrimary = Color.hsv(safeHue, safeSat, 0.96f)
    val darkOnPrimary = if (darkPrimary.luminance() > 0.42f) Color(0xFF0A0D0E) else Color(0xFFFFFFFF)
    val darkPrimaryContainer = Color.hsv(safeHue, (safeSat * 0.72f).coerceIn(0.18f, 0.72f), 0.25f)
    val darkOnPrimaryContainer = Color.hsv(safeHue, (safeSat * 0.42f).coerceIn(0.08f, 0.42f), 0.98f)
    val darkSecondary = Color.hsv(altHue, (safeSat * 0.65f).coerceIn(0.18f, 0.78f), 0.90f)
    val darkSecondaryContainer = Color.hsv(altHue, (safeSat * 0.55f).coerceIn(0.14f, 0.60f), 0.23f)
    val darkOnSecondaryContainer = Color.hsv(altHue, (safeSat * 0.35f).coerceIn(0.08f, 0.38f), 0.96f)

    val lightPrimary = Color.hsv(safeHue, safeSat.coerceIn(0.45f, 1f), 0.56f)
    val lightOnPrimary = if (lightPrimary.luminance() > 0.5f) Color(0xFF111317) else Color(0xFFFFFFFF)
    val lightPrimaryContainer = Color.hsv(safeHue, (safeSat * 0.28f).coerceIn(0.08f, 0.28f), 0.94f)
    val lightOnPrimaryContainer = Color.hsv(safeHue, (safeSat * 0.85f).coerceIn(0.32f, 0.85f), 0.22f)
    val lightSecondary = Color.hsv(altHue, (safeSat * 0.75f).coerceIn(0.30f, 0.82f), 0.50f)
    val lightSecondaryContainer = Color.hsv(altHue, (safeSat * 0.24f).coerceIn(0.06f, 0.24f), 0.93f)
    val lightOnSecondaryContainer = Color.hsv(altHue, (safeSat * 0.80f).coerceIn(0.28f, 0.80f), 0.22f)

    return ResolvedAccentColors(
        darkPrimary = darkPrimary,
        darkOnPrimary = darkOnPrimary,
        darkPrimaryContainer = darkPrimaryContainer,
        darkOnPrimaryContainer = darkOnPrimaryContainer,
        darkSecondary = darkSecondary,
        darkSecondaryContainer = darkSecondaryContainer,
        darkOnSecondaryContainer = darkOnSecondaryContainer,
        lightPrimary = lightPrimary,
        lightOnPrimary = lightOnPrimary,
        lightPrimaryContainer = lightPrimaryContainer,
        lightOnPrimaryContainer = lightOnPrimaryContainer,
        lightSecondary = lightSecondary,
        lightSecondaryContainer = lightSecondaryContainer,
        lightOnSecondaryContainer = lightOnSecondaryContainer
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
    val isDark: Boolean,
    val isAmoled: Boolean = false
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
    isDark = true,
    isAmoled = false
)

private val AmoledExtendedColors = LudexExtendedColors(
    scoreAcclaim = ScoreAcclaimDark,
    scoreAcclaimBg = ScoreAcclaimBgDark,
    scoreGood = ScoreGoodDark,
    scoreGoodBg = ScoreGoodBgDark,
    scoreLow = ScoreLowDark,
    scoreLowBg = ScoreLowBgDark,
    hairlineBorder = AmoledOutline,
    subtleDivider = AmoledOutlineSubtle,
    mutedText = DarkTextTertiary,
    isDark = true,
    isAmoled = true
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
    isDark = false,
    isAmoled = false
)

val LocalLudexColors = staticCompositionLocalOf { DarkExtendedColors }
val LocalLudexAppearance = staticCompositionLocalOf { LudexAppearance() }

private fun buildDarkColorScheme(
    accent: ResolvedAccentColors,
    darkSurfaceStyle: DarkSurfaceStyle
) = if (darkSurfaceStyle == DarkSurfaceStyle.AMOLED) {
    darkColorScheme(
        primary = accent.darkPrimary,
        onPrimary = accent.darkOnPrimary,
        primaryContainer = accent.darkPrimaryContainer,
        onPrimaryContainer = accent.darkOnPrimaryContainer,
        secondary = accent.darkSecondary,
        onSecondary = DarkOnSecondary,
        secondaryContainer = accent.darkSecondaryContainer,
        onSecondaryContainer = accent.darkOnSecondaryContainer,
        background = AmoledBackground,
        onBackground = DarkTextPrimary,
        surface = AmoledSurface,
        onSurface = DarkTextPrimary,
        surfaceVariant = AmoledSurfaceElevated,
        onSurfaceVariant = DarkTextSecondary,
        surfaceContainerLowest = AmoledBackground,
        surfaceContainerLow = AmoledSurface,
        surfaceContainer = AmoledSurfaceElevated,
        surfaceContainerHigh = AmoledSurfaceHighest,
        surfaceContainerHighest = AmoledSurfaceHighest,
        outline = AmoledOutline,
        outlineVariant = AmoledOutlineSubtle,
        error = ErrorDark,
        onError = Color(0xFF2B0705)
    )
} else {
    darkColorScheme(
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
}

private fun buildLightColorScheme(accent: ResolvedAccentColors) = lightColorScheme(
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

private fun TextUnit.scaleBy(factor: Float): TextUnit =
    if (this == TextUnit.Unspecified) this else this * factor

private fun TextStyle.scaleBy(factor: Float): TextStyle =
    copy(
        fontSize = fontSize.scaleBy(factor),
        lineHeight = lineHeight.scaleBy(factor)
    )

private fun buildScaledTypography(base: Typography, factor: Float): Typography {
    if (factor == 1f) return base
    // Cap compact micro labels slightly so 5-tab navigation labels never clip on narrow screens
    val microFactor = factor.coerceAtMost(1.06f)
    return base.copy(
        displaySmall = base.displaySmall.scaleBy(factor),
        headlineLarge = base.headlineLarge.scaleBy(factor),
        headlineMedium = base.headlineMedium.scaleBy(factor),
        headlineSmall = base.headlineSmall.scaleBy(factor),
        titleLarge = base.titleLarge.scaleBy(factor),
        titleMedium = base.titleMedium.scaleBy(factor),
        titleSmall = base.titleSmall.scaleBy(factor),
        bodyLarge = base.bodyLarge.scaleBy(factor),
        bodyMedium = base.bodyMedium.scaleBy(factor),
        bodySmall = base.bodySmall.scaleBy(factor),
        labelLarge = base.labelLarge.scaleBy(factor.coerceAtMost(1.1f)),
        labelMedium = base.labelMedium.scaleBy(microFactor),
        labelSmall = base.labelSmall.scaleBy(microFactor)
    )
}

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
    appearance: LudexAppearance = LudexAppearance(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val resolvedAccent = remember(accentTheme, appearance.customAccentHue, appearance.customAccentSaturation) {
        resolveAccentColors(accentTheme, appearance.customAccentHue, appearance.customAccentSaturation)
    }
    val colorScheme = if (useDark) {
        buildDarkColorScheme(resolvedAccent, appearance.darkSurfaceStyle)
    } else {
        buildLightColorScheme(resolvedAccent)
    }
    val extendedColors = when {
        !useDark -> LightExtendedColors
        appearance.darkSurfaceStyle == DarkSurfaceStyle.AMOLED -> AmoledExtendedColors
        else -> DarkExtendedColors
    }
    val typography = remember(appearance.textScale) {
        buildScaledTypography(LudexTypography, appearance.textScale.scaleFactor)
    }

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

    CompositionLocalProvider(
        LocalLudexColors provides extendedColors,
        LocalLudexAppearance provides appearance
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = LudexShapes,
            content = content
        )
    }
}

object LudexThemeExtras {
    val colors: LudexExtendedColors
        @Composable
        get() = LocalLudexColors.current

    val appearance: LudexAppearance
        @Composable
        get() = LocalLudexAppearance.current
}
