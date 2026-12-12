package com.example.ui.tools.vibrometer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.theme.ChartSeriesMistTeal
import com.example.ui.theme.ChartSeriesMutedSand
import com.example.ui.theme.ChartSeriesSteelBlue
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

@Composable
fun VibrometerWaveformCard(
    samples: List<VibrometerSample>,
    isStrongVibration: Boolean,
    showThreeAxisOverlay: Boolean,
    onToggleThreeAxis: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val mainCurveColor by animateColorAsState(
        targetValue = if (isStrongVibration) InternationalOrange else PrecisionBlue,
        animationSpec = tween(durationMillis = 200),
        label = "vibroCurveColor"
    )

    // Dynamic upper scale with smooth ceiling (minimum 4.5 m/s² so strong threshold 3.5 is always visible)
    val observedMax = samples.maxOfOrNull { s ->
        if (showThreeAxisOverlay) {
            maxOf(s.totalMs2, abs(s.xMs2), abs(s.yMs2), abs(s.zMs2))
        } else {
            s.totalMs2
        }
    } ?: 0f
    val scaleMax = maxOf(4.5f, ceil((observedMax * 1.25f) * 2f) / 2f)

    FlatInstrumentCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = SurfaceCard,
        contentPadding = 16.dp
    ) {
        // Card Header: Title + Legend + One-Tap 3-Axis Overlay Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "实时合成振幅波形 (m/s²)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = TextPureWhite
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AxisLegendDot(color = mainCurveColor, label = "|a| 合成")
                    if (showThreeAxisOverlay) {
                        AxisLegendDot(color = ChartSeriesSteelBlue, label = "X")
                        AxisLegendDot(color = ChartSeriesMistTeal, label = "Y")
                        AxisLegendDot(color = ChartSeriesMutedSand, label = "Z")
                    } else {
                        Text(
                            text = "强震线 ${String.format(Locale.US, "%.1f", VibrometerViewModel.STRONG_VIBRATION_THRESHOLD_MS2)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMutedGray
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (showThreeAxisOverlay) PrecisionBlue else SurfaceControl)
                    .border(
                        0.7.dp,
                        if (showThreeAxisOverlay) Color.Transparent else SurfaceBorder,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleThreeAxis()
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("vibro_three_axis_toggle")
            ) {
                Text(
                    text = stringResource(R.string.vibro_three_axis_toggle),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (showThreeAxisOverlay) OnPrecisionBlue else TextNeutralGray
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Oscilloscope Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceRecessed)
                .border(0.7.dp, SurfaceBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            if (samples.size < 2) {
                Text(
                    text = "正在采样实时线性加速度...",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMutedGray,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("vibro_waveform_canvas")
                ) {
                    val w = size.width
                    val h = size.height
                    val count = samples.size
                    val stepX = w / (count - 1).coerceAtLeast(1)

                    // Subtle oscilloscope horizontal & vertical grid lines
                    val horizontalLines = 4
                    for (i in 0..horizontalLines) {
                        val y = h * (i.toFloat() / horizontalLines)
                        drawLine(
                            color = SurfaceDivider.copy(alpha = if (i == horizontalLines) 0.7f else 0.35f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f
                        )
                    }
                    val verticalLines = 5
                    for (i in 1 until verticalLines) {
                        val x = w * (i.toFloat() / verticalLines)
                        drawLine(
                            color = SurfaceDivider.copy(alpha = 0.25f),
                            start = Offset(x, 0f),
                            end = Offset(x, h),
                            strokeWidth = 1f
                        )
                    }

                    // Dashed strong-vibration threshold line (3.5 m/s²)
                    val thresholdNorm = (VibrometerViewModel.STRONG_VIBRATION_THRESHOLD_MS2 / scaleMax).coerceIn(0f, 1f)
                    val thresholdY = h - thresholdNorm * h
                    drawLine(
                        color = InternationalOrange.copy(alpha = 0.55f),
                        start = Offset(0f, thresholdY),
                        end = Offset(w, thresholdY),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )

                    // Optional low-saturation X / Y / Z three-axis overlay curves (absolute amplitude mapped cleanly)
                    if (showThreeAxisOverlay) {
                        drawAxisSeries(
                            samples = samples,
                            selector = { abs(it.xMs2) },
                            scaleMax = scaleMax,
                            stepX = stepX,
                            height = h,
                            color = ChartSeriesSteelBlue.copy(alpha = 0.72f),
                            strokeWidthPx = 1.4.dp.toPx()
                        )
                        drawAxisSeries(
                            samples = samples,
                            selector = { abs(it.yMs2) },
                            scaleMax = scaleMax,
                            stepX = stepX,
                            height = h,
                            color = ChartSeriesMistTeal.copy(alpha = 0.72f),
                            strokeWidthPx = 1.4.dp.toPx()
                        )
                        drawAxisSeries(
                            samples = samples,
                            selector = { abs(it.zMs2) },
                            scaleMax = scaleMax,
                            stepX = stepX,
                            height = h,
                            color = ChartSeriesMutedSand.copy(alpha = 0.72f),
                            strokeWidthPx = 1.4.dp.toPx()
                        )
                    }

                    // Primary resultant amplitude curve + vertical gradient fill
                    val linePath = Path()
                    val fillPath = Path()
                    var lastX = 0f
                    var lastY = h

                    samples.forEachIndexed { idx, sample ->
                        val x = idx * stepX
                        val normY = (sample.totalMs2 / scaleMax).coerceIn(0f, 1f)
                        val y = h - normY * h
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                        lastX = x
                        lastY = y
                    }
                    fillPath.lineTo(lastX, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                mainCurveColor.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )

                    drawPath(
                        path = linePath,
                        color = mainCurveColor,
                        style = Stroke(
                            width = 2.4.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Live waveform head beacon
                    drawCircle(
                        color = mainCurveColor.copy(alpha = 0.30f),
                        radius = 7.dp.toPx(),
                        center = Offset(lastX, lastY)
                    )
                    drawCircle(
                        color = mainCurveColor,
                        radius = 3.5.dp.toPx(),
                        center = Offset(lastX, lastY)
                    )
                }

                // Minimal mono scale markers inside top-right & bottom-right corners
                Text(
                    text = String.format(Locale.US, "%.1f m/s²", scaleMax),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
                Text(
                    text = "0.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAxisSeries(
    samples: List<VibrometerSample>,
    selector: (VibrometerSample) -> Float,
    scaleMax: Float,
    stepX: Float,
    height: Float,
    color: Color,
    strokeWidthPx: Float
) {
    val path = Path()
    samples.forEachIndexed { idx, sample ->
        val x = idx * stepX
        val normY = (selector(sample) / scaleMax).coerceIn(0f, 1f)
        val y = height - normY * height
        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

@Composable
private fun AxisLegendDot(
    color: Color,
    label: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextNeutralGray
        )
    }
}
