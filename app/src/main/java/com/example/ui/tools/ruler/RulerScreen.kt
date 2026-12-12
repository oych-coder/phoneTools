package com.example.ui.tools.ruler

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.preferences.CalibrationPreferences
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.isWideLandscape
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceSheet
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulerScreen(
    viewModel: RulerViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var canvasSpanPx by remember { mutableFloatStateOf(0f) }
    var isChromeHidden by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        val isHorizontal = isWideLandscape(maxWidth, maxHeight)
        val distanceMm = if (isHorizontal) {
            uiState.distanceMmHorizontal(canvasSpanPx)
        } else {
            uiState.distanceMm(canvasSpanPx)
        }
        val distanceCm = distanceMm / 10f
        val distanceInch = distanceMm / 25.4f

        val safeStartOffsetPx = with(density) {
            if (isHorizontal) {
                if (isChromeHidden && !uiState.isCalibrationMode) 28.dp.toPx() else 64.dp.toPx()
            } else {
                if (isChromeHidden && !uiState.isCalibrationMode) 28.dp.toPx() else 92.dp.toPx()
            }
        }

        // Full-span unobstructed OLED physical ruler canvas
        RulerCanvas(
            pixelsPerMm = if (isHorizontal) uiState.pixelsPerMmX else uiState.pixelsPerMm,
            pixelsPerInch = if (isHorizontal) uiState.pixelsPerInchX else uiState.pixelsPerInch,
            cursorTopFraction = uiState.cursorTopFraction,
            cursorBottomFraction = uiState.cursorBottomFraction,
            isCalibrationMode = uiState.isCalibrationMode,
            topSafeOffsetPx = safeStartOffsetPx,
            onCanvasHeightChanged = { canvasSpanPx = it },
            onCursorTopChange = viewModel::updateCursorTop,
            onCursorBottomChange = viewModel::updateCursorBottom,
            onTapEmptyArea = { isChromeHidden = !isChromeHidden },
            isHorizontal = isHorizontal,
            modifier = Modifier.testTag("ruler_canvas")
        )

        // Top Bar (hides smoothly on empty tap; shifts slightly below top ticks in horizontal mode)
        AnimatedVisibility(
            visible = !isChromeHidden || uiState.isCalibrationMode,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(
                    if (isHorizontal) Modifier.padding(top = 42.dp) else Modifier.statusBarsPadding()
                )
        ) {
            MinimalTopBar(
                title = stringResource(R.string.tool_ruler),
                onNavigateBack = onNavigateBack
            )
        }

        // Centered floating real-time distance readout (hidden during 85.6mm bank card alignment)
        AnimatedVisibility(
            visible = !uiState.isCalibrationMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(min = 172.dp, max = 240.dp)
                    .testTag("ruler_readout_card"),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceCard.copy(alpha = 0.94f),
                border = BorderStroke(0.8.dp, SurfaceBorder),
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = if (isHorizontal) 18.dp else 20.dp,
                        vertical = if (isHorizontal) 10.dp else 16.dp
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = String.format(Locale.US, "%.1f", distanceMm),
                            style = (if (isHorizontal) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium)
                                .copy(fontWeight = FontWeight.SemiBold),
                            color = TextPureWhite
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "mm",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextNeutralGray,
                            modifier = Modifier.padding(bottom = if (isHorizontal) 3.dp else 5.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(if (isHorizontal) 3.dp else 6.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.2f cm", distanceCm),
                            style = MaterialTheme.typography.labelLarge,
                            color = PrecisionBlue
                        )
                        Text(
                            text = "·",
                            color = TextMutedGray
                        )
                        Text(
                            text = String.format(Locale.US, "%.2f in", distanceInch),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextNeutralGray
                        )
                    }

                    if (!isChromeHidden) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isHorizontal) "左右拖游标 · 点空白隐藏栏" else "点空白隐藏栏",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMutedGray
                        )
                    }
                }
            }
        }

        // Bottom Thumb Action Bar (kept clear of bottom inch ticks in horizontal mode)
        AnimatedVisibility(
            visible = !isChromeHidden && !uiState.isCalibrationMode,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = if (isHorizontal) 42.dp else 14.dp
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.resetCursors()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ruler_reset_cursors_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.8.dp, SurfaceBorderHighlight),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceControl,
                        contentColor = TextPureWhite
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "重置游标",
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                Button(
                    onClick = { viewModel.toggleCalibrationMode(true) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ruler_calibrate_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionBlue,
                        contentColor = OnPrecisionBlue
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_calibrate),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }

    // ModalBottomSheet for 85.6mm Standard Bank Card Calibration with transparent scrim so upper ruler remains crisp
    if (uiState.isCalibrationMode) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.toggleCalibrationMode(false) },
            sheetState = sheetState,
            containerColor = SurfaceSheet,
            scrimColor = Color.Transparent,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.testTag("ruler_calibration_panel")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.ruler_bank_card_hint),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPureWhite
                    )
                    Text(
                        text = String.format(Locale.US, "%.3fx", uiState.calibrationFactor),
                        style = MaterialTheme.typography.labelLarge,
                        color = PrecisionBlue
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = String.format(
                        Locale.US,
                        "拖动滑块使上方虚线框与标准银行卡长边对齐 · 当前 %.1f DPI",
                        uiState.effectiveYdpi
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.stepCalibrationFactor(-0.005f)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ruler_cal_minus_button"),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "减小比例"
                        )
                    }

                    Slider(
                        value = uiState.calibrationFactor,
                        onValueChange = viewModel::updateCalibrationFactor,
                        valueRange = CalibrationPreferences.MIN_RULER_SCALE_FACTOR..CalibrationPreferences.MAX_RULER_SCALE_FACTOR,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                            .testTag("ruler_calibration_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = PrecisionBlue,
                            activeTrackColor = PrecisionBlue,
                            inactiveTrackColor = SurfaceDivider
                        )
                    )

                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.stepCalibrationFactor(0.005f)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ruler_cal_plus_button"),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "增大比例"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.resetCalibration()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ruler_cal_reset_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Text(
                            text = "恢复默认",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Button(
                        onClick = { viewModel.toggleCalibrationMode(false) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ruler_cal_done_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrecisionBlue,
                            contentColor = OnPrecisionBlue
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.action_done),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}
