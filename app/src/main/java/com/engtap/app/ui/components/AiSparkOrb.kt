package com.engtap.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

enum class SparkMood {
    IDLE,
    THINKING,
    CELEBRATE
}

/**
 * Gemini-inspired living AI Spark / Orb companion drawn purely with Compose Canvas.
 * Replaces animal mascots with an expressive glowing orb + 4-point spark + orbiting sparkles.
 */
@Composable
fun AiSparkOrb(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    mood: SparkMood = SparkMood.IDLE
) {
    val infinite = rememberInfiniteTransition(label = "ai_spark_orb")

    val rotationDuration = when (mood) {
        SparkMood.IDLE -> 6500
        SparkMood.THINKING -> 2600
        SparkMood.CELEBRATE -> 2200
    }
    val pulseDuration = when (mood) {
        SparkMood.IDLE -> 2400
        SparkMood.THINKING -> 1100
        SparkMood.CELEBRATE -> 750
    }

    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(rotationDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_rotation"
    )
    val breathe by infinite.animateFloat(
        initialValue = if (mood == SparkMood.CELEBRATE) 0.92f else 0.95f,
        targetValue = if (mood == SparkMood.CELEBRATE) 1.09f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(pulseDuration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breathe"
    )

    val sweepColors = when (mood) {
        SparkMood.IDLE -> listOf(
            Color(0xFF22C55E),
            Color(0xFF38BDF8),
            Color(0xFFA78BFA),
            Color(0xFF22C55E)
        )
        SparkMood.THINKING -> listOf(
            Color(0xFFA78BFA),
            Color(0xFF38BDF8),
            Color(0xFFEC4899),
            Color(0xFFA78BFA)
        )
        SparkMood.CELEBRATE -> listOf(
            Color(0xFFF59E0B),
            Color(0xFF22C55E),
            Color(0xFF38BDF8),
            Color(0xFFF59E0B)
        )
    }

    val glowColor = when (mood) {
        SparkMood.IDLE -> Color(0xFF22C55E)
        SparkMood.THINKING -> Color(0xFFA78BFA)
        SparkMood.CELEBRATE -> Color(0xFFF59E0B)
    }

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val maxR = minOf(cx, cy)

        // Outer ambient halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.40f),
                    Color(0xFF38BDF8).copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = maxR * breathe
            ),
            radius = maxR * breathe,
            center = Offset(cx, cy)
        )

        // Rotating gradient core sphere
        val coreR = maxR * 0.62f * breathe
        rotate(degrees = angle, pivot = Offset(cx, cy)) {
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = sweepColors,
                    center = Offset(cx, cy)
                ),
                radius = coreR,
                center = Offset(cx, cy)
            )
        }

        // Subtle dark inner depth ring for glassy dimension
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x33FFFFFF),
                    Color(0x550E1116)
                ),
                center = Offset(cx - coreR * 0.25f, cy - coreR * 0.25f),
                radius = coreR * 1.15f
            ),
            radius = coreR * 0.88f,
            center = Offset(cx, cy)
        )

        // Crisp 4-point animated spark silhouette inside core
        val sparkR = coreR * 0.58f
        val inner = sparkR * 0.28f
        val sparkPath = Path().apply {
            moveTo(cx, cy - sparkR)
            quadraticTo(cx + inner, cy - inner, cx + sparkR, cy)
            quadraticTo(cx + inner, cy + inner, cx, cy + sparkR)
            quadraticTo(cx - inner, cy + inner, cx - sparkR, cy)
            quadraticTo(cx - inner, cy - inner, cx, cy - sparkR)
            close()
        }
        drawPath(path = sparkPath, color = Color.White.copy(alpha = 0.96f))

        // Orbiting micro-sparkles
        val orbitR = maxR * 0.82f
        val rad1 = Math.toRadians(angle.toDouble())
        val rad2 = Math.toRadians((angle + 185f).toDouble())
        drawCircle(
            color = Color(0xFFBAE6FD),
            radius = maxR * 0.065f,
            center = Offset(cx + (orbitR * cos(rad1)).toFloat(), cy + (orbitR * sin(rad1)).toFloat())
        )
        drawCircle(
            color = Color(0xFFDDD6FE),
            radius = maxR * 0.048f,
            center = Offset(cx + (orbitR * 0.88f * cos(rad2)).toFloat(), cy + (orbitR * 0.88f * sin(rad2)).toFloat())
        )
    }
}
