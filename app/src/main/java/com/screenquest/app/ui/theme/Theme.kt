package com.screenquest.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Midnight = Color(0xFF0A0E1C)
val Panel = Color(0xFF141B2D)
val PanelRaised = Color(0xFF202B43)
val Violet = Color(0xFF9B8CFF)
val Mint = Color(0xFF55D6BE)
val MainText = Color(0xFFF4F5FC)
val Muted = Color(0xFF9AA5BD)
val Line = Color(0xFF29344C)
val Amber = Color(0xFFFFC46B)
val Rose = Color(0xFFFF8297)

@Composable
fun ScreenQuestTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Violet, secondary = Mint, background = Midnight,
            surface = Panel, onSurface = MainText, onBackground = MainText,
            surfaceVariant = PanelRaised, onSurfaceVariant = Muted,
            outline = Line, error = Rose
        ),
        content = content
    )
}
