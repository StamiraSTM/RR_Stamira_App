package com.rrstamira.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0A1017)
val CardDark = Color(0xFF162433)
val CardDarkElevated = Color(0xFF21354B)
val BritishGreen = Color(0xFF00A86B)
val EmeraldOk = Color(0xFF00FF88)
val ChampagneGold = Color(0xFFFFD000)
val AmberWarn = Color(0xFFFF9E00)
val RedCrit = Color(0xFFFF2A55)
val CyanAccent = Color(0xFF00F0FF)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFC2D6E8)
val BorderSubtle = Color(0xFF3E6385)

private val RRColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = Color(0xFF0B0E11),
    secondary = EmeraldOk,
    onSecondary = Color(0xFF05180E),
    tertiary = CyanAccent,
    onTertiary = Color(0xFF04161A),
    background = BgDark,
    onBackground = TextPrimary,
    surface = CardDark,
    onSurface = TextPrimary,
    surfaceVariant = CardDarkElevated,
    onSurfaceVariant = TextSecondary,
    error = RedCrit,
    onError = Color.White
)

@Composable
fun RRStamiraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RRColorScheme,
        content = content
    )
}
