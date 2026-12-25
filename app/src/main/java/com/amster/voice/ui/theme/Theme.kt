package com.amster.voice.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Obsidian Aurora palette — Amshu's signature visual identity:
 * deep matte charcoal-carbon paired with Electric Teal, Warm Amber-Gold, and Coral.
 */
object AmsterColors {
    val Void = Color(0xFF090A0C)
    val Surface = Color(0xFF12141A)
    val SurfaceElevated = Color(0xFF1A1D26)
    val SurfaceBorder = Color(0xFF262B38)
    val Cyan = Color(0xFF14F1C8)      // Signature Electric Teal
    val Teal = Color(0xFF0EA5E9)      // Crisp Sky Teal
    val Blue = Color(0xFF0EA5E9)
    val Indigo = Color(0xFFF5A524)    // Warm Amber-Gold accent
    val Violet = Color(0xFFF5A524)
    val Amber = Color(0xFFF5A524)
    val Coral = Color(0xFFFF5D6C)
    val Magenta = Color(0xFFFF5D6C)
    val Emerald = Color(0xFF14F1C8)
    val Red = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF6F7F9)
    val TextSecondary = Color(0xFFA0A8B8)
    val TextMuted = Color(0xFF6B7385)
}

private val DarkPalette = darkColorScheme(
    primary = AmsterColors.Cyan,
    onPrimary = Color(0xFF041915),
    secondary = AmsterColors.Amber,
    onSecondary = Color(0xFF1A1103),
    tertiary = AmsterColors.Coral,
    background = AmsterColors.Void,
    onBackground = AmsterColors.TextPrimary,
    surface = AmsterColors.Surface,
    onSurface = AmsterColors.TextPrimary,
    surfaceVariant = AmsterColors.SurfaceElevated,
    onSurfaceVariant = AmsterColors.TextSecondary,
    error = AmsterColors.Red,
    outline = AmsterColors.SurfaceBorder
)

@Composable
fun AmsterTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content
    )
}
