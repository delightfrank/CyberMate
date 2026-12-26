package com.cybermate.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ChatBg = Color(0xFF171717)
val ChatSurface = Color(0xFF212121)
val ChatSurfaceElevated = Color(0xFF2F2F2F)
val ChatBorder = Color(0xFF383838)
val ChatTextPrimary = Color(0xFFECECEC)
val ChatTextSecondary = Color(0xFF9B9B9B)

val CyberBg = ChatBg
val CyberSurface = ChatSurface
val CyberSurfaceHigh = ChatSurfaceElevated
val CyberCyan = Color(0xFF38BDF8)
val CyberPurple = Color(0xFFA78BFA)
val CyberGreen = Color(0xFF34D399)
val CyberAmber = Color(0xFFFBBF24)
val CyberRed = Color(0xFFF87171)
val CyberText = ChatTextPrimary
val CyberMuted = ChatTextSecondary

private val CyberColorScheme = darkColorScheme(
    primary = ChatTextPrimary,
    onPrimary = ChatBg,
    secondary = CyberCyan,
    onSecondary = ChatBg,
    background = ChatBg,
    onBackground = ChatTextPrimary,
    surface = ChatSurface,
    onSurface = ChatTextPrimary,
    surfaceVariant = ChatSurfaceElevated,
    onSurfaceVariant = ChatTextSecondary,
    outline = ChatBorder,
    error = CyberRed
)

@Composable
fun CyberMateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CyberColorScheme,
        content = content
    )
}
