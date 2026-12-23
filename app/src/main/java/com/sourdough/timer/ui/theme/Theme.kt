package com.sourdough.timer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.sourdough.timer.data.ThemeMode

val LocalSourdoughColors = staticCompositionLocalOf { LightSourdoughColors }

object SourdoughTheme {
    val colors: SourdoughColorPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalSourdoughColors.current
}

private fun toLightColorScheme(p: SourdoughColorPalette) = lightColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.accentSoft,
    onPrimaryContainer = p.text,
    secondary = p.success,
    onSecondary = p.onSuccess,
    secondaryContainer = p.successSoft,
    onSecondaryContainer = p.text,
    tertiary = p.info,
    onTertiary = p.onAccent,
    tertiaryContainer = p.infoSoft,
    onTertiaryContainer = p.infoText,
    error = p.alert,
    onError = p.onAlert,
    errorContainer = p.alertSoft,
    onErrorContainer = p.alert,
    background = p.background,
    onBackground = p.text,
    surface = p.surface,
    onSurface = p.text,
    surfaceVariant = p.surfaceWarm,
    onSurfaceVariant = p.textMuted,
    outline = p.border,
    outlineVariant = p.border
)

private fun toDarkColorScheme(p: SourdoughColorPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.accentSoft,
    onPrimaryContainer = p.text,
    secondary = p.success,
    onSecondary = p.onSuccess,
    secondaryContainer = p.successSoft,
    onSecondaryContainer = p.text,
    tertiary = p.info,
    onTertiary = p.onAccent,
    tertiaryContainer = p.infoSoft,
    onTertiaryContainer = p.infoText,
    error = p.alert,
    onError = p.onAlert,
    errorContainer = p.alertSoft,
    onErrorContainer = p.alert,
    background = p.background,
    onBackground = p.text,
    surface = p.surface,
    onSurface = p.text,
    surfaceVariant = p.surfaceWarm,
    onSurfaceVariant = p.textMuted,
    outline = p.border,
    outlineVariant = p.border
)

private val SourdoughLightColorScheme = toLightColorScheme(LightSourdoughColors)
private val SourdoughDarkColorScheme = toDarkColorScheme(DarkSourdoughColors)
private val ChristmasLightColorScheme = toLightColorScheme(ChristmasLightSourdoughColors)
private val ChristmasDarkColorScheme = toDarkColorScheme(ChristmasDarkSourdoughColors)

@Composable
fun isDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun SourdoughTimerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    christmasMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = isDarkTheme(themeMode)
    val palette = when {
        christmasMode && isDark -> ChristmasDarkSourdoughColors
        christmasMode -> ChristmasLightSourdoughColors
        isDark -> DarkSourdoughColors
        else -> LightSourdoughColors
    }
    val colorScheme = when {
        christmasMode && isDark -> ChristmasDarkColorScheme
        christmasMode -> ChristmasLightColorScheme
        isDark -> SourdoughDarkColorScheme
        else -> SourdoughLightColorScheme
    }

    CompositionLocalProvider(LocalSourdoughColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SourdoughTypography,
            content = content
        )
    }
}
