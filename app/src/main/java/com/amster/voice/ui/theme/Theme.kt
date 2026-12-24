package com.amster.voice.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AmsterColors {
    val Void = Color(0xFF07090F)
    val Surface = Color(0xFF101522)
    val SurfaceElevated = Color(0xFF171E31)
    val SurfaceBorder = Color(0xFF232D46)
    val Cyan = Color(0xFF22D3EE)
    val Blue = Color(0xFF3B82F6)
    val Indigo = Color(0xFF6366F1)
    val Violet = Color(0xFFA855F7)
    val Magenta = Color(0xFFEC4899)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Red = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF4F6FB)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val DarkPalette = darkColorScheme(
    primary = AmsterColors.Cyan,
    onPrimary = Color(0xFF04131A),
    secondary = AmsterColors.Violet,
    onSecondary = Color.White,
    tertiary = AmsterColors.Indigo,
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
