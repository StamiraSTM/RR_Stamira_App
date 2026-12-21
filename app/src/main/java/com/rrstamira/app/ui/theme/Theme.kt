package com.rrstamira.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Насыщенная тёмная база с выразительным контрастом
val BgDark = Color(0xFF070B0E)
val CardDark = Color(0xFF101922)
val CardDarkElevated = Color(0xFF182633)
val BritishGreen = Color(0xFF0F8A5F)
val EmeraldOk = Color(0xFF00E676)
val ChampagneGold = Color(0xFFFFC400)
val AmberWarn = Color(0xFFFF9100)
val RedCrit = Color(0xFFFF1744)
val CyanAccent = Color(0xFF00E5FF)
val TextPrimary = Color(0xFFF7FAFC)
val TextSecondary = Color(0xFFA8BDCE)
val BorderSubtle = Color(0xFF2B4154)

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
