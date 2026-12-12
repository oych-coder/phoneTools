package com.example.ui.tools.compass

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun CompassDialCanvas(
    azimuthDegrees: Float,
    dialSize: Dp,
    modifier: Modifier = Modifier
) {
    val degreeTextPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
            color = TextNeutralGray.toArgb()
        }
    }

    val cardinalTextPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = TextPureWhite.toArgb()
        }
    }

    val normalizedDeg = ((azimuthDegrees % 360f) + 360f) % 360f
    val isAlignedNorth = min(normalizedDeg, 360f - normalizedDeg) <= 1.5f

    Canvas(
        modifier = modifier.size(dialSize)
    ) {
        val diameter = size.minDimension
        val radius = diameter * 0.44f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Subtle matte circular instrument face
        drawCircle(
            color = SurfaceCard,
            radius = radius,
            center = center
        )

        // Minimal central reticle crosshair (Apple Compass style)
        val crossRadius = radius * 0.22f
        drawCircle(
            color = SurfaceRecessed,
            radius = radius * 0.28f,
            center = center
        )
        drawCircle(
            color = SurfaceBorderHighlight.copy(alpha = 0.65f),
            radius = radius * 0.28f,
            center = center,
            style = Stroke(width = 0.8.dp.toPx())
        )
        drawLine(
            color = TextMutedGray,
            start = Offset(center.x - crossRadius, center.y),
            end = Offset(center.x + crossRadius, center.y),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = TextMutedGray,
            start = Offset(center.x, center.y - crossRadius),
            end = Offset(center.x, center.y + crossRadius),
            strokeWidth = 1.dp.toPx()
        )

        // Rotating 360° high-precision dial ring
        rotate(degrees = -normalizedDeg, pivot = center) {
            val tickOuter = radius * 0.94f

            // Fine 2° industrial ticks
            for (deg in 0 until 360 step 2) {
                val angleRad = (deg - 90) * PI / 180.0
                val isNorth = deg == 0
                val isMajor30 = deg % 30 == 0
                val isMedium10 = deg % 10 == 0

                val tickLen = when {
                    isNorth -> radius * 0.13f
                    isMajor30 -> radius * 0.105f
                    isMedium10 -> radius * 0.065f
                    else -> radius * 0.036f
                }

                val tickColor = when {
                    isNorth -> InternationalOrange
                    isMajor30 -> TextPureWhite
                    isMedium10 -> TextNeutralGray
                    else -> SurfaceDivider
                }

                val strokeW = when {
                    isNorth -> 2.8.dp.toPx()
                    isMajor30 -> 1.8.dp.toPx()
                    else -> 1.dp.toPx()
                }

                val startX = center.x + (tickOuter - tickLen) * cos(angleRad).toFloat()
                val startY = center.y + (tickOuter - tickLen) * sin(angleRad).toFloat()
                val endX = center.x + tickOuter * cos(angleRad).toFloat()
                val endY = center.y + tickOuter * sin(angleRad).toFloat()

                drawLine(
                    color = tickColor,
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )

                // Crisp degree labels every 30°
                if (isMajor30) {
                    val labelRadius = radius * 0.75f
                    val lx = center.x + labelRadius * cos(angleRad).toFloat()
                    val ly = center.y + labelRadius * sin(angleRad).toFloat()

                    degreeTextPaint.textSize = (diameter * 0.036f).coerceIn(22f, 34f)
                    degreeTextPaint.color = if (isNorth) InternationalOrange.toArgb() else TextNeutralGray.toArgb()

                    drawContext.canvas.nativeCanvas.save()
                    drawContext.canvas.nativeCanvas.translate(lx, ly)
                    drawContext.canvas.nativeCanvas.rotate(deg.toFloat())
                    val textOffset = -(degreeTextPaint.descent() + degreeTextPaint.ascent()) / 2f
                    drawContext.canvas.nativeCanvas.drawText(
                        deg.toString(),
                        0f,
                        textOffset,
                        degreeTextPaint
                    )
                    drawContext.canvas.nativeCanvas.restore()
                }
            }

            // International Orange North Pointer Triangle (strictly reserved color)
            val northTipY = center.y - radius * 0.99f
            val northBaseY = center.y - radius * 0.87f
            val northHalfW = radius * 0.048f
            val northTriangle = Path().apply {
                moveTo(center.x, northTipY)
                lineTo(center.x - northHalfW, northBaseY)
                lineTo(center.x + northHalfW, northBaseY)
                close()
            }
            drawPath(path = northTriangle, color = InternationalOrange)

            // Chinese Cardinal Directions (北 / 东 / 南 / 西)
            val cardinals = listOf(
                0 to "北",
                90 to "东",
                180 to "南",
                270 to "西"
            )
            cardinalTextPaint.textSize = (diameter * 0.064f).coerceIn(32f, 56f)
            val cardinalRadius = radius * 0.54f
            cardinals.forEach { (deg, label) ->
                val angleRad = (deg - 90) * PI / 180.0
                val cx = center.x + cardinalRadius * cos(angleRad).toFloat()
                val cy = center.y + cardinalRadius * sin(angleRad).toFloat()
                cardinalTextPaint.color = if (deg == 0) InternationalOrange.toArgb() else TextPureWhite.toArgb()

                drawContext.canvas.nativeCanvas.save()
                drawContext.canvas.nativeCanvas.translate(cx, cy)
                drawContext.canvas.nativeCanvas.rotate(deg.toFloat())
                val offset = -(cardinalTextPaint.descent() + cardinalTextPaint.ascent()) / 2f
                drawContext.canvas.nativeCanvas.drawText(label, 0f, offset, cardinalTextPaint)
                drawContext.canvas.nativeCanvas.restore()
            }
        }

        // Fixed top heading lubber index line at 12 o'clock
        drawLine(
            color = if (isAlignedNorth) InternationalOrange else TextPureWhite,
            start = Offset(center.x, center.y - radius - 14.dp.toPx()),
            end = Offset(center.x, center.y - radius + 8.dp.toPx()),
            strokeWidth = 2.8.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Subtle outer hairline bezel
        drawCircle(
            color = SurfaceBorderHighlight,
            radius = radius,
            center = center,
            style = Stroke(width = 1.2.dp.toPx())
        )
    }
}
