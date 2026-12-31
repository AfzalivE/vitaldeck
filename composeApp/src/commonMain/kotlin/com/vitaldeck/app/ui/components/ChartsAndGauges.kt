package com.vitaldeck.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vitaldeck.app.domain.model.SleepStageSegment
import com.vitaldeck.app.domain.model.SleepStageType
import com.vitaldeck.app.domain.model.TrendPoint
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

/**
 * Garmin Training Readiness & Google Daily Readiness inspired 240-degree radial arc gauge.
 */
@Composable
fun ReadinessArcGauge(
    score: Int,
    label: String,
    accentColor: Color,
    secondaryColor: Color,
    size: Dp = 124.dp,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    val progress = (score.coerceIn(0, 100) / 100f)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeWidth = size.toPx() * 0.11f
            val inset = strokeWidth / 2f + 4f
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Background track
            drawArc(
                color = tokens.cardElevated,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Progress arc with smooth linear gradient (avoids 0-degree sweep seam)
            drawArc(
                brush = Brush.linearGradient(
                    colors = listOf(secondaryColor, accentColor)
                ),
                startAngle = 150f,
                sweepAngle = 240f * progress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = score.toString(),
                style = MaterialTheme.typography.headlineLarge,
                color = tokens.textPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Apple Health & Apple Watch inspired triple concentric rounded-cap activity rings.
 */
@Composable
fun ActivityRingsGraphic(
    moveProgress: Float,
    exerciseProgress: Float,
    stepsProgress: Float,
    size: Dp = 112.dp,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current

    Canvas(modifier = modifier.size(size)) {
        val strokeWidth = size.toPx() * 0.105f
        val gap = strokeWidth * 0.34f
        val rings = listOf(
            Triple(moveProgress.coerceIn(0.03f, 1.0f), tokens.moveRingColor, 0),
            Triple(exerciseProgress.coerceIn(0.03f, 1.0f), tokens.exerciseRingColor, 1),
            Triple(stepsProgress.coerceIn(0.03f, 1.0f), tokens.stepsRingColor, 2)
        )

        rings.forEach { (progress, color, index) ->
            val offset = strokeWidth / 2f + index * (strokeWidth + gap)
            val diameter = this.size.minDimension - offset * 2f
            if (diameter > 8f) {
                val topLeft = Offset(offset, offset)
                val ringSize = Size(diameter, diameter)
                drawArc(
                    color = color.copy(alpha = 0.2f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = ringSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = ringSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }
    }
}

/**
 * Smooth intraday line chart with soft area fill (Heart Rate, HRV, Body Battery).
 */
@Composable
fun SmoothTrendLineChart(
    points: List<TrendPoint>,
    lineColor: Color,
    height: Dp = 76.dp,
    showLabels: Boolean = true,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    if (points.size < 2) {
        Box(
            modifier = modifier.fillMaxWidth().height(height),
            contentAlignment = Alignment.Center
        ) {
            Text("No samples yet", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
        }
        return
    }

    val minVal = points.minOf { it.value }
    val maxVal = points.maxOf { it.value }
    val span = (maxVal - minVal).coerceAtLeast(1.0)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(height)) {
            val padTop = 8f
            val padBottom = 8f
            val chartHeight = (size.height - padTop - padBottom).coerceAtLeast(1f)
            val stepX = size.width / (points.size - 1).coerceAtLeast(1)

            val coords = points.mapIndexed { idx, pt ->
                val normY = ((pt.value - minVal) / span).toFloat()
                Offset(
                    x = idx * stepX,
                    y = padTop + chartHeight * (1f - normY)
                )
            }

            // Subtle reference gridlines
            listOf(0.25f, 0.75f).forEach { frac ->
                val y = padTop + chartHeight * frac
                drawLine(
                    color = tokens.cardBorder.copy(alpha = 0.4f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val curr = coords[i]
                    val cx = (prev.x + curr.x) / 2f
                    cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, size.height)
                lineTo(coords.first().x, size.height)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
                )
            )

            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Highlight latest sample point
            val last = coords.last()
            drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = last)
            drawCircle(color = tokens.cardBackground, radius = 2.dp.toPx(), center = last)
        }

        if (showLabels) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(points.first().label, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                Text(points[points.size / 2].label, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                Text(points.last().label, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
            }
        }
    }
}

/**
 * Multi-bar trend chart (7-day Steps, Hourly Stress, Weekly Cardio Load).
 */
@Composable
fun BarTrendChart(
    points: List<TrendPoint>,
    barColor: Color,
    highlightLastBar: Boolean = true,
    goalLineValue: Double? = null,
    height: Dp = 74.dp,
    colorForValue: ((Double) -> Color)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    if (points.isEmpty()) return

    val maxVal = maxOf(
        points.maxOf { it.value },
        goalLineValue ?: 0.0,
        1.0
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(height)) {
            val slotWidth = size.width / points.size
            val barWidth = (slotWidth * 0.56f).coerceAtMost(24.dp.toPx())

            if (goalLineValue != null && goalLineValue > 0) {
                val goalY = size.height * (1f - (goalLineValue / maxVal).toFloat().coerceIn(0f, 1f))
                drawLine(
                    color = tokens.textMuted.copy(alpha = 0.45f),
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            points.forEachIndexed { idx, pt ->
                val ratio = (pt.value / maxVal).toFloat().coerceIn(0.05f, 1f)
                val barHeight = size.height * ratio
                val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                val top = size.height - barHeight
                val resolvedColor = colorForValue?.invoke(pt.value) ?: when {
                    highlightLastBar && idx == points.lastIndex -> barColor
                    else -> barColor.copy(alpha = 0.5f)
                }
                drawRoundRect(
                    color = resolvedColor,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        val axisLabels = if (points.size <= 7) {
            points.map { it.label.take(3) }
        } else {
            val tickCount = 5
            val step = (points.lastIndex.toFloat() / (tickCount - 1)).coerceAtLeast(1f)
            (0 until tickCount).map { slot ->
                val idx = (slot * step).toInt().coerceIn(0, points.lastIndex)
                points[idx].label.take(3)
            }.distinct()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            axisLabels.forEach { lbl ->
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Sleep stage hypnogram timeline bar showing Deep / REM / Light / Awake intervals.
 */
@Composable
fun SleepStagesTimeline(
    stages: List<SleepStageSegment>,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    val total = stages.sumOf { it.durationMinutes }.coerceAtLeast(1)

    val deepColor = tokens.sleepColor
    val remColor = tokens.spo2Color
    val lightColor = tokens.sleepColor.copy(alpha = 0.45f)
    val awakeColor = tokens.stressMedColor

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tokens.cardElevated)
    ) {
        stages.forEach { segment ->
            val weight = (segment.durationMinutes.toFloat() / total.toFloat()).coerceAtLeast(0.01f)
            val color = when (segment.stage) {
                SleepStageType.DEEP -> deepColor
                SleepStageType.REM -> remColor
                SleepStageType.LIGHT -> lightColor
                SleepStageType.AWAKE -> awakeColor
            }
            Box(
                modifier = Modifier
                    .weight(weight)
                    .height(22.dp)
                    .background(color)
            )
        }
    }
}

/**
 * Google Health Cardio Load target-zone progress indicator.
 */
@Composable
fun CardioLoadZoneBar(
    current: Int,
    targetMin: Int,
    targetMax: Int,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    val maxScale = maxOf(targetMax * 1.35f, current * 1.1f, 120f)
    val minFrac = (targetMin / maxScale).coerceIn(0.1f, 0.8f)
    val maxFrac = (targetMax / maxScale).coerceIn(minFrac + 0.1f, 0.92f)
    val markerFrac = (current / maxScale).coerceIn(0.02f, 0.98f)

    Canvas(modifier = modifier.fillMaxWidth().height(20.dp)) {
        val barH = 10.dp.toPx()
        val barTop = (size.height - barH) / 2f

        // Base track
        drawRoundRect(
            color = tokens.cardElevated,
            topLeft = Offset(0f, barTop),
            size = Size(size.width, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
        )

        // Optimal target zone highlight
        val zoneLeft = size.width * minFrac
        val zoneWidth = size.width * (maxFrac - minFrac)
        drawRoundRect(
            color = tokens.readinessColor.copy(alpha = 0.45f),
            topLeft = Offset(zoneLeft, barTop),
            size = Size(zoneWidth, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
        )

        // Current load marker
        val markerX = size.width * markerFrac
        drawCircle(
            color = tokens.cardioLoadColor,
            radius = 7.dp.toPx(),
            center = Offset(markerX, size.height / 2f)
        )
        drawCircle(
            color = tokens.cardBackground,
            radius = 3.dp.toPx(),
            center = Offset(markerX, size.height / 2f)
        )
    }
}

/**
 * Horizontal pill bar with progress fill (Body Battery, Steps compact, Hydration).
 */
@Composable
fun MetricProgressBar(
    progress: Float,
    color: Color,
    height: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(tokens.cardElevated)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(height)
                .clip(RoundedCornerShape(height / 2))
                .background(color)
        )
    }
}
