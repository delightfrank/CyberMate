package com.cybermate.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.cybermate.app.model.ThemeMode
import com.cybermate.app.model.ThemeSkin

data class AppPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val cyan: Color,
    val purple: Color,
    val green: Color,
    val amber: Color,
    val red: Color,
    val codeBg: Color
)

fun resolvePalette(skin: ThemeSkin, darkTheme: Boolean): AppPalette {
    return when (skin) {
        ThemeSkin.CLASSIC_MINIMAL -> if (darkTheme) {
            AppPalette(
                isDark = true,
                bg = Color(0xFF171717),
                surface = Color(0xFF212121),
                surfaceElevated = Color(0xFF2F2F2F),
                border = Color(0xFF383838),
                textPrimary = Color(0xFFECECEC),
                textSecondary = Color(0xFF9B9B9B),
                accent = Color(0xFFECECEC),
                onAccent = Color(0xFF171717),
                cyan = Color(0xFF38BDF8),
                purple = Color(0xFFA78BFA),
                green = Color(0xFF34D399),
                amber = Color(0xFFFBBF24),
                red = Color(0xFFF87171),
                codeBg = Color(0xFF2A2A2A)
            )
        } else {
            AppPalette(
                isDark = false,
                bg = Color(0xFFFFFFFF),
                surface = Color(0xFFF7F7F8),
                surfaceElevated = Color(0xFFEFEFF1),
                border = Color(0xFFE2E2E6),
                textPrimary = Color(0xFF171717),
                textSecondary = Color(0xFF666670),
                accent = Color(0xFF171717),
                onAccent = Color(0xFFFFFFFF),
                cyan = Color(0xFF0284C7),
                purple = Color(0xFF7C3AED),
                green = Color(0xFF059669),
                amber = Color(0xFFD97706),
                red = Color(0xFFDC2626),
                codeBg = Color(0xFFECECF0)
            )
        }

        ThemeSkin.OCEAN_CYAN -> if (darkTheme) {
            AppPalette(
                isDark = true,
                bg = Color(0xFF0B131E),
                surface = Color(0xFF111D2D),
                surfaceElevated = Color(0xFF192B40),
                border = Color(0xFF253C56),
                textPrimary = Color(0xFFEAF2FA),
                textSecondary = Color(0xFF8FA6C0),
                accent = Color(0xFF38BDF8),
                onAccent = Color(0xFF07131D),
                cyan = Color(0xFF38BDF8),
                purple = Color(0xFF818CF8),
                green = Color(0xFF2DD4BF),
                amber = Color(0xFFFBBF24),
                red = Color(0xFFF87171),
                codeBg = Color(0xFF16263A)
            )
        } else {
            AppPalette(
                isDark = false,
                bg = Color(0xFFF4F8FB),
                surface = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFE6F0F7),
                border = Color(0xFFD2E2EE),
                textPrimary = Color(0xFF0F1E2E),
                textSecondary = Color(0xFF546B82),
                accent = Color(0xFF0284C7),
                onAccent = Color(0xFFFFFFFF),
                cyan = Color(0xFF0284C7),
                purple = Color(0xFF6366F1),
                green = Color(0xFF0D9488),
                amber = Color(0xFFD97706),
                red = Color(0xFFDC2626),
                codeBg = Color(0xFFE4EEF6)
            )
        }

        ThemeSkin.WARM_PAPER -> if (darkTheme) {
            AppPalette(
                isDark = true,
                bg = Color(0xFF191614),
                surface = Color(0xFF231F1C),
                surfaceElevated = Color(0xFF2F2A26),
                border = Color(0xFF3E3732),
                textPrimary = Color(0xFFF2ECE4),
                textSecondary = Color(0xFFA89E94),
                accent = Color(0xFFE09F5A),
                onAccent = Color(0xFF1E1712),
                cyan = Color(0xFF5FB3B3),
                purple = Color(0xFFC08497),
                green = Color(0xFF6FB98F),
                amber = Color(0xFFE09F5A),
                red = Color(0xFFE06C75),
                codeBg = Color(0xFF2C2622)
            )
        } else {
            AppPalette(
                isDark = false,
                bg = Color(0xFFFBF8F3),
                surface = Color(0xFFF4EFE6),
                surfaceElevated = Color(0xFFEAE2D6),
                border = Color(0xFFDCD2C3),
                textPrimary = Color(0xFF2B241E),
                textSecondary = Color(0xFF726559),
                accent = Color(0xFFB45309),
                onAccent = Color(0xFFFFFBF5),
                cyan = Color(0xFF0F766E),
                purple = Color(0xFF9D174D),
                green = Color(0xFF15803D),
                amber = Color(0xFFB45309),
                red = Color(0xFFB91C1C),
                codeBg = Color(0xFFE7DFD2)
            )
        }
    }
}

val LocalAppPalette = staticCompositionLocalOf {
    resolvePalette(ThemeSkin.CLASSIC_MINIMAL, darkTheme = true)
}

object AppTheme {
    val colors: AppPalette
        @Composable
        get() = LocalAppPalette.current
}

// Legacy aliases retained so existing non-migrated references compile cleanly.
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

@Composable
fun CyberMateTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    themeSkin: ThemeSkin = ThemeSkin.CLASSIC_MINIMAL,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = resolvePalette(themeSkin, useDark)
    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.cyan,
            onSecondary = palette.onAccent,
            background = palette.bg,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.red
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.cyan,
            onSecondary = palette.onAccent,
            background = palette.bg,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.red
        )
    }

    CompositionLocalProvider(LocalAppPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
