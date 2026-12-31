package com.amster.voice.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SoraPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val success: Color,
    val successSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val userBubble: Color
)

private val LightPalette = SoraPalette(
    isDark = false,
    bg = Color(0xFFFAF9F5),           // Warm paper
    surface = Color(0xFFFFFFFF),      // Crisp card white
    surfaceAlt = Color(0xFFF2F0EA),   // Soft stone input
    border = Color(0xFFE4E1D9),       // Hairline divider
    textPrimary = Color(0xFF1C1B18),  // Warm ink
    textSecondary = Color(0xFF5E5B53),
    textMuted = Color(0xFF8C887E),
    accent = Color(0xFFC46542),       // Editorial terracotta
    accentSoft = Color(0xFFF7ECE7),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF2F6F4E),
    successSoft = Color(0xFFE7F2EC),
    danger = Color(0xFFB43E32),
    dangerSoft = Color(0xFFFAEBE9),
    userBubble = Color(0xFFEEECE5)
)

private val DarkPalette = SoraPalette(
    isDark = true,
    bg = Color(0xFF141413),           // Warm matte charcoal
    surface = Color(0xFF1C1C1A),      // Quiet elevated card
    surfaceAlt = Color(0xFF252522),   // Soft input pill
    border = Color(0xFF2F2F2B),       // Hairline border
    textPrimary = Color(0xFFECEAE4),  // Warm ivory
    textSecondary = Color(0xFFA09D94),
    textMuted = Color(0xFF706D65),
    accent = Color(0xFFD97757),       // Warm muted terracotta
    accentSoft = Color(0xFF2D211C),
    onAccent = Color(0xFFFAF9F5),
    success = Color(0xFF6AB08A),
    successSoft = Color(0xFF1B2821),
    danger = Color(0xFFD96B5E),
    dangerSoft = Color(0xFF2C1E1C),
    userBubble = Color(0xFF262623)
)

val LocalSoraColors = staticCompositionLocalOf { DarkPalette }

object SoraTheme {
    val colors: SoraPalette
        @Composable get() = LocalSoraColors.current
}

private val MaterialLight = lightColorScheme(
    primary = LightPalette.accent,
    onPrimary = LightPalette.onAccent,
    secondary = LightPalette.textSecondary,
    background = LightPalette.bg,
    onBackground = LightPalette.textPrimary,
    surface = LightPalette.surface,
    onSurface = LightPalette.textPrimary,
    surfaceVariant = LightPalette.surfaceAlt,
    onSurfaceVariant = LightPalette.textSecondary,
    outline = LightPalette.border,
    error = LightPalette.danger
)

private val MaterialDark = darkColorScheme(
    primary = DarkPalette.accent,
    onPrimary = DarkPalette.onAccent,
    secondary = DarkPalette.textSecondary,
    background = DarkPalette.bg,
    onBackground = DarkPalette.textPrimary,
    surface = DarkPalette.surface,
    onSurface = DarkPalette.textPrimary,
    surfaceVariant = DarkPalette.surfaceAlt,
    onSurfaceVariant = DarkPalette.textSecondary,
    outline = DarkPalette.border,
    error = DarkPalette.danger
)

@Composable
fun AmsterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    CompositionLocalProvider(LocalSoraColors provides palette) {
        MaterialTheme(
            colorScheme = if (darkTheme) MaterialDark else MaterialLight,
            content = content
        )
    }
}
