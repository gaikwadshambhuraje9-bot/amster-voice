package com.amster.voice.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amster.voice.data.LivePhase
import com.amster.voice.ui.theme.SoraTheme

/**
 * Calm, tactile, human-crafted Voice Orb inspired by warm ceramic and paper:
 * gentle concentric ripples & warm terracotta breathing sphere — zero neon glow.
 */
@Composable
fun VoiceOrb(
    phase: LivePhase,
    inputLevel: Float,
    outputLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 230.dp,
    onClick: () -> Unit = {}
) {
    val c = SoraTheme.colors
    val infinite = rememberInfiniteTransition(label = "sora_orb")
    val breathe by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )
    val ripple by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple"
    )

    val rawEnergy = when (phase) {
        LivePhase.LISTENING -> inputLevel.coerceIn(0f, 1f)
        LivePhase.SPEAKING -> (outputLevel.coerceIn(0f, 1f) * 1.1f).coerceAtMost(1f)
        LivePhase.THINKING -> 0.35f
        LivePhase.CONNECTING -> 0.2f
        else -> 0f
    }
    val energy by animateFloatAsState(
        targetValue = rawEnergy,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 220f),
        label = "energy"
    )

    val coreColor = when (phase) {
        LivePhase.ERROR -> c.danger
        LivePhase.DISCONNECTED -> if (c.isDark) Color(0xFF3A3632) else Color(0xFFCFCAC0)
        LivePhase.LISTENING -> c.accent
        LivePhase.THINKING -> if (c.isDark) Color(0xFFC2906C) else Color(0xFFB36A4C)
        LivePhase.SPEAKING -> c.accent
        LivePhase.CONNECTING -> c.accent.copy(alpha = 0.78f)
    }

    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxR = this.size.minDimension / 2f
            val baseR = maxR * 0.44f * (breathe + energy * 0.16f)

            // Subtle tactile concentric ring when actively listening or speaking
            if (phase == LivePhase.LISTENING || phase == LivePhase.SPEAKING || phase == LivePhase.THINKING) {
                val ringR = baseR * (1.12f + ripple * 0.55f)
                drawCircle(
                    color = coreColor.copy(alpha = (1f - ripple) * (0.28f + energy * 0.22f)),
                    radius = ringR,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // Soft ambient halo
            drawCircle(
                color = coreColor.copy(alpha = if (phase == LivePhase.DISCONNECTED) 0.10f else 0.16f + energy * 0.12f),
                radius = baseR * 1.32f,
                center = center
            )

            // Main tactile sphere with soft directional top-left highlight (feels physical!)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (c.isDark) 0.26f else 0.42f),
                        coreColor,
                        coreColor.copy(alpha = 0.92f)
                    ),
                    center = Offset(center.x - baseR * 0.24f, center.y - baseR * 0.26f),
                    radius = baseR * 1.35f
                ),
                radius = baseR,
                center = center
            )

            // Delicate inner crisp ring for craft polish
            drawCircle(
                color = Color.White.copy(alpha = 0.16f),
                radius = baseR - 1.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}
