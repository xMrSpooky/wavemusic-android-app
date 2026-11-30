package com.example.wavemusicapp.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun AudioWaveVisualizer(
    levels: List<Float>,
    isPlaying: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave_motion")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val fallbackColor = MaterialTheme.colorScheme.outlineVariant
    val barBrush = Brush.horizontalGradient(
        colors = listOf(primaryColor, secondaryColor, primaryColor)
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
    ) {
        val count = levels.size.coerceAtLeast(16)
        val totalWidth = size.width
        val maxBarHeight = size.height
        val slotWidth = totalWidth / count
        val barWidth = (slotWidth * 0.54f).coerceIn(4f, 12f)
        val centerY = maxBarHeight / 2f

        for (i in 0 until count) {
            val rawLevel = levels.getOrElse(i) { 0f }
            val ambientWave = if (isPlaying) {
                ((sin(phase + i * 0.45f) + 1f) * 0.5f) * 0.24f + 0.08f
            } else {
                0.08f
            }
            // Combine actual PCM energy with gentle ambient motion so quiet intros stay alive
            val normalized = if (isPlaying) {
                (rawLevel * 0.78f + ambientWave).coerceIn(0.10f, 1f)
            } else {
                0.10f
            }

            val barHeight = (maxBarHeight * normalized).coerceAtLeast(barWidth)
            val left = i * slotWidth + (slotWidth - barWidth) / 2f
            val top = centerY - barHeight / 2f

            if (isPlaying) {
                drawRoundRect(
                    brush = barBrush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    alpha = 0.88f
                )
            } else {
                drawRoundRect(
                    color = fallbackColor,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    alpha = 0.6f
                )
            }
        }
    }
}
