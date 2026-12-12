package com.example.ui.tools.magnetometer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AdaptiveInstrumentContainer
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.components.HardwareHaptics
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.MinimalUnavailableView
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryMechanicsAccent
import com.example.ui.theme.ChartSeriesMistTeal
import com.example.ui.theme.ChartSeriesMutedSand
import com.example.ui.theme.ChartSeriesSteelBlue
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceSheet
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MagnetometerScreen(
    viewModel: MagnetometerViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showThresholdSheet by remember { mutableStateOf(false) }

    val latestTotalUt by rememberUpdatedState(uiState.totalUt)
    val latestThresholdUt by rememberUpdatedState(uiState.thresholdUt)

    // Automatically unregister magnetometer on pause or page exit
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startListening()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.stopListening()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.startListening()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopListening()
        }
    }

    // Periodic gentle vibration pulses whenever magnetic intensity exceeds user threshold
    LaunchedEffect(uiState.isAboveThreshold, uiState.isListening, uiState.isVibrationEnabled) {
        if (!uiState.isAboveThreshold || !uiState.isListening || !uiState.isVibrationEnabled) {
            return@LaunchedEffect
        }
        while (true) {
            val overshoot = ((latestTotalUt - latestThresholdUt) / 160f).coerceIn(0f, 1f)
            HardwareHaptics.triggerSoftAlertPulse(context, intensityRatio = 0.35f + overshoot * 0.65f)
            // Pulse interval accelerates smoothly from 640ms down to 220ms near strong magnets
            val delayMs = (640L - (overshoot * 420f).toLong()).coerceIn(220L, 640L)
            delay(delayMs)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .precisionInstrumentBackdrop(glowColor = CategoryMechanicsAccent.copy(alpha = 0.14f))
    ) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            MinimalTopBar(
                title = stringResource(R.string.tool_magnetometer),
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.hasMagnetometer) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleVibration()
                            },
                            modifier = Modifier.testTag("mag_vibration_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isVibrationEnabled) {
                                    Icons.Outlined.NotificationsActive
                                } else {
                                    Icons.Outlined.NotificationsOff
                                },
                                contentDescription = stringResource(
                                    if (uiState.isVibrationEnabled) R.string.mag_vibrate_on else R.string.mag_vibrate_off
                                ),
                                tint = if (uiState.isVibrationEnabled) {
                                    if (uiState.isAboveThreshold) InternationalOrange else PrecisionBlue
                                } else {
                                    TextNeutralGray
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val footerText = if (uiState.needsCalibration) {
            "磁力计精度偏低 · 建议空中画 8 字校准"
        } else {
            "三轴磁力计 · 贴近金属或磁体自动预警"
        }

        AdaptiveInstrumentContainer(
            modifier = Modifier.padding(innerPadding),
            portraitMaxWidth = 560.dp,
            portraitContent = { _, _ ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!uiState.hasMagnetometer) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            MinimalUnavailableView(
                                icon = Icons.Outlined.SensorsOff,
                                title = stringResource(R.string.mag_unavailable_title),
                                description = stringResource(R.string.mag_unavailable_desc),
                                modifier = Modifier.testTag("mag_unavailable_panel")
                            )
                        }
                    } else {
                        MagneticArcGaugeStage(
                            totalUt = uiState.totalUt,
                            thresholdUt = uiState.thresholdUt,
                            earthDeltaUt = uiState.earthDeltaUt,
                            backgroundStatus = uiState.backgroundStatus,
                            isAboveThreshold = uiState.isAboveThreshold,
                            compact = false
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        MagAxesCard(uiState = uiState)
                        Spacer(modifier = Modifier.height(12.dp))
                        MagneticIntensityCurveCard(
                            samples = uiState.historySamples,
                            thresholdUt = uiState.thresholdUt,
                            peakUt = uiState.peakUt,
                            isAboveThreshold = uiState.isAboveThreshold,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        MagActionBar(
                            uiState = uiState,
                            onResetPeak = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.resetPeak()
                            },
                            onOpenThresholdSheet = { showThresholdSheet = true },
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Text(
                            text = footerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (uiState.needsCalibration) InternationalOrange else TextMutedGray
                        )
                    }
                }
            },
            landscapeContent = { _, _ ->
                if (!uiState.hasMagnetometer) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MinimalUnavailableView(
                            icon = Icons.Outlined.SensorsOff,
                            title = stringResource(R.string.mag_unavailable_title),
                            description = stringResource(R.string.mag_unavailable_desc),
                            modifier = Modifier.testTag("mag_unavailable_panel")
                        )
                    }
                } else {
                    LandscapeTwoPane(
                        leftWeight = 0.96f,
                        rightWeight = 1.04f,
                        spacing = 14.dp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        leftPane = {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                MagneticArcGaugeStage(
                                    totalUt = uiState.totalUt,
                                    thresholdUt = uiState.thresholdUt,
                                    earthDeltaUt = uiState.earthDeltaUt,
                                    backgroundStatus = uiState.backgroundStatus,
                                    isAboveThreshold = uiState.isAboveThreshold,
                                    compact = true
                                )
                                MagAxesCard(uiState = uiState)
                                MagActionBar(
                                    uiState = uiState,
                                    onResetPeak = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.resetPeak()
                                    },
                                    onOpenThresholdSheet = { showThresholdSheet = true }
                                )
                            }
                        },
                        rightPane = {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                MagneticIntensityCurveCard(
                                    samples = uiState.historySamples,
                                    thresholdUt = uiState.thresholdUt,
                                    peakUt = uiState.peakUt,
                                    isAboveThreshold = uiState.isAboveThreshold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = footerText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (uiState.needsCalibration) InternationalOrange else TextMutedGray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    )
                }
            }
        )
    }
    }

    // Threshold Slider & Vibration Alert ModalBottomSheet
    if (showThresholdSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showThresholdSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceSheet,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.testTag("mag_threshold_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.mag_threshold_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPureWhite
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.mag_threshold_sheet_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "当前报警阈值",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextNeutralGray
                    )
                    Text(
                        text = String.format(Locale.US, "%.0f μT", uiState.thresholdUt),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = InternationalOrange
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Slider(
                    value = uiState.thresholdUt,
                    onValueChange = viewModel::updateThreshold,
                    valueRange = MagnetometerUiState.MIN_THRESHOLD_UT..MagnetometerUiState.MAX_THRESHOLD_UT,
                    steps = 47, // 5 μT steps between 60 and 300
                    colors = SliderDefaults.colors(
                        thumbColor = InternationalOrange,
                        activeTrackColor = InternationalOrange,
                        inactiveTrackColor = SurfaceControl
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mag_threshold_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("60 μT", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
                    Text("100 μT (默认)", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
                    Text("300 μT", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Quick Preset Threshold Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(80f, 100f, 150f, 200f).forEach { preset ->
                        val selected = uiState.thresholdUt == preset
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) PrecisionBlue else SurfaceControl)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.updateThreshold(preset)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.0f μT", preset),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) OnPrecisionBlue else TextPureWhite
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Periodic Light Vibration Toggle Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceControl)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "超限周期性轻震提示",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextPureWhite
                        )
                        Text(
                            text = "磁场越强，轻震提示频率越快",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextNeutralGray
                        )
                    }
                    Switch(
                        checked = uiState.isVibrationEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleVibration()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextPureWhite,
                            checkedTrackColor = PrecisionBlue,
                            uncheckedThumbColor = TextNeutralGray,
                            uncheckedTrackColor = SurfaceCard
                        ),
                        modifier = Modifier.testTag("mag_threshold_vibrate_switch")
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = { showThresholdSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("mag_threshold_done_button"),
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

@Composable
private fun MagAxesCard(uiState: MagnetometerUiState) {
    FlatInstrumentCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = SurfaceCard,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MagAxisCell(
                axis = "X 轴",
                valueUt = uiState.xUt,
                accentColor = ChartSeriesSteelBlue,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(26.dp)
                    .background(SurfaceDivider)
            )
            MagAxisCell(
                axis = "Y 轴",
                valueUt = uiState.yUt,
                accentColor = ChartSeriesMistTeal,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(26.dp)
                    .background(SurfaceDivider)
            )
            MagAxisCell(
                axis = "Z 轴",
                valueUt = uiState.zUt,
                accentColor = ChartSeriesMutedSand,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MagActionBar(
    uiState: MagnetometerUiState,
    onResetPeak: () -> Unit,
    onOpenThresholdSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onResetPeak,
            modifier = Modifier
                .weight(0.9f)
                .height(48.dp)
                .testTag("mag_reset_peak_button"),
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
                text = "重置峰值",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1
            )
        }

        Button(
            onClick = onOpenThresholdSheet,
            modifier = Modifier
                .weight(1.25f)
                .height(48.dp)
                .testTag("mag_open_threshold_sheet_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (uiState.isAboveThreshold) InternationalOrange else PrecisionBlue,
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
                text = String.format(Locale.US, "阈值 %.0f μT", uiState.thresholdUt),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MagAxisCell(
    axis: String,
    valueUt: Float,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = axis,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = accentColor,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = String.format(Locale.US, "%+.1f", valueUt),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = TextPureWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
