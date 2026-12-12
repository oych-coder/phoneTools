package com.example.ui.tools.magnetometer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.InternationalOrangeContainer
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Precision Arc Intensity Gauge Bar + Embedded Hero μT Monospace Readout & Earth Background Deviation.
 */
@Composable
fun MagneticArcGaugeStage(
    totalUt: Float,
    thresholdUt: Float,
    earthDeltaUt: Float,
    backgroundStatus: MagneticBackgroundStatus,
    isAboveThreshold: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val gaugeMaxUt = maxOf(220f, thresholdUt * 1.5f)
    val animatedRatio by animateFloatAsState(
        targetValue = (totalUt / gaugeMaxUt).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f),
        label = "magArcRatio"
    )
    val accentColor by animateColorAsState(
        targetValue = if (isAboveThreshold) InternationalOrange else PrecisionBlue,
        animationSpec = tween(durationMillis = 180),
        label = "magArcAccent"
    )

    val statusText = when (backgroundStatus) {
        MagneticBackgroundStatus.ALERT_EXCEEDED ->
            String.format(Locale.US, "强磁/金属警示 · 偏离地磁 %+.0f μT", earthDeltaUt)
        MagneticBackgroundStatus.ELEVATED_OFFSET ->
            String.format(Locale.US, "轻度磁场偏移 · 偏离地磁 %+.0f μT", earthDeltaUt)
        MagneticBackgroundStatus.BELOW_EARTH ->
            String.format(Locale.US, "低于背景场 · 偏离地磁 %+.0f μT", earthDeltaUt)
        MagneticBackgroundStatus.NORMAL_EARTH ->
            String.format(Locale.US, "正常地球背景 (45~55 μT) · %+.0f μT", earthDeltaUt)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (compact) 136.dp else 188.dp)
            .testTag("mag_arc_gauge"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = if (compact) 11.dp.toPx() else 14.dp.toPx()
            val arcDiameter = minOf(size.width - 44.dp.toPx(), size.height * 1.62f)
            val radius = arcDiameter / 2f
            val center = Offset(size.width / 2f, size.height * 0.72f)
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(arcDiameter, arcDiameter)

            val startAngle = 172f
            val totalSweep = 196f

            // Base dark recessed arc track
            drawArc(
                color = SurfaceControl,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Subtle Earth normal background band (45~55 μT) along track
            val earthStartFrac = (MagnetometerUiState.EARTH_BASELINE_LOW_UT / gaugeMaxUt).coerceIn(0f, 1f)
            val earthEndFrac = (MagnetometerUiState.EARTH_BASELINE_HIGH_UT / gaugeMaxUt).coerceIn(0f, 1f)
            drawArc(
                color = TextNeutralGray.copy(alpha = 0.35f),
                startAngle = startAngle + earthStartFrac * totalSweep,
                sweepAngle = (earthEndFrac - earthStartFrac) * totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Butt)
            )

            // Active dynamic intensity progress arc
            val activeSweep = (animatedRatio * totalSweep).coerceAtLeast(1.5f)
            drawArc(
                brush = Brush.sweepGradient(
                    0.0f to accentColor.copy(alpha = 0.7f),
                    0.5f to accentColor,
                    1.0f to accentColor
                ),
                startAngle = startAngle,
                sweepAngle = activeSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Threshold marker tick on the arc rim
            val threshFrac = (thresholdUt / gaugeMaxUt).coerceIn(0f, 1f)
            val threshDeg = startAngle + threshFrac * totalSweep
            val threshRad = threshDeg * (PI / 180.0)
            val innerTickR = radius - strokePx * 0.78f
            val outerTickR = radius + strokePx * 0.78f
            drawLine(
                color = InternationalOrange,
                start = Offset(
                    center.x + (innerTickR * cos(threshRad)).toFloat(),
                    center.y + (innerTickR * sin(threshRad)).toFloat()
                ),
                end = Offset(
                    center.x + (outerTickR * cos(threshRad)).toFloat(),
                    center.y + (outerTickR * sin(threshRad)).toFloat()
                ),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Live glowing arc tip dot
            val tipDeg = startAngle + activeSweep
            val tipRad = tipDeg * (PI / 180.0)
            val tipCenter = Offset(
                center.x + (radius * cos(tipRad)).toFloat(),
                center.y + (radius * sin(tipRad)).toFloat()
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.32f),
                radius = 10.dp.toPx(),
                center = tipCenter
            )
            drawCircle(
                color = TextPureWhite,
                radius = 4.dp.toPx(),
                center = tipCenter
            )
        }

        // Centered Hero Monospace Total Magnetic Flux Readout + Earth Offset Badge
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (compact) 2.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.testTag("mag_hero_readout")
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f", totalUt),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (compact) 36.sp else 50.sp,
                        lineHeight = if (compact) 40.sp else 56.sp
                    ),
                    color = if (isAboveThreshold) InternationalOrange else TextPureWhite
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "μT",
                    style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge).copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                    ),
                    color = if (isAboveThreshold) InternationalOrange else TextNeutralGray,
                    modifier = Modifier.padding(bottom = if (compact) 4.dp else 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (isAboveThreshold) InternationalOrangeContainer else SurfaceCard)
                    .border(
                        0.7.dp,
                        if (isAboveThreshold) InternationalOrange.copy(alpha = 0.45f) else SurfaceBorder,
                        RoundedCornerShape(50)
                    )
                    .padding(horizontal = 10.dp, vertical = if (compact) 3.dp else 5.dp)
                    .testTag("mag_earth_status_badge")
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (isAboveThreshold) InternationalOrange else TextNeutralGray,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Real-Time Magnetic Intensity Curve Card with dashed threshold reference line and smooth orange alert transition.
 */
@Composable
fun MagneticIntensityCurveCard(
    samples: List<Float>,
    thresholdUt: Float,
    peakUt: Float,
    isAboveThreshold: Boolean,
    modifier: Modifier = Modifier
) {
    val curveColor by animateColorAsState(
        targetValue = if (isAboveThreshold) InternationalOrange else PrecisionBlue,
        animationSpec = tween(durationMillis = 180),
        label = "magCurveColor"
    )

    val observedMax = samples.maxOrNull() ?: 60f
    val scaleMax = maxOf(thresholdUt * 1.25f, ceil((observedMax * 1.15f) / 10f) * 10f, 120f)

    FlatInstrumentCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = SurfaceCard,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "磁场强度实时曲线 (μT)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = TextPureWhite
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = String.format(Locale.US, "报警线 %.0f μT · 峰值 %.1f μT", thresholdUt, peakUt),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isAboveThreshold) InternationalOrange else TextMutedGray
                )
            }
            Text(
                text = "地磁 50 μT",
                style = MaterialTheme.typography.labelSmall,
                color = TextMutedGray
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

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
                    text = "等待实时磁通量采样...",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMutedGray,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("mag_curve_canvas")
                ) {
                    val w = size.width
                    val h = size.height
                    val stepX = w / (samples.size - 1).coerceAtLeast(1)

                    // Subtle horizontal grid lines
                    for (i in 0..3) {
                        val y = h * (i / 3f)
                        drawLine(
                            color = SurfaceDivider.copy(alpha = 0.35f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f
                        )
                    }

                    // Earth 50 μT reference subtle dotted line
                    val earthY = h - (MagnetometerUiState.EARTH_BASELINE_CENTER_UT / scaleMax).coerceIn(0f, 1f) * h
                    drawLine(
                        color = TextNeutralGray.copy(alpha = 0.35f),
                        start = Offset(0f, earthY),
                        end = Offset(w, earthY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 7f), 0f)
                    )

                    // Custom threshold dashed alert line
                    val threshY = h - (thresholdUt / scaleMax).coerceIn(0f, 1f) * h
                    drawLine(
                        color = InternationalOrange.copy(alpha = 0.7f),
                        start = Offset(0f, threshY),
                        end = Offset(w, threshY),
                        strokeWidth = 1.3.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )

                    // Magnetic intensity curve + vertical gradient fill
                    val linePath = Path()
                    val fillPath = Path()
                    var lastX = 0f
                    var lastY = h

                    samples.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val normY = (value / scaleMax).coerceIn(0f, 1f)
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
                                curveColor.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )

                    drawPath(
                        path = linePath,
                        color = curveColor,
                        style = Stroke(
                            width = 2.4.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Live dot
                    drawCircle(
                        color = curveColor.copy(alpha = 0.32f),
                        radius = 6.5.dp.toPx(),
                        center = Offset(lastX, lastY)
                    )
                    drawCircle(
                        color = curveColor,
                        radius = 3.5.dp.toPx(),
                        center = Offset(lastX, lastY)
                    )
                }

                Text(
                    text = String.format(Locale.US, "%.0f μT", scaleMax),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }
    }
}
