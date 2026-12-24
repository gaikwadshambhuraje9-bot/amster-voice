package com.amster.voice.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import com.amster.voice.ui.theme.AmsterColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gemini-inspired fluid glowing plasma orb that breathes when idle,
 * pulses rapidly while listening to your voice, swirls while thinking,
 * and radiates vivid cyan-violet waves when speaking.
 */
@Composable
fun VoiceOrb(
    phase: LivePhase,
    inputLevel: Float,
    outputLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 250.dp,
    onClick: () -> Unit = {}
) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (phase == LivePhase.THINKING) 2600 else 7200, easing = LinearEasing)
        ),
        label = "spin"
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val energyTarget = when (phase) {
        LivePhase.LISTENING -> inputLevel.coerceIn(0f, 1f)
        LivePhase.SPEAKING -> (outputLevel.coerceIn(0f, 1f) * 1.15f).coerceAtMost(1f)
        LivePhase.THINKING -> 0.45f
        LivePhase.CONNECTING -> 0.3f
        LivePhase.ERROR -> 0.1f
        LivePhase.DISCONNECTED -> 0.05f
    }

    val smoothEnergy by animateFloatAsState(
        targetValue = energyTarget,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 260f),
        label = "energy"
    )

    val (c1, c2, c3) = when (phase) {
        LivePhase.DISCONNECTED -> Triple(
            Color(0xFF1E3A5F),
            Color(0xFF3730A3),
            Color(0xFF581C87)
        )
        LivePhase.CONNECTING -> Triple(
            AmsterColors.Cyan.copy(alpha = 0.8f),
            AmsterColors.Blue,
            AmsterColors.Indigo
        )
        LivePhase.LISTENING -> Triple(
            AmsterColors.Cyan,
            AmsterColors.Blue,
            AmsterColors.Emerald.copy(alpha = 0.9f)
        )
        LivePhase.THINKING -> Triple(
            AmsterColors.Indigo,
            AmsterColors.Violet,
            AmsterColors.Magenta
        )
        LivePhase.SPEAKING -> Triple(
            AmsterColors.Cyan,
            AmsterColors.Violet,
            AmsterColors.Magenta
        )
        LivePhase.ERROR -> Triple(
            AmsterColors.Red,
            AmsterColors.Amber,
            Color(0xFF7F1D1D)
        )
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
            val rad = Math.toRadians(spin.toDouble())
            val scale = breathe + smoothEnergy * 0.2f
            val coreR = maxR * 0.44f * scale

            // 1. Wide ambient atmospheric aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c1.copy(alpha = 0.36f + smoothEnergy * 0.25f),
                        c2.copy(alpha = 0.20f + smoothEnergy * 0.12f),
                        c3.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR * (0.95f + smoothEnergy * 0.12f)
                ),
                radius = maxR,
                center = center
            )

            // 2. Orbiting plasma lobes (gives the living Gemini gradient feel)
            for (i in 0 until 3) {
                val angle = rad + i * (2.0 * PI / 3.0)
                val dist = maxR * (0.14f + smoothEnergy * 0.08f)
                val lobeCenter = Offset(
                    center.x + (cos(angle) * dist).toFloat(),
                    center.y + (sin(angle) * dist).toFloat()
                )
                val lobeColor = when (i) {
                    0 -> c1
                    1 -> c2
                    else -> c3
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lobeColor.copy(alpha = 0.72f),
                            lobeColor.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = lobeCenter,
                        radius = coreR * 1.48f
                    ),
                    radius = coreR * 1.48f,
                    center = lobeCenter
                )
            }

            // 3. Reactive outer waveform ring when live
            if (phase == LivePhase.LISTENING || phase == LivePhase.SPEAKING || phase == LivePhase.THINKING) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(c1, c2, c3, c1),
                        center = center
                    ),
                    radius = coreR * (1.28f + smoothEnergy * 0.25f),
                    center = center,
                    alpha = 0.38f + smoothEnergy * 0.35f,
                    style = Stroke(width = 2.dp.toPx() + smoothEnergy * 3.dp.toPx())
                )
            }

            // 4. Glossy inner luminous core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (phase == LivePhase.DISCONNECTED) 0.32f else 0.78f),
                        c1.copy(alpha = 0.9f),
                        c2.copy(alpha = 0.75f),
                        c3.copy(alpha = 0.22f)
                    ),
                    center = Offset(
                        center.x + (cos(rad * 0.7) * coreR * 0.18f).toFloat(),
                        center.y + (sin(rad * 0.7) * coreR * 0.18f).toFloat()
                    ),
                    radius = coreR * 1.1f
                ),
                radius = coreR,
                center = center
            )

            // 5. Crisp 4-point Gemini sparkle highlight in center when idle/disconnected
            if (phase == LivePhase.DISCONNECTED || phase == LivePhase.CONNECTING) {
                val s = coreR * 0.28f
                val sparkleColor = Color.White.copy(alpha = 0.85f)
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(center.x, center.y - s)
                    quadraticTo(center.x + s * 0.18f, center.y - s * 0.18f, center.x + s, center.y)
                    quadraticTo(center.x + s * 0.18f, center.y + s * 0.18f, center.x, center.y + s)
                    quadraticTo(center.x - s * 0.18f, center.y + s * 0.18f, center.x - s, center.y)
                    quadraticTo(center.x - s * 0.18f, center.y - s * 0.18f, center.x, center.y - s)
                    close()
                }
                drawPath(path = path, color = sparkleColor)
            }
        }
    }
}
