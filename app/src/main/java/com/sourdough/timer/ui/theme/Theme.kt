package com.sourdough.timer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SourdoughLightColorScheme = lightColorScheme(
    primary = SourdoughColors.Accent,
    onPrimary = Color.White,
    primaryContainer = SourdoughColors.AccentSoft,
    onPrimaryContainer = SourdoughColors.Text,
    secondary = SourdoughColors.Success,
    onSecondary = Color.White,
    secondaryContainer = SourdoughColors.SuccessSoft,
    onSecondaryContainer = SourdoughColors.Text,
    tertiary = SourdoughColors.Info,
    onTertiary = Color.White,
    tertiaryContainer = SourdoughColors.InfoSoft,
    onTertiaryContainer = SourdoughColors.InfoText,
    error = SourdoughColors.Alert,
    onError = Color.White,
    errorContainer = SourdoughColors.AlertSoft,
    onErrorContainer = SourdoughColors.Alert,
    background = SourdoughColors.Background,
    onBackground = SourdoughColors.Text,
    surface = SourdoughColors.Surface,
    onSurface = SourdoughColors.Text,
    surfaceVariant = SourdoughColors.SurfaceWarm,
    onSurfaceVariant = SourdoughColors.TextMuted,
    outline = SourdoughColors.Border,
    outlineVariant = SourdoughColors.Border
)

@Composable
fun SourdoughTimerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SourdoughLightColorScheme,
        typography = SourdoughTypography,
        content = content
    )
}
