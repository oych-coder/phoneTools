package com.example.ui.tools.decibel

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray

@Composable
fun DecibelWaveformCard(
    samples: List<Float>,
    modifier: Modifier = Modifier
) {
    val axisPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.RIGHT
        }
    }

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
            Text(
                text = "实时声压波形 (dB)",
                style = MaterialTheme.typography.bodyMedium,
                color = TextNeutralGray
            )
            Text(
                text = "85 dB 警示线",
                style = MaterialTheme.typography.labelMedium,
                color = InternationalOrange
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceRecessed)
                .border(0.7.dp, SurfaceBorder, RoundedCornerShape(12.dp))
                .padding(start = 8.dp, end = 10.dp, top = 12.dp, bottom = 12.dp)
        ) {
            if (samples.size < 2) {
                Text(
                    text = "等待实时麦克风声压采样...",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMutedGray,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val leftPad = 32.dp.toPx()
                    val chartW = (size.width - leftPad).coerceAtLeast(1f)
                    val h = size.height

                    val minDb = 20f
                    val maxDb = 110f
                    val range = maxDb - minDb

                    fun yForDb(db: Float): Float {
                        val norm = ((db - minDb) / range).coerceIn(0f, 1f)
                        return h - norm * h
                    }

                    // Reference gridlines (30, 55, 85, 105 dB)
                    axisPaint.textSize = 10.dp.toPx()
                    val gridLevels = listOf(30f, 55f, 85f, 105f)
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    gridLevels.forEach { level ->
                        val y = yForDb(level)
                        val isThreshold = level == 85f
                        drawLine(
                            color = if (isThreshold) InternationalOrange.copy(alpha = 0.55f) else SurfaceDivider.copy(alpha = 0.45f),
                            start = Offset(leftPad, y),
                            end = Offset(size.width, y),
                            strokeWidth = if (isThreshold) 1.3.dp.toPx() else 1f,
                            pathEffect = if (isThreshold) dashEffect else null
                        )
                        axisPaint.color = if (isThreshold) InternationalOrange.toArgb() else TextMutedGray.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(
                            level.toInt().toString(),
                            leftPad - 6.dp.toPx(),
                            y + axisPaint.textSize * 0.35f,
                            axisPaint
                        )
                    }

                    // Smooth cubic waveform path
                    val stepX = chartW / (samples.size - 1).coerceAtLeast(1)
                    val linePath = Path()
                    val fillPath = Path()

                    var prevX = leftPad
                    var prevY = yForDb(samples.first())
                    linePath.moveTo(prevX, prevY)
                    fillPath.moveTo(prevX, h)
                    fillPath.lineTo(prevX, prevY)

                    for (i in 1 until samples.size) {
                        val currX = leftPad + i * stepX
                        val currY = yForDb(samples[i])
                        val midX = (prevX + currX) / 2f
                        linePath.cubicTo(midX, prevY, midX, currY, currX, currY)
                        fillPath.cubicTo(midX, prevY, midX, currY, currX, currY)
                        prevX = currX
                        prevY = currY
                    }

                    fillPath.lineTo(prevX, h)
                    fillPath.close()

                    // Smooth color transition at 85 dB threshold: Precision Blue below -> International Orange above
                    val thresholdFrac = (yForDb(85f) / h).coerceIn(0.05f, 0.90f)
                    val strokeBrush = Brush.verticalGradient(
                        0.0f to InternationalOrange,
                        (thresholdFrac - 0.04f).coerceAtLeast(0f) to InternationalOrange,
                        (thresholdFrac + 0.05f).coerceAtMost(1f) to PrecisionBlue,
                        1.0f to PrecisionBlue
                    )

                    val fillBrush = Brush.verticalGradient(
                        0.0f to InternationalOrange.copy(alpha = 0.30f),
                        thresholdFrac to InternationalOrange.copy(alpha = 0.16f),
                        (thresholdFrac + 0.08f).coerceAtMost(1f) to PrecisionBlue.copy(alpha = 0.18f),
                        1.0f to Color.Transparent
                    )

                    drawPath(path = fillPath, brush = fillBrush)
                    drawPath(
                        path = linePath,
                        brush = strokeBrush,
                        style = Stroke(
                            width = 2.4.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    val lastDb = samples.last()
                    val tipColor = if (lastDb >= 85f) InternationalOrange else PrecisionBlue
                    drawCircle(
                        color = tipColor.copy(alpha = 0.28f),
                        radius = 7.dp.toPx(),
                        center = Offset(prevX, prevY)
                    )
                    drawCircle(
                        color = tipColor,
                        radius = 3.8.dp.toPx(),
                        center = Offset(prevX, prevY)
                    )
                }
            }
        }
    }
}
