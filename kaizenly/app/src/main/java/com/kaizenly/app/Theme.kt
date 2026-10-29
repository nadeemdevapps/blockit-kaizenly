package com.kaizenly.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF0B0F0E)
private val Moss = Color(0xFF1F2A26)
private val Mint = Color(0xFF6FE7B7)
private val Sand = Color(0xFFE9E4D8)
private val Clay = Color(0xFFD97757)

private val KaizenlyColors = darkColorScheme(
    primary = Mint,
    onPrimary = Ink,
    primaryContainer = Moss,
    onPrimaryContainer = Sand,
    secondary = Clay,
    onSecondary = Ink,
    background = Ink,
    onBackground = Sand,
    surface = Moss,
    onSurface = Sand,
    surfaceVariant = Color(0xFF243029),
    onSurfaceVariant = Color(0xFFB9C4BC),
    outline = Color(0xFF3A4A42),
    error = Color(0xFFFF6B6B),
)

@Composable
fun KaizenlyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = KaizenlyColors, content = content)
}
