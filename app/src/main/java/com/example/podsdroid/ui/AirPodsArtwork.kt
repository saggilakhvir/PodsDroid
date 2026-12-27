package com.example.podsdroid.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.podsdroid.AirPodsFormFactor
import com.example.podsdroid.NoiseMode

@Composable
fun AirPodGlyph(
    isLeft: Boolean,
    formFactor: AirPodsFormFactor,
    tint: Color,
    accent: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sx = if (isLeft) 1f else -1f
        scale(scaleX = sx, scaleY = 1f, pivot = Offset(w / 2f, h / 2f)) {
            when (formFactor) {
                AirPodsFormFactor.MAX -> {
                    // Minimal over-ear headphone silhouette
                    val stroke = Stroke(width = w * 0.1f, cap = StrokeCap.Round)
                    drawArc(
                        color = tint,
                        startAngle = 190f,
                        sweepAngle = 160f,
                        useCenter = false,
                        topLeft = Offset(w * 0.16f, h * 0.14f),
                        size = Size(w * 0.68f, h * 0.66f),
                        style = stroke,
                    )
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.10f, h * 0.44f),
                        size = Size(w * 0.22f, h * 0.36f),
                        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                    )
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.68f, h * 0.44f),
                        size = Size(w * 0.22f, h * 0.36f),
                        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                    )
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(w * 0.19f, h * 0.49f),
                        size = Size(w * 0.06f, h * 0.26f),
                        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                    )
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(w * 0.75f, h * 0.49f),
                        size = Size(w * 0.06f, h * 0.26f),
                        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                    )
                }
                else -> {
                    val stemWidth = if (formFactor == AirPodsFormFactor.PRO) w * 0.17f else w * 0.15f
                    val stemTop = h * 0.38f
                    val stemHeight = if (formFactor == AirPodsFormFactor.PRO) h * 0.46f else h * 0.50f
                    // Stem
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.54f, stemTop),
                        size = Size(stemWidth, stemHeight),
                        cornerRadius = CornerRadius(stemWidth / 2f, stemWidth / 2f),
                    )
                    // Pod head
                    drawOval(
                        color = tint,
                        topLeft = Offset(w * 0.22f, h * 0.16f),
                        size = Size(w * 0.52f, h * 0.36f),
                    )
                    // Ear tip for Pro / ANC style
                    if (formFactor == AirPodsFormFactor.PRO) {
                        drawOval(
                            color = tint.copy(alpha = 0.85f),
                            topLeft = Offset(w * 0.16f, h * 0.22f),
                            size = Size(w * 0.18f, h * 0.22f),
                        )
                    }
                    // Acoustic vent / grille detail
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(w * 0.44f, h * 0.26f),
                        size = Size(w * 0.16f, h * 0.07f),
                        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                    )
                    // Small black vent dot on stem
                    drawCircle(
                        color = accent,
                        radius = w * 0.032f,
                        center = Offset(w * 0.54f + stemWidth * 0.5f, h * 0.72f),
                    )
                }
            }
        }
    }
}

@Composable
fun ChargingCaseGlyph(
    tint: Color,
    accent: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ledColor: Color = PodsColors.Emerald,
    isWideProCase: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bodyW = if (isWideProCase) w * 0.78f else w * 0.60f
        val bodyH = if (isWideProCase) h * 0.58f else h * 0.66f
        val left = (w - bodyW) / 2f
        val top = (h - bodyH) / 2f
        val radius = bodyH * 0.32f

        drawRoundRect(
            color = tint,
            topLeft = Offset(left, top),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(radius, radius),
        )
        // Lid seam
        val seamY = top + bodyH * 0.36f
        drawLine(
            color = accent,
            start = Offset(left + w * 0.02f, seamY),
            end = Offset(left + bodyW - w * 0.02f, seamY),
            strokeWidth = (h * 0.035f).coerceAtLeast(2f),
        )
        // Status LED
        drawCircle(
            color = ledColor,
            radius = (w * 0.038f).coerceAtLeast(2.2f),
            center = Offset(w / 2f, top + bodyH * 0.56f),
        )
    }
}

@Composable
fun BatteryRing(
    level: Int?,
    color: Color,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ringSize: Dp = 76.dp,
    strokeWidth: Dp = 6.dp,
    content: @Composable () -> Unit,
) {
    val targetSweep = if (level != null) (level.coerceIn(0, 100) / 100f) * 360f else 0f
    val animatedSweep by animateFloatAsState(
        targetValue = targetSweep,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "batterySweep",
    )

    Box(
        modifier = Modifier.size(ringSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(ringSize)) {
            val px = strokeWidth.toPx()
            val inset = px / 2f
            val arcSize = Size(size.width - px, size.height - px)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = px, cap = StrokeCap.Round),
            )
            if (animatedSweep > 0.5f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = px, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}

@Composable
fun BoltGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.58f, h * 0.05f)
            lineTo(w * 0.16f, h * 0.54f)
            lineTo(w * 0.48f, h * 0.54f)
            lineTo(w * 0.38f, h * 0.95f)
            lineTo(w * 0.84f, h * 0.44f)
            lineTo(w * 0.52f, h * 0.44f)
            close()
        }
        drawPath(path, color = color)
    }
}

@Composable
fun SignalBars(rssi: Int, activeColor: Color, modifier: Modifier = Modifier) {
    val bars = when {
        rssi >= -55 -> 4
        rssi >= -65 -> 3
        rssi >= -72 -> 2
        rssi > -90 -> 1
        else -> 0
    }
    val inactive = activeColor.copy(alpha = 0.22f)
    Canvas(modifier = modifier) {
        val count = 4
        val gap = size.width * 0.10f
        val barW = (size.width - gap * (count - 1)) / count
        for (i in 0 until count) {
            val frac = (i + 1) / count.toFloat()
            val bh = size.height * (0.30f + 0.70f * frac)
            val x = i * (barW + gap)
            drawRoundRect(
                color = if (i < bars) activeColor else inactive,
                topLeft = Offset(x, size.height - bh),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

@Composable
fun NoiseModeGlyph(mode: NoiseMode, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = (w * 0.11f).coerceAtLeast(2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (mode) {
            NoiseMode.OFF -> {
                drawCircle(color = color, radius = w * 0.32f, center = Offset(w / 2f, h / 2f), style = stroke)
                drawLine(color = color, start = Offset(w * 0.26f, h * 0.74f), end = Offset(w * 0.74f, h * 0.26f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            NoiseMode.ANC -> {
                // Shield / quiet center with damped waves
                drawCircle(color = color, radius = w * 0.14f, center = Offset(w / 2f, h / 2f))
                drawArc(color = color, startAngle = 140f, sweepAngle = 80f, useCenter = false, topLeft = Offset(w * 0.18f, h * 0.18f), size = Size(w * 0.64f, h * 0.64f), style = stroke)
                drawArc(color = color, startAngle = -40f, sweepAngle = 80f, useCenter = false, topLeft = Offset(w * 0.18f, h * 0.18f), size = Size(w * 0.64f, h * 0.64f), style = stroke)
            }
            NoiseMode.TRANSPARENCY -> {
                // Expanding open sound waves
                drawCircle(color = color, radius = w * 0.11f, center = Offset(w * 0.24f, h / 2f))
                drawArc(color = color, startAngle = -55f, sweepAngle = 110f, useCenter = false, topLeft = Offset(w * 0.16f, h * 0.24f), size = Size(w * 0.42f, h * 0.52f), style = stroke)
                drawArc(color = color, startAngle = -55f, sweepAngle = 110f, useCenter = false, topLeft = Offset(w * 0.22f, h * 0.10f), size = Size(w * 0.64f, h * 0.80f), style = stroke)
            }
            NoiseMode.ADAPTIVE -> {
                // Balanced adaptive waveform
                val path = Path().apply {
                    moveTo(w * 0.12f, h * 0.52f)
                    cubicTo(w * 0.28f, h * 0.12f, w * 0.40f, h * 0.90f, w * 0.54f, h * 0.48f)
                    cubicTo(w * 0.66f, h * 0.18f, w * 0.78f, h * 0.76f, w * 0.88f, h * 0.46f)
                }
                drawPath(path, color = color, style = stroke)
            }
        }
    }
}

@Composable
fun RadarPulse(
    color: Color,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "radar")
    val p1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulse1",
    )
    val p2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, delayMillis = 1100, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulse2",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val maxR = size.minDimension / 2f
            if (isActive) {
                drawCircle(
                    color = color.copy(alpha = (1f - p1) * 0.35f),
                    radius = maxR * (0.28f + 0.72f * p1),
                    style = Stroke(width = 3f),
                )
                drawCircle(
                    color = color.copy(alpha = (1f - p2) * 0.35f),
                    radius = maxR * (0.28f + 0.72f * p2),
                    style = Stroke(width = 3f),
                )
            }
            drawCircle(
                color = color.copy(alpha = 0.14f),
                radius = maxR * 0.34f,
            )
        }
        AirPodGlyph(
            isLeft = true,
            formFactor = AirPodsFormFactor.PRO,
            tint = color,
            modifier = Modifier.size(44.dp),
        )
    }
}

@Composable
fun NavIconGlyph(tabIndex: Int, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = (w * 0.09f).coerceAtLeast(2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tabIndex) {
            0 -> {
                // Overview: rounded pods/battery card grid
                drawRoundRect(color, Offset(w * 0.12f, h * 0.14f), Size(w * 0.32f, h * 0.32f), CornerRadius(w * 0.08f), style = stroke)
                drawRoundRect(color, Offset(w * 0.56f, h * 0.14f), Size(w * 0.32f, h * 0.32f), CornerRadius(w * 0.08f), style = stroke)
                drawRoundRect(color, Offset(w * 0.12f, h * 0.56f), Size(w * 0.76f, h * 0.30f), CornerRadius(w * 0.08f), style = stroke)
            }
            1 -> {
                // Controls: sliders
                val ys = listOf(h * 0.28f, h * 0.52f, h * 0.76f)
                val xs = listOf(w * 0.36f, w * 0.66f, w * 0.44f)
                ys.forEachIndexed { idx, y ->
                    drawLine(color, Offset(w * 0.12f, y), Offset(w * 0.88f, y), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    drawCircle(color, radius = w * 0.09f, center = Offset(xs[idx], y))
                }
            }
            else -> {
                // Diagnostics: terminal / pulse line
                drawRoundRect(color, Offset(w * 0.10f, h * 0.16f), Size(w * 0.80f, h * 0.68f), CornerRadius(w * 0.12f), style = stroke)
                val path = Path().apply {
                    moveTo(w * 0.22f, h * 0.52f)
                    lineTo(w * 0.36f, h * 0.52f)
                    lineTo(w * 0.45f, h * 0.32f)
                    lineTo(w * 0.56f, h * 0.68f)
                    lineTo(w * 0.64f, h * 0.52f)
                    lineTo(w * 0.78f, h * 0.52f)
                }
                drawPath(path, color = color, style = stroke)
            }
        }
    }
}
