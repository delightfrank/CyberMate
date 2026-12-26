package com.cybermate.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CyberBg = Color(0xFF0B1020)
val CyberSurface = Color(0xFF131B2E)
val CyberSurfaceHigh = Color(0xFF1B2640)
val CyberCyan = Color(0xFF38BDF8)
val CyberPurple = Color(0xFFA78BFA)
val CyberGreen = Color(0xFF34D399)
val CyberAmber = Color(0xFFFBBF24)
val CyberRed = Color(0xFFF87171)
val CyberText = Color(0xFFE2E8F0)
val CyberMuted = Color(0xFF94A3B8)

private val CyberColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = Color(0xFF06121E),
    secondary = CyberPurple,
    onSecondary = Color.White,
    background = CyberBg,
    onBackground = CyberText,
    surface = CyberSurface,
    onSurface = CyberText,
    surfaceVariant = CyberSurfaceHigh,
    onSurfaceVariant = CyberMuted,
    error = CyberRed
)

@Composable
fun CyberMateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CyberColorScheme,
        content = content
    )
}
