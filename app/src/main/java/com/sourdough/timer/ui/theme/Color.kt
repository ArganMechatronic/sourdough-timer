package com.sourdough.timer.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class SourdoughColorPalette(
    val background: Color,
    val surface: Color,
    val surfaceWarm: Color,
    val border: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val accentHover: Color,
    val accentLight: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val onAccent: Color,
    val success: Color,
    val successSoft: Color,
    val successBorder: Color,
    val onSuccess: Color,
    val alert: Color,
    val alertSoft: Color,
    val alertBorder: Color,
    val alertMutedBorder: Color,
    val onAlert: Color,
    val info: Color,
    val infoSoft: Color,
    val infoBorder: Color,
    val infoText: Color,
    val snackbarContainer: Color,
    val snackbarContent: Color
)

val LightSourdoughColors = SourdoughColorPalette(
    background = Color(0xFFFAF6F0),
    surface = Color(0xFFFFFFFF),
    surfaceWarm = Color(0xFFF4EDE2),
    border = Color(0xFFCFC0AB),
    text = Color(0xFF2C1E16),
    textMuted = Color(0xFF6E5B4E),
    accent = Color(0xFFB86B27),
    accentHover = Color(0xFF9E5A1E),
    accentLight = Color(0xFFD98E3E),
    accentSoft = Color(0xFFFBF0E4),
    accentBorder = Color(0xFFDFB287),
    onAccent = Color.White,
    success = Color(0xFF2F7347),
    successSoft = Color(0xFFE9F5EE),
    successBorder = Color(0xFFB7DEC5),
    onSuccess = Color.White,
    alert = Color(0xFFC4452B),
    alertSoft = Color(0xFFFCECE8),
    alertBorder = Color(0xFFE39B8C),
    alertMutedBorder = Color(0xFFEBC3BA),
    onAlert = Color.White,
    info = Color(0xFF2B5C8F),
    infoSoft = Color(0xFFEBF3FA),
    infoBorder = Color(0xFFC7DCEE),
    infoText = Color(0xFF2B4257),
    snackbarContainer = Color(0xFF2C1E16),
    snackbarContent = Color.White
)

val DarkSourdoughColors = SourdoughColorPalette(
    background = Color(0xFF16110D),
    surface = Color(0xFF211A15),
    surfaceWarm = Color(0xFF2C221B),
    border = Color(0xFF5D4C3E),
    text = Color(0xFFF5ECE2),
    textMuted = Color(0xFFB8A798),
    accent = Color(0xFFE08E45),
    accentHover = Color(0xFFC97A34),
    accentLight = Color(0xFFF0A865),
    accentSoft = Color(0xFF3D2B1D),
    accentBorder = Color(0xFF7A5230),
    onAccent = Color(0xFF16110D),
    success = Color(0xFF4BA66B),
    successSoft = Color(0xFF1D3326),
    successBorder = Color(0xFF315C41),
    onSuccess = Color(0xFF102016),
    alert = Color(0xFFE5654B),
    alertSoft = Color(0xFF3B1E19),
    alertBorder = Color(0xFF7C382B),
    alertMutedBorder = Color(0xFF693026),
    onAlert = Color.White,
    info = Color(0xFF6BA3D6),
    infoSoft = Color(0xFF1B2A38),
    infoBorder = Color(0xFF314D66),
    infoText = Color(0xFFCBE1F5),
    snackbarContainer = Color(0xFF332820),
    snackbarContent = Color(0xFFF5ECE2)
)

val ChristmasLightSourdoughColors = LightSourdoughColors.copy(
    accent = Color(0xFFB8322E),
    accentHover = Color(0xFF962522),
    accentLight = Color(0xFFD9564E),
    accentSoft = Color(0xFFFCECEA),
    accentBorder = Color(0xFFE2A29E),
    success = Color(0xFF256B45),
    successSoft = Color(0xFFE7F4EC),
    successBorder = Color(0xFFADD6BC)
)

val ChristmasDarkSourdoughColors = DarkSourdoughColors.copy(
    accent = Color(0xFFE05A50),
    accentHover = Color(0xFFC4463D),
    accentLight = Color(0xFFF07C72),
    accentSoft = Color(0xFF3B1E1D),
    accentBorder = Color(0xFF7C3835),
    onAccent = Color.White,
    success = Color(0xFF48A870),
    successSoft = Color(0xFF193224),
    successBorder = Color(0xFF2E5C42)
)
