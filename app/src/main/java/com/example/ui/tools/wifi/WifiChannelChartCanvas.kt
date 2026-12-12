package com.example.ui.tools.wifi

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ChartSeriesMistTeal
import com.example.ui.theme.ChartSeriesMutedSand
import com.example.ui.theme.ChartSeriesSlateViolet
import com.example.ui.theme.ChartSeriesSteelBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow

private val WifiSeriesPalette = listOf(
    ChartSeriesSteelBlue,
    ChartSeriesMistTeal,
    ChartSeriesMutedSand,
    ChartSeriesSlateViolet
)

fun wifiApColor(ap: WifiAccessPoint, isSelected: Boolean): Color {
    if (isSelected) return PrecisionBlue
    return WifiSeriesPalette[ap.colorIndex % WifiSeriesPalette.size]
}

/**
 * Native Canvas WiFi channel occupancy parabola/bell-curve graph.
 * X-axis maps frequency / channel numbers for 2.4 / 5 / 6 GHz; Y-axis maps RSSI (-100 to -30 dBm).
 */
@Composable
fun WifiChannelChartCanvas(
    band: WifiBand,
    accessPoints: List<WifiAccessPoint>,
    selectedBssid: String?,
    recommendedChannels: List<Int>,
    modifier: Modifier = Modifier
) {
    val axisLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMutedGray.toArgb()
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
    }
    val yAxisPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMutedGray.toArgb()
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.RIGHT
        }
    }
    val recLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PrecisionBlue.toArgb()
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val ssidLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val leftPad = 36.dp.toPx()
        val rightPad = 10.dp.toPx()
        val topPad = 18.dp.toPx()
        val bottomPad = 24.dp.toPx()

        val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val bottomY = topPad + chartH

        axisLabelPaint.textSize = 9.5.dp.toPx()
        yAxisPaint.textSize = 9.5.dp.toPx()
        recLabelPaint.textSize = 9.5.dp.toPx()
        ssidLabelPaint.textSize = 9.5.dp.toPx()

        val minDbm = -100f
        val maxDbm = -30f

        fun dbmToY(dbm: Float): Float {
            val norm = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
            return bottomY - norm * chartH
        }

        val (minFreqPlot, maxFreqPlot, ticks) = when (band) {
            WifiBand.BAND_24 -> Triple(
                2397f,
                2495f,
                listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14)
            )
            WifiBand.BAND_5 -> Triple(
                5160f,
                5865f,
                listOf(36, 48, 64, 100, 116, 136, 149, 165)
            )
            WifiBand.BAND_6 -> Triple(
                5930f,
                7130f,
                listOf(1, 33, 65, 97, 129, 161, 193, 225)
            )
        }

        fun freqToX(freqMhz: Float): Float {
            val norm = ((freqMhz - minFreqPlot) / (maxFreqPlot - minFreqPlot)).coerceIn(0f, 1f)
            return leftPad + norm * chartW
        }

        // 1. Horizontal dBm reference grid lines
        val dbmLevels = listOf(-40, -60, -80, -100)
        dbmLevels.forEach { dbm ->
            val y = dbmToY(dbm.toFloat())
            drawLine(
                color = SurfaceDivider.copy(alpha = if (dbm == -100) 0.9f else 0.45f),
                start = Offset(leftPad, y),
                end = Offset(leftPad + chartW, y),
                strokeWidth = if (dbm == -100) 1.2.dp.toPx() else 0.8.dp.toPx()
            )
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(
                    "$dbm",
                    leftPad - 6.dp.toPx(),
                    y + 3.dp.toPx(),
                    yAxisPaint
                )
            }
        }

        // 2. Vertical subtle channel guides & X-axis channel tick labels
        ticks.forEach { ch ->
            val freq = WifiAnalyzerUtils.channelToFrequency(band, ch).toFloat()
            val x = freqToX(freq)
            val isRecommended = ch in recommendedChannels
            drawLine(
                color = if (isRecommended) {
                    PrecisionBlue.copy(alpha = 0.28f)
                } else {
                    SurfaceDivider.copy(alpha = 0.25f)
                },
                start = Offset(x, topPad),
                end = Offset(x, bottomY),
                strokeWidth = if (isRecommended) 1.2.dp.toPx() else 0.7.dp.toPx()
            )
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(
                    ch.toString(),
                    x,
                    bottomY + 15.dp.toPx(),
                    if (isRecommended) recLabelPaint else axisLabelPaint
                )
            }
        }

        // Also highlight recommended channels on 5 GHz / 6 GHz that fall between major axis ticks
        recommendedChannels.filter { it !in ticks }.forEach { ch ->
            val freq = WifiAnalyzerUtils.channelToFrequency(band, ch).toFloat()
            val x = freqToX(freq)
            drawLine(
                color = PrecisionBlue.copy(alpha = 0.28f),
                start = Offset(x, topPad),
                end = Offset(x, bottomY),
                strokeWidth = 1.2.dp.toPx()
            )
            drawCircle(
                color = PrecisionBlue.copy(alpha = 0.8f),
                radius = 2.2.dp.toPx(),
                center = Offset(x, bottomY - 2.dp.toPx())
            )
        }

        // 3. Draw AP channel parabolas (weakest first, selected on top)
        val orderedAps = accessPoints.sortedWith(
            compareBy<WifiAccessPoint> { it.bssid == selectedBssid }
                .thenBy { it.rssiDbm }
        )

        val drawnLabelPositions = mutableListOf<Offset>()

        orderedAps.forEach { ap ->
            val isSelected = ap.bssid == selectedBssid
            val baseColor = wifiApColor(ap, isSelected)
            val halfWidthMhz = (ap.channelWidthMhz / 2f).coerceAtLeast(10f)
            val centerFreq = ap.centerFreqMhz.toFloat()
            val peakY = dbmToY(ap.rssiDbm.toFloat())
            val heightPx = (bottomY - peakY).coerceAtLeast(2f)

            val startFreq = (centerFreq - halfWidthMhz).coerceAtLeast(minFreqPlot)
            val endFreq = (centerFreq + halfWidthMhz).coerceAtMost(maxFreqPlot)
            if (endFreq <= startFreq) return@forEach

            val steps = 36
            val strokePath = Path()
            val fillPath = Path()
            // Flatter shoulder for wider 40/80/160MHz channels, classic parabola for 20MHz
            val shapeExponent = if (ap.channelWidthMhz >= 40) 0.55 else 0.92

            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val f = startFreq + (endFreq - startFreq) * t
                val normDist = ((f - centerFreq) / halfWidthMhz).coerceIn(-1f, 1f)
                // Raised cosine arch gives smooth zero-slope edges and authentic RF channel envelope
                val arch = ((1.0 + cos(normDist * PI)) * 0.5).coerceIn(0.0, 1.0).pow(shapeExponent).toFloat()
                val x = freqToX(f)
                val y = bottomY - heightPx * arch

                if (i == 0) {
                    strokePath.moveTo(x, y)
                    fillPath.moveTo(x, bottomY)
                    fillPath.lineTo(x, y)
                } else {
                    strokePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }

            fillPath.lineTo(freqToX(endFreq), bottomY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        baseColor.copy(alpha = if (isSelected) 0.34f else 0.16f),
                        baseColor.copy(alpha = 0.02f)
                    ),
                    startY = peakY,
                    endY = bottomY
                )
            )

            drawPath(
                path = strokePath,
                color = baseColor.copy(alpha = if (isSelected) 1f else 0.85f),
                style = Stroke(
                    width = (if (isSelected) 2.4.dp else 1.5.dp).toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Peak SSID label for selected AP or top strong APs with simple collision check
            val peakX = freqToX(centerFreq).coerceIn(leftPad + 24.dp.toPx(), leftPad + chartW - 24.dp.toPx())
            val labelY = (peakY - 5.dp.toPx()).coerceAtLeast(topPad + 2.dp.toPx())
            val overlapsExisting = !isSelected && drawnLabelPositions.any { existing ->
                abs(existing.x - peakX) < 58.dp.toPx() && abs(existing.y - labelY) < 13.dp.toPx()
            }
            if ((isSelected || (!overlapsExisting && drawnLabelPositions.size < 6 && ap.rssiDbm > -88))) {
                drawnLabelPositions.add(Offset(peakX, labelY))
                val compactSsid = if (ap.ssid.length > 12) ap.ssid.take(11) + "…" else ap.ssid
                ssidLabelPaint.color = if (isSelected) TextPureWhite.toArgb() else baseColor.toArgb()
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(compactSsid, peakX, labelY, ssidLabelPaint)
                }
            }
        }

        // Empty-band gentle hint inside canvas
        if (accessPoints.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TextNeutralGray.toArgb()
                textSize = 11.dp.toPx()
                textAlign = Paint.Align.CENTER
            }
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(
                    "当前 ${band.label} 频段暂未检测到热点",
                    leftPad + chartW / 2f,
                    topPad + chartH / 2f,
                    emptyPaint
                )
            }
        }
    }
}
