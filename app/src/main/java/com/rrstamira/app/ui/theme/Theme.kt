package com.rrstamira.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B0F12)
val CardDark = Color(0xFF141B20)
val CardDarkElevated = Color(0xFF1B252C)
val BritishGreen = Color(0xFF1E6B4B)
val EmeraldOk = Color(0xFF2ECC71)
val ChampagneGold = Color(0xFFD4AF37)
val AmberWarn = Color(0xFFF39C12)
val RedCrit = Color(0xFFE74C3C)
val TextPrimary = Color(0xFFF2F5F7)
val TextSecondary = Color(0xFF93A3B0)
val BorderSubtle = Color(0xFF26333D)

private val RRColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = Color(0xFF101518),
    secondary = EmeraldOk,
    onSecondary = Color(0xFF08140E),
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
