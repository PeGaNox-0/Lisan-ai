package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.core.domain.model.ThemeMode

@Immutable
data class LisanGlassPalette(
    val gradientTop: Color,
    val gradientMid: Color,
    val gradientBottom: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val surface: Color,
    val surfaceStrong: Color,
    val border: Color,
    val isDark: Boolean
)

private val DarkGlassPalette = LisanGlassPalette(
    gradientTop = GlassGradientTopDark,
    gradientMid = GlassGradientMidDark,
    gradientBottom = GlassGradientBottomDark,
    glowPrimary = GlassGlowPrimaryDark,
    glowSecondary = GlassGlowSecondaryDark,
    surface = GlassSurfaceDark,
    surfaceStrong = GlassSurfaceStrongDark,
    border = GlassBorderDark,
    isDark = true
)

private val LightGlassPalette = LisanGlassPalette(
    gradientTop = GlassGradientTopLight,
    gradientMid = GlassGradientMidLight,
    gradientBottom = GlassGradientBottomLight,
    glowPrimary = GlassGlowPrimaryLight,
    glowSecondary = GlassGlowSecondaryLight,
    surface = GlassSurfaceLight,
    surfaceStrong = GlassSurfaceStrongLight,
    border = GlassBorderLight,
    isDark = false
)

val LocalLisanGlassPalette = staticCompositionLocalOf { DarkGlassPalette }

private val LisanDarkColorScheme = darkColorScheme(
    primary = LuminousTeal,
    onPrimary = OnTealDark,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = OnTealContainerDark,
    secondary = SapphireBlue,
    onSecondary = OnBlueDark,
    secondaryContainer = BlueContainerDark,
    onSecondaryContainer = OnBlueContainerDark,
    tertiary = AntiqueGold,
    onTertiary = OnGoldDark,
    tertiaryContainer = GoldContainerDark,
    onTertiaryContainer = OnGoldContainerDark,
    background = MidnightNavy,
    onBackground = FrostWhite,
    surface = DeepSlate,
    onSurface = FrostWhite,
    surfaceVariant = ElevatedNavy,
    onSurfaceVariant = MutedSlate,
    outline = GlassBorderDark,
    error = ErrorDark
)

private val LisanLightColorScheme = lightColorScheme(
    primary = DeepTeal,
    onPrimary = OnTealLight,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = OnTealContainerLight,
    secondary = CobaltBlue,
    onSecondary = OnBlueLight,
    secondaryContainer = BlueContainerLight,
    onSecondaryContainer = OnBlueContainerLight,
    tertiary = DeepAmber,
    onTertiary = OnAmberLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = OnAmberContainerLight,
    background = IceBackground,
    onBackground = InkNavy,
    surface = SoftWhite,
    onSurface = InkNavy,
    surfaceVariant = CoolGraySurface,
    onSurfaceVariant = SlateInk,
    outline = GlassBorderLight,
    error = ErrorLight
)

@Composable
fun LisanAITheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = if (useDarkTheme) LisanDarkColorScheme else LisanLightColorScheme
    val glassPalette = if (useDarkTheme) DarkGlassPalette else LightGlassPalette

    CompositionLocalProvider(LocalLisanGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LisanTypography,
            shapes = LisanShapes,
            content = content
        )
    }
}
