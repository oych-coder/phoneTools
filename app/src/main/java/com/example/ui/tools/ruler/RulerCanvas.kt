package com.example.ui.tools.ruler

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OledBlack
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private enum class ActiveCursor {
    NONE,
    TOP,
    BOTTOM
}

@Composable
fun RulerCanvas(
    pixelsPerMm: Float,
    pixelsPerInch: Float,
    cursorTopFraction: Float,
    cursorBottomFraction: Float,
    isCalibrationMode: Boolean,
    topSafeOffsetPx: Float,
    onCanvasHeightChanged: (Float) -> Unit,
    onCursorTopChange: (Float) -> Unit,
    onCursorBottomChange: (Float) -> Unit,
    onTapEmptyArea: () -> Unit,
    modifier: Modifier = Modifier,
    isHorizontal: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    var canvasSpanPx by remember { mutableFloatStateOf(0f) }
    var activeCursor by remember { mutableStateOf(ActiveCursor.NONE) }
    var lastHapticMm by remember { mutableIntStateOf(-1) }

    val currentTopFraction by rememberUpdatedState(cursorTopFraction)
    val currentBottomFraction by rememberUpdatedState(cursorBottomFraction)
    val currentPixelsPerMm by rememberUpdatedState(pixelsPerMm)
    val currentCalibrationMode by rememberUpdatedState(isCalibrationMode)
    val currentOnTapEmpty by rememberUpdatedState(onTapEmptyArea)
    val currentIsHorizontal by rememberUpdatedState(isHorizontal)

    val mmLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            color = PrecisionBlue.toArgb()
            textAlign = Paint.Align.LEFT
        }
    }

    val inchLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            color = TextNeutralGray.toArgb()
            textAlign = Paint.Align.RIGHT
        }
    }

    val cardLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            color = PrecisionBlue.toArgb()
            textAlign = Paint.Align.CENTER
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                val span = if (isHorizontal) size.width.toFloat() else size.height.toFloat()
                canvasSpanPx = span
                onCanvasHeightChanged(span)
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (!currentCalibrationMode) {
                            currentOnTapEmpty()
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        if (currentCalibrationMode || canvasSpanPx <= 0f) {
                            activeCursor = ActiveCursor.NONE
                            return@detectDragGestures
                        }
                        val coord = if (currentIsHorizontal) startOffset.x else startOffset.y
                        val firstPos = currentTopFraction * canvasSpanPx
                        val secondPos = currentBottomFraction * canvasSpanPx
                        val distFirst = abs(coord - firstPos)
                        val distSecond = abs(coord - secondPos)
                        activeCursor = if (distFirst <= distSecond) ActiveCursor.TOP else ActiveCursor.BOTTOM
                        val mmNow = ((abs(currentBottomFraction - currentTopFraction) * canvasSpanPx) / currentPixelsPerMm).roundToInt()
                        lastHapticMm = mmNow
                    },
                    onDragEnd = { activeCursor = ActiveCursor.NONE },
                    onDragCancel = { activeCursor = ActiveCursor.NONE },
                    onDrag = { change, dragAmount ->
                        if (currentCalibrationMode || canvasSpanPx <= 0f || activeCursor == ActiveCursor.NONE) {
                            return@detectDragGestures
                        }
                        change.consume()
                        val deltaPx = if (currentIsHorizontal) dragAmount.x else dragAmount.y
                        val deltaFraction = deltaPx / canvasSpanPx
                        when (activeCursor) {
                            ActiveCursor.TOP -> {
                                val next = (currentTopFraction + deltaFraction).coerceIn(0.03f, 0.97f)
                                onCursorTopChange(next)
                                val mmNow = ((abs(currentBottomFraction - next) * canvasSpanPx) / currentPixelsPerMm).roundToInt()
                                if (mmNow != lastHapticMm) {
                                    lastHapticMm = mmNow
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            ActiveCursor.BOTTOM -> {
                                val next = (currentBottomFraction + deltaFraction).coerceIn(0.03f, 0.97f)
                                onCursorBottomChange(next)
                                val mmNow = ((abs(next - currentTopFraction) * canvasSpanPx) / currentPixelsPerMm).roundToInt()
                                if (mmNow != lastHapticMm) {
                                    lastHapticMm = mmNow
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            ActiveCursor.NONE -> Unit
                        }
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || pixelsPerMm <= 0f) return@Canvas

        val safePxPerMm = pixelsPerMm.coerceAtLeast(1f)
        val safePxPerInch = pixelsPerInch.coerceAtLeast(25.4f)

        if (isHorizontal) {
            val startOffsetX = topSafeOffsetPx.coerceAtLeast(18.dp.toPx())

            // Top Edge: Physical Millimeter / Centimeter Scale
            mmLabelPaint.textSize = 11.dp.toPx()
            mmLabelPaint.textAlign = Paint.Align.CENTER
            val maxMm = ((w - startOffsetX) / safePxPerMm).toInt()
            for (mm in 0..maxMm) {
                val x = startOffsetX + mm * safePxPerMm
                if (x > w) break
                val isCm = mm % 10 == 0
                val isHalfCm = mm % 5 == 0
                val tickHeight = when {
                    isCm -> 26.dp.toPx()
                    isHalfCm -> 17.dp.toPx()
                    else -> 10.dp.toPx()
                }
                val tickColor = when {
                    isCm -> TextPureWhite
                    isHalfCm -> TextNeutralGray
                    else -> SurfaceDivider
                }
                val strokeWidth = if (isCm) 1.7.dp.toPx() else 1.dp.toPx()

                drawLine(
                    color = tickColor,
                    start = Offset(x, 0f),
                    end = Offset(x, tickHeight),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )

                if (isCm) {
                    val cmVal = mm / 10
                    drawContext.canvas.nativeCanvas.drawText(
                        "$cmVal",
                        x,
                        tickHeight + 13.dp.toPx(),
                        mmLabelPaint
                    )
                }
            }

            // Bottom Edge: Physical Inch Scale (1/16" to 1")
            inchLabelPaint.textSize = 11.dp.toPx()
            inchLabelPaint.textAlign = Paint.Align.CENTER
            val pxPerSixteenth = safePxPerInch / 16f
            val maxSixteenths = ((w - startOffsetX) / pxPerSixteenth).toInt()
            for (step in 0..maxSixteenths) {
                val x = startOffsetX + step * pxPerSixteenth
                if (x > w) break
                val isWholeInch = step % 16 == 0
                val isHalfInch = step % 8 == 0
                val isQuarterInch = step % 4 == 0
                val isEighthInch = step % 2 == 0

                val tickHeight = when {
                    isWholeInch -> 26.dp.toPx()
                    isHalfInch -> 18.dp.toPx()
                    isQuarterInch -> 13.dp.toPx()
                    isEighthInch -> 9.dp.toPx()
                    else -> 6.dp.toPx()
                }
                val tickColor = when {
                    isWholeInch -> TextPureWhite
                    isHalfInch -> TextNeutralGray
                    isQuarterInch -> TextMutedGray
                    else -> SurfaceDivider
                }
                val strokeWidth = if (isWholeInch) 1.7.dp.toPx() else 1.dp.toPx()

                drawLine(
                    color = tickColor,
                    start = Offset(x, h),
                    end = Offset(x, h - tickHeight),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )

                if (isWholeInch) {
                    val inchVal = step / 16
                    drawContext.canvas.nativeCanvas.drawText(
                        "${inchVal}\"",
                        x,
                        h - tickHeight - 5.dp.toPx(),
                        inchLabelPaint
                    )
                }
            }

            if (isCalibrationMode) {
                // Horizontal ISO/IEC 7810 ID-1 Bank Card Reference Frame (85.60mm wide x 53.98mm tall)
                val cardWidthPx = 85.6f * safePxPerMm
                val cardHeightPx = min(53.98f * safePxPerMm, h * 0.56f)
                val cardLeft = startOffsetX + 16.dp.toPx()
                val cardTop = (h - cardHeightPx) / 2f

                drawRoundRect(
                    color = PrecisionBlue.copy(alpha = 0.12f),
                    topLeft = Offset(cardLeft, cardTop),
                    size = Size(cardWidthPx, cardHeightPx),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                )

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                drawRoundRect(
                    color = PrecisionBlue,
                    topLeft = Offset(cardLeft, cardTop),
                    size = Size(cardWidthPx, cardHeightPx),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx(), pathEffect = dashEffect)
                )

                drawLine(
                    color = PrecisionBlue.copy(alpha = 0.75f),
                    start = Offset(cardLeft, 0f),
                    end = Offset(cardLeft, h),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = dashEffect
                )
                drawLine(
                    color = PrecisionBlue.copy(alpha = 0.75f),
                    start = Offset(cardLeft + cardWidthPx, 0f),
                    end = Offset(cardLeft + cardWidthPx, h),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = dashEffect
                )

                cardLabelPaint.textSize = 13.dp.toPx()
                drawContext.canvas.nativeCanvas.drawText(
                    "标准银行卡 85.6 mm",
                    cardLeft + cardWidthPx / 2f,
                    cardTop + cardHeightPx / 2f - 4.dp.toPx(),
                    cardLabelPaint
                )
                cardLabelPaint.textSize = 10.5.dp.toPx()
                cardLabelPaint.color = TextNeutralGray.toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    "请将银行卡长边对齐左右虚线",
                    cardLeft + cardWidthPx / 2f,
                    cardTop + cardHeightPx / 2f + 13.dp.toPx(),
                    cardLabelPaint
                )
                cardLabelPaint.color = PrecisionBlue.toArgb()
            } else {
                // Horizontal Dual Caliper Cursor Lines (Vertical lines dragged left/right)
                val leftX = cursorTopFraction * w
                val rightX = cursorBottomFraction * w
                val bandLeft = min(leftX, rightX)
                val bandWidth = abs(rightX - leftX)

                drawRect(
                    color = PrecisionBlue.copy(alpha = 0.11f),
                    topLeft = Offset(bandLeft, 0f),
                    size = Size(bandWidth, h)
                )

                val handleWidth = 20.dp.toPx()
                val handleHeight = 44.dp.toPx()

                // Cursor A (Precision Blue)
                drawLine(
                    color = PrecisionBlue,
                    start = Offset(leftX, 0f),
                    end = Offset(leftX, h),
                    strokeWidth = 2.dp.toPx()
                )
                val handleATop = h * 0.24f
                drawRoundRect(
                    color = PrecisionBlue,
                    topLeft = Offset(leftX - handleWidth / 2f, handleATop),
                    size = Size(handleWidth, handleHeight),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
                val gripAY = handleATop + handleHeight / 2f
                drawLine(
                    color = TextPureWhite,
                    start = Offset(leftX, gripAY - 9.dp.toPx()),
                    end = Offset(leftX, gripAY + 9.dp.toPx()),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Cursor B (Pure White)
                drawLine(
                    color = TextPureWhite,
                    start = Offset(rightX, 0f),
                    end = Offset(rightX, h),
                    strokeWidth = 2.dp.toPx()
                )
                val handleBTop = h * 0.76f - handleHeight
                drawRoundRect(
                    color = TextPureWhite,
                    topLeft = Offset(rightX - handleWidth / 2f, handleBTop),
                    size = Size(handleWidth, handleHeight),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
                val gripBY = handleBTop + handleHeight / 2f
                drawLine(
                    color = OledBlack,
                    start = Offset(rightX, gripBY - 9.dp.toPx()),
                    end = Offset(rightX, gripBY + 9.dp.toPx()),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            return@Canvas
        }

        // Portrait / Vertical Mode
        mmLabelPaint.textAlign = Paint.Align.LEFT
        inchLabelPaint.textAlign = Paint.Align.RIGHT
        val startOffsetY = topSafeOffsetPx.coerceAtLeast(12.dp.toPx())

        // Left Edge: Physical Millimeter / Centimeter Scale
        mmLabelPaint.textSize = 12.dp.toPx()
        val maxMm = ((h - startOffsetY) / safePxPerMm).toInt()
        for (mm in 0..maxMm) {
            val y = startOffsetY + mm * safePxPerMm
            if (y > h) break
            val isCm = mm % 10 == 0
            val isHalfCm = mm % 5 == 0
            val tickWidth = when {
                isCm -> 32.dp.toPx()
                isHalfCm -> 20.dp.toPx()
                else -> 12.dp.toPx()
            }
            val tickColor = when {
                isCm -> TextPureWhite
                isHalfCm -> TextNeutralGray
                else -> SurfaceDivider
            }
            val strokeWidth = if (isCm) 1.8.dp.toPx() else 1.dp.toPx()

            drawLine(
                color = tickColor,
                start = Offset(0f, y),
                end = Offset(tickWidth, y),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )

            if (isCm) {
                val cmVal = mm / 10
                val textY = y + mmLabelPaint.textSize * 0.35f
                drawContext.canvas.nativeCanvas.drawText(
                    "$cmVal",
                    tickWidth + 7.dp.toPx(),
                    textY,
                    mmLabelPaint
                )
            }
        }

        // Right Edge: Physical Inch Scale (1/16" to 1")
        inchLabelPaint.textSize = 12.dp.toPx()
        val pxPerSixteenth = safePxPerInch / 16f
        val maxSixteenths = ((h - startOffsetY) / pxPerSixteenth).toInt()
        for (step in 0..maxSixteenths) {
            val y = startOffsetY + step * pxPerSixteenth
            if (y > h) break
            val isWholeInch = step % 16 == 0
            val isHalfInch = step % 8 == 0
            val isQuarterInch = step % 4 == 0
            val isEighthInch = step % 2 == 0

            val tickWidth = when {
                isWholeInch -> 32.dp.toPx()
                isHalfInch -> 22.dp.toPx()
                isQuarterInch -> 16.dp.toPx()
                isEighthInch -> 11.dp.toPx()
                else -> 7.dp.toPx()
            }
            val tickColor = when {
                isWholeInch -> TextPureWhite
                isHalfInch -> TextNeutralGray
                isQuarterInch -> TextMutedGray
                else -> SurfaceDivider
            }
            val strokeWidth = if (isWholeInch) 1.8.dp.toPx() else 1.dp.toPx()

            drawLine(
                color = tickColor,
                start = Offset(w, y),
                end = Offset(w - tickWidth, y),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )

            if (isWholeInch) {
                val inchVal = step / 16
                val textY = y + inchLabelPaint.textSize * 0.35f
                drawContext.canvas.nativeCanvas.drawText(
                    "${inchVal}\"",
                    w - tickWidth - 7.dp.toPx(),
                    textY,
                    inchLabelPaint
                )
            }
        }

        if (isCalibrationMode) {
            // Live ISO/IEC 7810 ID-1 Bank Card Reference Frame (85.60mm x 53.98mm) rendered cleanly in upper visible area
            val cardHeightPx = 85.6f * safePxPerMm
            val cardWidthPx = min(53.98f * safePxPerMm, w * 0.64f)
            val cardLeft = (w - cardWidthPx) / 2f
            val cardTop = startOffsetY + 12.dp.toPx()

            drawRoundRect(
                color = PrecisionBlue.copy(alpha = 0.12f),
                topLeft = Offset(cardLeft, cardTop),
                size = Size(cardWidthPx, cardHeightPx),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
            )

            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
            drawRoundRect(
                color = PrecisionBlue,
                topLeft = Offset(cardLeft, cardTop),
                size = Size(cardWidthPx, cardHeightPx),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                style = Stroke(width = 2.dp.toPx(), pathEffect = dashEffect)
            )

            // Full-width alignment hairlines at top and bottom of 85.6mm span
            drawLine(
                color = PrecisionBlue.copy(alpha = 0.75f),
                start = Offset(0f, cardTop),
                end = Offset(w, cardTop),
                strokeWidth = 1.4.dp.toPx(),
                pathEffect = dashEffect
            )
            drawLine(
                color = PrecisionBlue.copy(alpha = 0.75f),
                start = Offset(0f, cardTop + cardHeightPx),
                end = Offset(w, cardTop + cardHeightPx),
                strokeWidth = 1.4.dp.toPx(),
                pathEffect = dashEffect
            )

            cardLabelPaint.textSize = 14.dp.toPx()
            drawContext.canvas.nativeCanvas.drawText(
                "标准银行卡 85.6 mm",
                w / 2f,
                cardTop + cardHeightPx / 2f - 4.dp.toPx(),
                cardLabelPaint
            )
            cardLabelPaint.textSize = 11.dp.toPx()
            cardLabelPaint.color = TextNeutralGray.toArgb()
            drawContext.canvas.nativeCanvas.drawText(
                "请将银行卡长边对齐上下虚线",
                w / 2f,
                cardTop + cardHeightPx / 2f + 14.dp.toPx(),
                cardLabelPaint
            )
            cardLabelPaint.color = PrecisionBlue.toArgb()
        } else {
            // Dual highlighted caliper cursor lines (Precision Blue + Pure White)
            val topY = cursorTopFraction * h
            val bottomY = cursorBottomFraction * h
            val bandTop = min(topY, bottomY)
            val bandHeight = abs(bottomY - topY)

            drawRect(
                color = PrecisionBlue.copy(alpha = 0.11f),
                topLeft = Offset(0f, bandTop),
                size = Size(w, bandHeight)
            )

            // Cursor A (Precision Blue)
            drawLine(
                color = PrecisionBlue,
                start = Offset(0f, topY),
                end = Offset(w, topY),
                strokeWidth = 2.dp.toPx()
            )
            val handleWidth = 44.dp.toPx()
            val handleHeight = 20.dp.toPx()
            val handleALeft = w * 0.22f
            drawRoundRect(
                color = PrecisionBlue,
                topLeft = Offset(handleALeft, topY - handleHeight / 2f),
                size = Size(handleWidth, handleHeight),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )
            val gripAX = handleALeft + handleWidth / 2f
            drawLine(
                color = TextPureWhite,
                start = Offset(gripAX - 9.dp.toPx(), topY),
                end = Offset(gripAX + 9.dp.toPx(), topY),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Cursor B (Crisp Pure White)
            drawLine(
                color = TextPureWhite,
                start = Offset(0f, bottomY),
                end = Offset(w, bottomY),
                strokeWidth = 2.dp.toPx()
            )
            val handleBLeft = w * 0.78f - handleWidth
            drawRoundRect(
                color = TextPureWhite,
                topLeft = Offset(handleBLeft, bottomY - handleHeight / 2f),
                size = Size(handleWidth, handleHeight),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )
            val gripBX = handleBLeft + handleWidth / 2f
            drawLine(
                color = OledBlack,
                start = Offset(gripBX - 9.dp.toPx(), bottomY),
                end = Offset(gripBX + 9.dp.toPx(), bottomY),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
