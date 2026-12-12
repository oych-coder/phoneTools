package com.example.ui.tools.gnss

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OledBlack
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SkyPlotCanvas(
    satellites: List<SatelliteInfo>,
    plotSize: Dp,
    modifier: Modifier = Modifier
) {
    val labelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
    }

    val cardinalPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            color = TextNeutralGray.toArgb()
        }
    }

    Canvas(modifier = modifier.size(plotSize)) {
        val diameter = size.minDimension
        val radius = diameter * 0.43f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Recessed instrument inner disc
        drawCircle(
            color = SurfaceRecessed,
            radius = radius,
            center = center
        )

        // Elevation rings: 0° (outer horizon), 30°, 60°
        val ringFractions = listOf(1.0f, 2f / 3f, 1f / 3f)
        ringFractions.forEachIndexed { idx, frac ->
            drawCircle(
                color = if (idx == 0) SurfaceBorderHighlight else SurfaceDivider.copy(alpha = 0.6f),
                radius = radius * frac,
                center = center,
                style = Stroke(width = if (idx == 0) 1.3.dp.toPx() else 1.dp.toPx())
            )
        }

        // Crosshairs N-S / E-W
        drawLine(
            color = SurfaceDivider.copy(alpha = 0.5f),
            start = Offset(center.x, center.y - radius),
            end = Offset(center.x, center.y + radius),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = SurfaceDivider.copy(alpha = 0.5f),
            start = Offset(center.x - radius, center.y),
            end = Offset(center.x + radius, center.y),
            strokeWidth = 1.dp.toPx()
        )

        // Cardinal N / E / S / W markers
        cardinalPaint.textSize = (diameter * 0.045f).coerceIn(18f, 28f)
        val cardinalOffset = radius + 12.dp.toPx()
        val textHalf = -(cardinalPaint.descent() + cardinalPaint.ascent()) / 2f

        cardinalPaint.color = TextPureWhite.toArgb()
        drawContext.canvas.nativeCanvas.drawText("N", center.x, center.y - cardinalOffset + textHalf, cardinalPaint)
        cardinalPaint.color = TextNeutralGray.toArgb()
        drawContext.canvas.nativeCanvas.drawText("S", center.x, center.y + cardinalOffset + textHalf, cardinalPaint)
        drawContext.canvas.nativeCanvas.drawText("E", center.x + cardinalOffset, center.y + textHalf, cardinalPaint)
        drawContext.canvas.nativeCanvas.drawText("W", center.x - cardinalOffset, center.y + textHalf, cardinalPaint)

        // Plot each satellite: elevation 90° at center, 0° at horizon ring; azimuth 0° = North clockwise
        val satRadius = (diameter * 0.038f).coerceIn(8.dp.toPx(), 12.dp.toPx())
        labelPaint.textSize = (satRadius * 0.92f).coerceIn(16f, 24f)

        // Draw visible-only (hollow) satellites first so used-in-fix (solid) satellites render cleanly on top
        val drawOrder = satellites.sortedBy { it.usedInFix }
        drawOrder.forEach { sat ->
            val clampedElev = sat.elevationDeg.coerceIn(0f, 90f)
            val dist = radius * ((90f - clampedElev) / 90f)
            val azRad = (sat.azimuthDeg - 90f) * PI / 180.0
            val sx = center.x + dist * cos(azRad).toFloat()
            val sy = center.y + dist * sin(azRad).toFloat()
            val satCenter = Offset(sx, sy)

            if (sat.usedInFix) {
                // Solid circle = used in navigation fix
                drawCircle(
                    color = sat.constellation.color,
                    radius = satRadius,
                    center = satCenter
                )
                labelPaint.color = OledBlack.toArgb()
            } else {
                // Hollow circle = tracked/visible only
                drawCircle(
                    color = OledBlack,
                    radius = satRadius,
                    center = satCenter
                )
                drawCircle(
                    color = sat.constellation.color,
                    radius = satRadius,
                    center = satCenter,
                    style = Stroke(width = 1.8.dp.toPx())
                )
                labelPaint.color = sat.constellation.color.toArgb()
            }

            // Tiny Precision Blue outer dot indicates secondary dual-band carrier (L5 / B2a / E5a)
            if (sat.isSecondaryBand) {
                drawCircle(
                    color = PrecisionBlue,
                    radius = 2.5.dp.toPx(),
                    center = Offset(sx + satRadius * 0.85f, sy - satRadius * 0.85f)
                )
            }

            val baseline = sy - (labelPaint.descent() + labelPaint.ascent()) / 2f
            drawContext.canvas.nativeCanvas.drawText(
                sat.svid.toString(),
                sx,
                baseline,
                labelPaint
            )
        }
    }
}

@Composable
fun SnrBarChartCanvas(
    satellites: List<SatelliteInfo>,
    modifier: Modifier = Modifier
) {
    val textPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.CENTER
        }
    }

    val axisPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.RIGHT
            color = TextMutedGray.toArgb()
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val leftPad = 28.dp.toPx()
        val bottomPad = 24.dp.toPx()
        val topPad = 10.dp.toPx()
        val chartW = (size.width - leftPad - 6.dp.toPx()).coerceAtLeast(1f)
        val chartH = (size.height - bottomPad - topPad).coerceAtLeast(1f)
        val maxCn0 = 55f

        // Horizontal C/N0 reference lines (15, 30, 45 dB-Hz)
        axisPaint.textSize = 9.5.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        listOf(15f, 30f, 45f).forEach { level ->
            val y = topPad + chartH * (1f - level / maxCn0)
            drawLine(
                color = SurfaceDivider.copy(alpha = 0.5f),
                start = Offset(leftPad, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
                pathEffect = dash
            )
            drawContext.canvas.nativeCanvas.drawText(
                level.toInt().toString(),
                leftPad - 5.dp.toPx(),
                y + axisPaint.textSize * 0.35f,
                axisPaint
            )
        }

        // Baseline
        drawLine(
            color = SurfaceDivider,
            start = Offset(leftPad, topPad + chartH),
            end = Offset(size.width, topPad + chartH),
            strokeWidth = 1.dp.toPx()
        )

        val visibleSats = satellites.filter { it.cn0DbHz > 0f }.take(16)
        if (visibleSats.isEmpty()) {
            textPaint.textSize = 12.dp.toPx()
            textPaint.color = TextMutedGray.toArgb()
            drawContext.canvas.nativeCanvas.drawText(
                "等待卫星载噪比信号...",
                leftPad + chartW / 2f,
                topPad + chartH / 2f,
                textPaint
            )
            return@Canvas
        }

        val slotW = chartW / visibleSats.size
        val barW = (slotW * 0.58f).coerceIn(6.dp.toPx(), 18.dp.toPx())
        textPaint.textSize = 9.dp.toPx()

        visibleSats.forEachIndexed { idx, sat ->
            val centerX = leftPad + slotW * (idx + 0.5f)
            val norm = (sat.cn0DbHz / maxCn0).coerceIn(0.04f, 1f)
            val barH = chartH * norm
            val barTop = topPad + chartH - barH
            val barLeft = centerX - barW / 2f

            if (sat.usedInFix) {
                // Solid bar = used in fix
                drawRoundRect(
                    color = sat.constellation.color,
                    topLeft = Offset(barLeft, barTop),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            } else {
                // Hollow outlined bar = visible only
                drawRoundRect(
                    color = SurfaceControl.copy(alpha = 0.25f),
                    topLeft = Offset(barLeft, barTop),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = sat.constellation.color,
                    topLeft = Offset(barLeft, barTop),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // C/N0 value above bar when slot width permits
            if (slotW >= 20.dp.toPx() && barTop > topPad + 8.dp.toPx()) {
                textPaint.color = if (sat.usedInFix) TextPureWhite.toArgb() else TextMutedGray.toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    sat.cn0DbHz.toInt().toString(),
                    centerX,
                    barTop - 4.dp.toPx(),
                    textPaint
                )
            }

            // PRN number below bar
            textPaint.color = TextNeutralGray.toArgb()
            drawContext.canvas.nativeCanvas.drawText(
                sat.svid.toString(),
                centerX,
                topPad + chartH + 12.dp.toPx(),
                textPaint
            )

            // Frequency band code (e.g. L5 / B2a) below PRN if space permits
            if (sat.bandLabel != "--" && slotW >= 18.dp.toPx()) {
                textPaint.color = if (sat.isSecondaryBand) PrecisionBlue.toArgb() else TextMutedGray.toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    sat.bandLabel,
                    centerX,
                    topPad + chartH + 22.dp.toPx(),
                    textPaint
                )
            }
        }
    }
}
