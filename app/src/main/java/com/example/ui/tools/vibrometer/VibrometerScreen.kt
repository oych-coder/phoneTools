package com.example.ui.tools.vibrometer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.MinimalUnavailableView
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryMechanicsAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.InternationalOrangeContainer
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import androidx.compose.ui.graphics.Color
import java.util.Locale

@Composable
fun VibrometerScreen(
    viewModel: VibrometerViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    // Automatically unregister accelerometer listener on pause or page exit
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

    val heroColor by animateColorAsState(
        targetValue = if (uiState.isStrongVibration) InternationalOrange else TextPureWhite,
        animationSpec = tween(durationMillis = 180),
        label = "vibroHeroColor"
    )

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
                title = stringResource(R.string.tool_vibrometer),
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        val sensorCaption = when (uiState.sensorSource) {
            VibrometerSensorSource.LINEAR_ACCELERATION -> "线性加速度传感器 · 重力已剥离"
            VibrometerSensorSource.ACCELEROMETER_HPF_FALLBACK -> "加速度计高通滤波 · 自动去重力分量"
            VibrometerSensorSource.UNAVAILABLE -> ""
        }

        AdaptiveInstrumentContainer(
            modifier = Modifier.padding(innerPadding),
            portraitMaxWidth = 560.dp,
            portraitContent = { _, _ ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (uiState.sensorSource == VibrometerSensorSource.UNAVAILABLE) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            MinimalUnavailableView(
                                icon = Icons.Outlined.SensorsOff,
                                title = stringResource(R.string.vibro_unavailable_title),
                                description = stringResource(R.string.vibro_unavailable_desc),
                                modifier = Modifier.testTag("vibro_unavailable_panel")
                            )
                        }
                    } else {
                        VibroHeroBlock(
                            uiState = uiState,
                            heroColor = heroColor,
                            compact = false
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        VibroMetricsCard(uiState = uiState)
                        Spacer(modifier = Modifier.height(12.dp))
                        VibrometerWaveformCard(
                            samples = uiState.samples,
                            isStrongVibration = uiState.isStrongVibration,
                            showThreeAxisOverlay = uiState.showThreeAxisOverlay,
                            onToggleThreeAxis = viewModel::toggleThreeAxisOverlay,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        VibroActionBar(
                            isPaused = uiState.isPaused,
                            onTogglePause = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.togglePause()
                            },
                            onResetPeak = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.resetPeak()
                            },
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Text(
                            text = sensorCaption,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMutedGray
                        )
                    }
                }
            },
            landscapeContent = { _, _ ->
                if (uiState.sensorSource == VibrometerSensorSource.UNAVAILABLE) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MinimalUnavailableView(
                            icon = Icons.Outlined.SensorsOff,
                            title = stringResource(R.string.vibro_unavailable_title),
                            description = stringResource(R.string.vibro_unavailable_desc),
                            modifier = Modifier.testTag("vibro_unavailable_panel")
                        )
                    }
                } else {
                    LandscapeTwoPane(
                        leftWeight = 0.94f,
                        rightWeight = 1.06f,
                        spacing = 14.dp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        leftPane = {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                VibroHeroBlock(
                                    uiState = uiState,
                                    heroColor = heroColor,
                                    compact = true
                                )
                                VibroMetricsCard(uiState = uiState)
                                VibroActionBar(
                                    isPaused = uiState.isPaused,
                                    onTogglePause = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.togglePause()
                                    },
                                    onResetPeak = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.resetPeak()
                                    }
                                )
                            }
                        },
                        rightPane = {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                VibrometerWaveformCard(
                                    samples = uiState.samples,
                                    isStrongVibration = uiState.isStrongVibration,
                                    showThreeAxisOverlay = uiState.showThreeAxisOverlay,
                                    onToggleThreeAxis = viewModel::toggleThreeAxisOverlay,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = sensorCaption,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMutedGray,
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
}

@Composable
private fun VibroHeroBlock(
    uiState: VibrometerUiState,
    heroColor: Color,
    compact: Boolean
) {
    val statusLabel = when {
        uiState.isPaused -> "采集已暂停"
        uiState.isStrongVibration -> "强震警示 · 超出阈值"
        uiState.currentMs2 >= 1.2f -> "中度振动"
        uiState.currentMs2 >= 0.25f -> "轻微振动"
        else -> "静止平稳"
    }
    val badgeBg = when {
        uiState.isStrongVibration -> InternationalOrangeContainer
        uiState.isPaused -> PrecisionBlue.copy(alpha = 0.16f)
        else -> SurfaceCard
    }
    val badgeFg = when {
        uiState.isStrongVibration -> InternationalOrange
        uiState.isPaused -> PrecisionBlue
        else -> TextNeutralGray
    }
    val badgeBorder = when {
        uiState.isStrongVibration -> InternationalOrange.copy(alpha = 0.45f)
        uiState.isPaused -> PrecisionBlue.copy(alpha = 0.45f)
        else -> SurfaceBorder
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(badgeBg)
                .border(0.8.dp, badgeBorder, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = if (compact) 3.dp else 5.dp)
                .testTag("vibro_status_badge")
        ) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = badgeFg
            )
        }

        Spacer(modifier = Modifier.height(if (compact) 3.dp else 6.dp))

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.testTag("vibro_hero_readout")
        ) {
            Text(
                text = String.format(Locale.US, "%.2f", uiState.currentMs2),
                style = if (compact) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
                color = heroColor
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "m/s²",
                style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge).copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                color = if (uiState.isStrongVibration) InternationalOrange else TextNeutralGray,
                modifier = Modifier.padding(bottom = if (compact) 4.dp else 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = String.format(Locale.US, "%.3f g", uiState.currentG),
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
            ),
            color = if (uiState.isStrongVibration) InternationalOrange else TextNeutralGray
        )
    }
}

@Composable
private fun VibroMetricsCard(uiState: VibrometerUiState) {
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
            VibroMetricCell(
                label = "峰值加速度",
                value = String.format(Locale.US, "%.2f m/s²", uiState.peakMs2),
                valueColor = if (uiState.peakMs2 >= VibrometerViewModel.STRONG_VIBRATION_THRESHOLD_MS2) {
                    InternationalOrange
                } else {
                    TextPureWhite
                },
                modifier = Modifier.weight(1.1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(26.dp)
                    .background(SurfaceDivider)
            )
            VibroMetricCell(
                label = "峰值 g 值",
                value = String.format(Locale.US, "%.3f g", uiState.peakG),
                valueColor = TextPureWhite,
                modifier = Modifier.weight(0.95f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(26.dp)
                    .background(SurfaceDivider)
            )
            VibroMetricCell(
                label = "X / Y / Z",
                value = String.format(Locale.US, "%.1f / %.1f / %.1f", uiState.currentX, uiState.currentY, uiState.currentZ),
                valueColor = TextNeutralGray,
                modifier = Modifier.weight(1.25f)
            )
        }
    }
}

@Composable
private fun VibroActionBar(
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    onResetPeak: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onTogglePause,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("vibro_pause_resume_button"),
            shape = RoundedCornerShape(14.dp),
            border = if (isPaused) null else BorderStroke(0.8.dp, SurfaceBorderHighlight),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isPaused) PrecisionBlue else SurfaceControl,
                contentColor = if (isPaused) OnPrecisionBlue else TextPureWhite
            )
        ) {
            Icon(
                imageVector = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                contentDescription = null,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(if (isPaused) R.string.vibro_resume else R.string.vibro_pause),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }

        Button(
            onClick = onResetPeak,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("vibro_reset_peak_button"),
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
                text = stringResource(R.string.vibro_reset_peak),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VibroMetricCell(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextNeutralGray,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
