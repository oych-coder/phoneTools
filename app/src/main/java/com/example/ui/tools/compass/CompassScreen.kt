package com.example.ui.tools.compass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.outlined.ExploreOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.currentDisplayRotation
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryOrientationAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.InternationalOrangeContainer
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import androidx.compose.ui.graphics.Color
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun CompassScreen(
    viewModel: CompassViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current

    LaunchedEffect(configuration.orientation, configuration.screenWidthDp, configuration.screenHeightDp) {
        viewModel.updateDisplayRotation(context.currentDisplayRotation())
    }

    // Single debounced haptic pulse when aligned with North 0° (with hysteresis to prevent buzz loops)
    var northHapticArmed by remember { mutableStateOf(true) }
    LaunchedEffect(uiState.azimuthDegrees, uiState.isListening) {
        if (!uiState.isListening || uiState.sensorMode == CompassSensorMode.UNAVAILABLE) return@LaunchedEffect
        val normalized = ((uiState.azimuthDegrees % 360f) + 360f) % 360f
        val distToNorth = min(normalized, 360f - normalized)
        if (northHapticArmed && distToNorth <= 1.5f) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            northHapticArmed = false
        } else if (!northHapticArmed && distToNorth >= 5.0f) {
            northHapticArmed = true
        }
    }

    // Automatically unregister sensor listeners on pause or page exit to prevent background battery drain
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

    val modeLabel = when (uiState.sensorMode) {
        CompassSensorMode.ROTATION_VECTOR -> stringResource(R.string.compass_mode_fusion)
        CompassSensorMode.ACCEL_MAGNETIC_FALLBACK -> stringResource(R.string.compass_mode_fallback)
        CompassSensorMode.UNAVAILABLE -> stringResource(R.string.compass_mode_unavailable)
    }

    val roundedDeg = (uiState.azimuthDegrees.roundToInt() % 360 + 360) % 360
    val magValue = uiState.magneticFieldMicroTesla
    val isMagneticAbnormal = magValue != null && (magValue > 80f || magValue < 15f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .precisionInstrumentBackdrop(glowColor = CategoryOrientationAccent.copy(alpha = 0.14f))
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                MinimalTopBar(
                    title = stringResource(R.string.tool_compass),
                    onNavigateBack = onNavigateBack
                )
            }
        ) { innerPadding ->
            AdaptiveInstrumentContainer(
                modifier = Modifier.padding(innerPadding),
                portraitMaxWidth = 560.dp,
                portraitContent = { _, _ ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CompassCalibrationBanner(
                            visible = uiState.needsCalibration && uiState.sensorMode != CompassSensorMode.UNAVAILABLE
                        )

                        if (uiState.sensorMode == CompassSensorMode.UNAVAILABLE) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                MinimalUnavailableView(
                                    icon = Icons.Outlined.ExploreOff,
                                    title = stringResource(R.string.compass_unavailable_title),
                                    description = stringResource(R.string.compass_unavailable_desc)
                                )
                            }
                        } else {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                val dialDiameter = minOf(maxWidth, maxHeight) * 0.92f
                                CompassDialCanvas(
                                    azimuthDegrees = uiState.azimuthDegrees,
                                    dialSize = dialDiameter,
                                    modifier = Modifier.testTag("compass_dial_canvas")
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            CompassTelemetryCard(
                                roundedDeg = roundedDeg,
                                directionLabel = uiState.directionLabel,
                                magValue = magValue,
                                isMagneticAbnormal = isMagneticAbnormal
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = if (isMagneticAbnormal) {
                                    "$modeLabel · 检测到磁场异常干扰"
                                } else {
                                    "$modeLabel · 对准正北轻触提示"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isMagneticAbnormal) InternationalOrange else TextMutedGray
                            )

                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                },
                landscapeContent = { _, _ ->
                    if (uiState.sensorMode == CompassSensorMode.UNAVAILABLE) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            MinimalUnavailableView(
                                icon = Icons.Outlined.ExploreOff,
                                title = stringResource(R.string.compass_unavailable_title),
                                description = stringResource(R.string.compass_unavailable_desc)
                            )
                        }
                    } else {
                        LandscapeTwoPane(
                            leftWeight = 1f,
                            rightWeight = 1f,
                            spacing = 18.dp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                            leftPane = {
                                BoxWithConstraints(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val dialDiameter = minOf(maxWidth, maxHeight) * 0.95f
                                    CompassDialCanvas(
                                        azimuthDegrees = uiState.azimuthDegrees,
                                        dialSize = dialDiameter,
                                        modifier = Modifier.testTag("compass_dial_canvas")
                                    )
                                }
                            },
                            rightPane = {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    CompassCalibrationBanner(
                                        visible = uiState.needsCalibration
                                    )
                                    CompassTelemetryCard(
                                        roundedDeg = roundedDeg,
                                        directionLabel = uiState.directionLabel,
                                        magValue = magValue,
                                        isMagneticAbnormal = isMagneticAbnormal
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = if (isMagneticAbnormal) {
                                            "$modeLabel · 检测到磁场异常干扰"
                                        } else {
                                            "$modeLabel · 对准正北轻触提示"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isMagneticAbnormal) InternationalOrange else TextMutedGray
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
private fun CompassCalibrationBanner(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(InternationalOrangeContainer)
                .border(0.8.dp, InternationalOrange.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("compass_calibration_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = stringResource(R.string.compass_calibrate_warning),
                tint = InternationalOrange,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${stringResource(R.string.compass_calibrate_warning)} · 精度偏低",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = InternationalOrange
            )
        }
    }
}

@Composable
private fun CompassTelemetryCard(
    roundedDeg: Int,
    directionLabel: String,
    magValue: Float?,
    isMagneticAbnormal: Boolean
) {
    FlatInstrumentCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = SurfaceCard,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.compass_azimuth_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = String.format(Locale.US, "%03d°", roundedDeg),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (roundedDeg == 0) InternationalOrange else TextPureWhite
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(36.dp)
                    .background(SurfaceDivider)
            )

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.compass_direction_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = directionLabel,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPureWhite
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(36.dp)
                    .background(SurfaceDivider)
            )

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.compass_magnetic_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = magValue?.let { String.format(Locale.US, "%.1f μT", it) } ?: "-- μT",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (isMagneticAbnormal) InternationalOrange else TextPureWhite
                )
            }
        }
    }
}
