package com.example.features.assistant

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SilverAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MaxxenWaveformOrb(
    status: AssistantStatus,
    energy: Float,
    modifier: Modifier = Modifier,
    orbSize: Dp = 248.dp,
) {
    val transition = rememberInfiniteTransition(label = "hud_orb")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "outer_angle",
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "inner_angle",
    )
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )
    val breath by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )

    val smoothedEnergy by animateFloatAsState(
        targetValue = energy.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 280f),
        label = "energy_smooth",
    )

    val primaryAccent = when (status) {
        AssistantStatus.LISTENING,
        AssistantStatus.EXECUTING,
        AssistantStatus.SPEAKING,
        -> PureWhite
        AssistantStatus.PROCESSING -> SilverAccent
        AssistantStatus.STANDBY -> SilverAccent
        AssistantStatus.ERROR -> TextSecondary
    }

    val secondaryAccent = when (status) {
        AssistantStatus.LISTENING -> SilverAccent
        AssistantStatus.ERROR -> TextMuted
        else -> Color(0xFF6B6B6B)
    }

    val auraAlpha = when (status) {
        AssistantStatus.LISTENING, AssistantStatus.SPEAKING -> 0.22f + smoothedEnergy * 0.18f
        AssistantStatus.PROCESSING, AssistantStatus.EXECUTING -> 0.16f
        AssistantStatus.ERROR -> 0.08f
        AssistantStatus.STANDBY -> 0.10f + smoothedEnergy * 0.10f
    }

    Box(
        modifier = modifier
            .size(orbSize)
            .semantics { contentDescription = "MAXXENVOICE HUD core status ${status.label}" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(orbSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = (size.minDimension / 2f) * 0.74f

            // Subtle monochrome radial aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryAccent.copy(alpha = auraAlpha),
                        secondaryAccent.copy(alpha = 0.04f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = size.minDimension / 2f,
                ),
                center = center,
                radius = size.minDimension / 2f,
            )

            // Outer rotating segmented HUD telemetry arcs
            val outerArcRadius = baseRadius * 1.18f
            val outerTopLeft = Offset(center.x - outerArcRadius, center.y - outerArcRadius)
            val outerArcSize = Size(outerArcRadius * 2f, outerArcRadius * 2f)
            for (seg in 0 until 4) {
                drawArc(
                    color = primaryAccent.copy(alpha = 0.50f),
                    startAngle = outerAngle + seg * 90f,
                    sweepAngle = 50f,
                    useCenter = false,
                    topLeft = outerTopLeft,
                    size = outerArcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Counter-rotating inner precision ring
            val midRadius = baseRadius * 0.96f
            val midTopLeft = Offset(center.x - midRadius, center.y - midRadius)
            val midSize = Size(midRadius * 2f, midRadius * 2f)
            for (seg in 0 until 8) {
                drawArc(
                    color = secondaryAccent.copy(alpha = 0.55f),
                    startAngle = innerAngle + seg * 45f,
                    sweepAngle = 22f,
                    useCenter = false,
                    topLeft = midTopLeft,
                    size = midSize,
                    style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Reactive circular audio waveform path
            val wavePath = Path()
            val points = 96
            val activeAmplitude = when (status) {
                AssistantStatus.STANDBY -> 1.8.dp.toPx() + smoothedEnergy * 11.dp.toPx()
                AssistantStatus.LISTENING, AssistantStatus.SPEAKING -> 5.5.dp.toPx() + smoothedEnergy * 22.dp.toPx()
                AssistantStatus.PROCESSING, AssistantStatus.EXECUTING -> 8.dp.toPx()
                AssistantStatus.ERROR -> 3.dp.toPx()
            }

            for (i in 0..points) {
                val theta = (i.toFloat() / points) * (2f * PI).toFloat()
                val harmonic = sin(theta * 6f + phase) * 0.55f +
                    cos(theta * 11f - phase * 1.4f) * 0.45f
                val r = baseRadius * 0.80f * breath + harmonic * activeAmplitude
                val x = center.x + r * cos(theta)
                val y = center.y + r * sin(theta)
                if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }
            wavePath.close()

            drawPath(
                path = wavePath,
                brush = Brush.sweepGradient(
                    colors = listOf(primaryAccent, secondaryAccent, primaryAccent),
                    center = center,
                ),
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
            )

            // Inner acoustic radial bars
            val barCount = 36
            val barInnerR = baseRadius * 0.56f
            for (i in 0 until barCount) {
                val theta = (i.toFloat() / barCount) * (2f * PI).toFloat()
                val mod = (sin(theta * 4f + phase * 1.5f) + 1f) * 0.5f
                val barLen = 3.5.dp.toPx() + mod * (5.dp.toPx() + smoothedEnergy * 16.dp.toPx())
                val start = Offset(
                    center.x + barInnerR * cos(theta),
                    center.y + barInnerR * sin(theta),
                )
                val end = Offset(
                    center.x + (barInnerR + barLen) * cos(theta),
                    center.y + (barInnerR + barLen) * sin(theta),
                )
                drawLine(
                    color = primaryAccent.copy(alpha = 0.28f + mod * 0.55f),
                    start = start,
                    end = end,
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = PureWhite,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when (status) {
                    AssistantStatus.STANDBY -> "MAXXEN READY"
                    AssistantStatus.LISTENING -> "VOICE INPUT"
                    AssistantStatus.PROCESSING -> "NEMOTRON"
                    AssistantStatus.EXECUTING -> "AUTOMATING"
                    AssistantStatus.SPEAKING -> "TAP TO STOP"
                    AssistantStatus.ERROR -> "CHECK STATUS"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (status == AssistantStatus.ERROR) PureWhite else TextMuted,
                maxLines = 1,
            )
        }
    }
}
