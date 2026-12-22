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

private val SourdoughLightColorScheme = lightColorScheme(
    primary = LightSourdoughColors.accent,
    onPrimary = LightSourdoughColors.onAccent,
    primaryContainer = LightSourdoughColors.accentSoft,
    onPrimaryContainer = LightSourdoughColors.text,
    secondary = LightSourdoughColors.success,
    onSecondary = LightSourdoughColors.onSuccess,
    secondaryContainer = LightSourdoughColors.successSoft,
    onSecondaryContainer = LightSourdoughColors.text,
    tertiary = LightSourdoughColors.info,
    onTertiary = LightSourdoughColors.onAccent,
    tertiaryContainer = LightSourdoughColors.infoSoft,
    onTertiaryContainer = LightSourdoughColors.infoText,
    error = LightSourdoughColors.alert,
    onError = LightSourdoughColors.onAlert,
    errorContainer = LightSourdoughColors.alertSoft,
    onErrorContainer = LightSourdoughColors.alert,
    background = LightSourdoughColors.background,
    onBackground = LightSourdoughColors.text,
    surface = LightSourdoughColors.surface,
    onSurface = LightSourdoughColors.text,
    surfaceVariant = LightSourdoughColors.surfaceWarm,
    onSurfaceVariant = LightSourdoughColors.textMuted,
    outline = LightSourdoughColors.border,
    outlineVariant = LightSourdoughColors.border
)

private val SourdoughDarkColorScheme = darkColorScheme(
    primary = DarkSourdoughColors.accent,
    onPrimary = DarkSourdoughColors.onAccent,
    primaryContainer = DarkSourdoughColors.accentSoft,
    onPrimaryContainer = DarkSourdoughColors.text,
    secondary = DarkSourdoughColors.success,
    onSecondary = DarkSourdoughColors.onSuccess,
    secondaryContainer = DarkSourdoughColors.successSoft,
    onSecondaryContainer = DarkSourdoughColors.text,
    tertiary = DarkSourdoughColors.info,
    onTertiary = DarkSourdoughColors.onAccent,
    tertiaryContainer = DarkSourdoughColors.infoSoft,
    onTertiaryContainer = DarkSourdoughColors.infoText,
    error = DarkSourdoughColors.alert,
    onError = DarkSourdoughColors.onAlert,
    errorContainer = DarkSourdoughColors.alertSoft,
    onErrorContainer = DarkSourdoughColors.alert,
    background = DarkSourdoughColors.background,
    onBackground = DarkSourdoughColors.text,
    surface = DarkSourdoughColors.surface,
    onSurface = DarkSourdoughColors.text,
    surfaceVariant = DarkSourdoughColors.surfaceWarm,
    onSurfaceVariant = DarkSourdoughColors.textMuted,
    outline = DarkSourdoughColors.border,
    outlineVariant = DarkSourdoughColors.border
)

@Composable
fun isDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun SourdoughTimerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = isDarkTheme(themeMode)
    val palette = if (isDark) DarkSourdoughColors else LightSourdoughColors
    val colorScheme = if (isDark) SourdoughDarkColorScheme else SourdoughLightColorScheme

    CompositionLocalProvider(LocalSourdoughColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SourdoughTypography,
            content = content
        )
    }
}
