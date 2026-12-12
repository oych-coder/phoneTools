package com.example.ui.tools.altimeter

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.ui.components.MinimalTrendChartCard
import com.example.ui.components.MinimalUnavailableView
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryOrientationAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceBorderHighlight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.SurfaceSheet
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import androidx.compose.ui.graphics.Color
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AltimeterScreen(
    viewModel: AltimeterViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showCalibrationSheet by remember { mutableStateOf(false) }
    var showPressureChart by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (granted) {
            viewModel.startGpsReferenceIfPermitted()
        }
    }

    // Automatically unregister barometer & GPS listener on pause or page exit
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
                title = stringResource(R.string.tool_altimeter),
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        val delta = uiState.relativeDeltaMeters
        val deltaStr = delta?.let {
            val sign = if (it >= 0f) "+" else ""
            String.format(Locale.US, "%s%.1f m", sign, it)
        } ?: "-- m"

        val gpsValueStr = when {
            uiState.gpsAltitudeMeters != null -> String.format(Locale.US, "%.1f m", uiState.gpsAltitudeMeters)
            !uiState.hasLocationPermission -> "点击授权"
            !uiState.isGpsProviderEnabled -> "定位未开"
            else -> "搜星中"
        }

        val requestLocationPerm = {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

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
                    if (!uiState.hasBarometer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            MinimalUnavailableView(
                                icon = Icons.Outlined.SensorsOff,
                                title = "当前设备未配备气压传感器",
                                description = "气压海拔不可用，可启用下方 GPS 卫星海拔对照读数。",
                                modifier = Modifier.testTag("altimeter_unavailable_panel")
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            AltimeterGpsFallbackCard(
                                uiState = uiState,
                                onRequestLocation = requestLocationPerm
                            )
                        }
                    } else {
                        AltimeterHeroReadout(
                            uiState = uiState,
                            compact = false,
                            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
                        )

                        AltimeterMetricsBar(
                            uiState = uiState,
                            deltaStr = deltaStr,
                            gpsValueStr = gpsValueStr,
                            onRequestLocation = requestLocationPerm
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        AltimeterTrendChart(
                            uiState = uiState,
                            showPressureChart = showPressureChart,
                            onSelectPressureChart = { show ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showPressureChart = show
                            },
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        AltimeterActionBar(
                            uiState = uiState,
                            onSetZero = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.setRelativeZero()
                            },
                            onClearZero = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.clearRelativeZero()
                            },
                            onOpenCalibration = { showCalibrationSheet = true },
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }
            },
            landscapeContent = { _, _ ->
                if (!uiState.hasBarometer) {
                    LandscapeTwoPane(
                        leftWeight = 1f,
                        rightWeight = 1f,
                        spacing = 16.dp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        leftPane = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                MinimalUnavailableView(
                                    icon = Icons.Outlined.SensorsOff,
                                    title = "当前设备未配备气压传感器",
                                    description = "气压海拔不可用，可启用右侧 GPS 卫星海拔对照读数。",
                                    modifier = Modifier.testTag("altimeter_unavailable_panel")
                                )
                            }
                        },
                        rightPane = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                AltimeterGpsFallbackCard(
                                    uiState = uiState,
                                    onRequestLocation = requestLocationPerm
                                )
                            }
                        }
                    )
                } else {
                    LandscapeTwoPane(
                        leftWeight = 0.96f,
                        rightWeight = 1.04f,
                        spacing = 14.dp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        leftPane = {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AltimeterHeroReadout(
                                    uiState = uiState,
                                    compact = true,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                AltimeterMetricsBar(
                                    uiState = uiState,
                                    deltaStr = deltaStr,
                                    gpsValueStr = gpsValueStr,
                                    onRequestLocation = requestLocationPerm
                                )
                                AltimeterActionBar(
                                    uiState = uiState,
                                    onSetZero = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.setRelativeZero()
                                    },
                                    onClearZero = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.clearRelativeZero()
                                    },
                                    onOpenCalibration = { showCalibrationSheet = true }
                                )
                            }
                        },
                        rightPane = {
                            AltimeterTrendChart(
                                uiState = uiState,
                                showPressureChart = showPressureChart,
                                onSelectPressureChart = { show ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showPressureChart = show
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    )
                }
            }
        )
    }
    }

    // Sea-Level Pressure Calibration ModalBottomSheet
    if (showCalibrationSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCalibrationSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceSheet,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.testTag("altimeter_calibration_sheet")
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
                    text = "归零与气压基准校准",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPureWhite
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.altimeter_sea_level_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Relative Zeroing Quick Action Row inside Calibration Drawer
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
                            text = "相对高度零点",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextNeutralGray
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = uiState.relativeZeroMeters?.let {
                                String.format(Locale.US, "基准 %.1f m", it)
                            } ?: "未设置基准零点",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (uiState.relativeZeroMeters != null) PrecisionBlue else TextPureWhite
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (uiState.relativeZeroMeters != null) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.clearRelativeZero()
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SurfaceCard,
                                    contentColor = TextNeutralGray
                                )
                            ) {
                                Text("清除", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.setRelativeZero()
                            },
                            enabled = uiState.altitudeMeters != null,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrecisionBlue,
                                contentColor = OnPrecisionBlue
                            )
                        ) {
                            Text("当前归零", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = uiState.seaLevelInputText,
                    onValueChange = viewModel::onSeaLevelInputChanged,
                    singleLine = true,
                    suffix = {
                        Text(
                            text = "hPa",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextNeutralGray
                        )
                    },
                    isError = uiState.seaLevelInputError != null,
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE,
                        color = TextPureWhite
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            viewModel.applySeaLevelPressure()
                            if (viewModel.uiState.value.seaLevelInputError == null) {
                                showCalibrationSheet = false
                            }
                        }
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrecisionBlue,
                        unfocusedBorderColor = SurfaceDivider,
                        errorBorderColor = InternationalOrange,
                        focusedContainerColor = SurfaceControl,
                        unfocusedContainerColor = SurfaceControl
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("altimeter_sea_level_input")
                )

                if (uiState.seaLevelInputError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = uiState.seaLevelInputError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = InternationalOrange
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            keyboardController?.hide()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.resetSeaLevelPressure()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("altimeter_reset_pressure_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.altimeter_sea_level_reset),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Button(
                        onClick = {
                            keyboardController?.hide()
                            viewModel.applySeaLevelPressure()
                            if (viewModel.uiState.value.seaLevelInputError == null) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showCalibrationSheet = false
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("altimeter_apply_pressure_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrecisionBlue,
                            contentColor = OnPrecisionBlue
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.action_apply),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AltimeterGpsFallbackCard(
    uiState: AltimeterUiState,
    onRequestLocation: () -> Unit
) {
    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("altimeter_gps_fallback_card"),
        containerColor = SurfaceCard,
        contentPadding = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (uiState.hasGpsMslCorrection) "GPS 海拔（正高修正）" else "GPS 海拔对照",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = uiState.gpsAltitudeMeters?.let { String.format(Locale.US, "%.1f m", it) }
                        ?: when {
                            !uiState.hasLocationPermission -> "未开启定位权限"
                            !uiState.isGpsProviderEnabled -> "系统位置未开启"
                            else -> "搜星中..."
                        },
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (uiState.hasLocationPermission && !uiState.isGpsProviderEnabled && uiState.gpsAltitudeMeters == null) {
                        InternationalOrange
                    } else {
                        TextPureWhite
                    }
                )
            }
            if (!uiState.hasLocationPermission) {
                Button(
                    onClick = onRequestLocation,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionBlue,
                        contentColor = OnPrecisionBlue
                    )
                ) {
                    Text("启用 GPS", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun AltimeterHeroReadout(
    uiState: AltimeterUiState,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("altimeter_hero_card"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.altimeter_altitude_label),
            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = TextNeutralGray
        )
        Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = uiState.altitudeMeters?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                style = if (compact) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
                color = TextPureWhite
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "m",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                color = TextNeutralGray,
                modifier = Modifier.padding(bottom = if (compact) 4.dp else 8.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = String.format(Locale.US, "海平面参考气压 %.2f hPa", uiState.seaLevelPressureHpa),
            style = MaterialTheme.typography.labelMedium,
            color = TextMutedGray
        )
    }
}

@Composable
private fun AltimeterMetricsBar(
    uiState: AltimeterUiState,
    deltaStr: String,
    gpsValueStr: String,
    onRequestLocation: () -> Unit
) {
    val delta = uiState.relativeDeltaMeters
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
            AltimeterMetricCell(
                label = "当前气压",
                value = uiState.pressureHpa?.let { String.format(Locale.US, "%.1f hPa", it) } ?: "-- hPa",
                valueColor = TextPureWhite,
                modifier = Modifier.weight(1.1f)
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(28.dp)
                    .background(SurfaceDivider)
            )

            AltimeterMetricCell(
                label = "相对高差",
                value = deltaStr,
                valueColor = if (delta != null) PrecisionBlue else TextMutedGray,
                modifier = Modifier.weight(0.95f)
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(28.dp)
                    .background(SurfaceDivider)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !uiState.hasLocationPermission, onClick = onRequestLocation)
                    .padding(vertical = 2.dp)
                    .testTag("altimeter_gps_ref_cell"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (uiState.hasGpsMslCorrection) "GPS 正高" else "GPS 海拔",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = gpsValueStr,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = when {
                        uiState.gpsAltitudeMeters != null -> TextPureWhite
                        !uiState.hasLocationPermission -> PrecisionBlue
                        !uiState.isGpsProviderEnabled -> InternationalOrange
                        else -> TextMutedGray
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AltimeterTrendChart(
    uiState: AltimeterUiState,
    showPressureChart: Boolean,
    onSelectPressureChart: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    MinimalTrendChartCard(
        title = if (showPressureChart) "气压实时变化趋势 (hPa)" else stringResource(R.string.altimeter_trend_title),
        samples = if (showPressureChart) uiState.pressureHistory else uiState.altitudeHistory,
        unit = if (showPressureChart) "hPa" else "m",
        lineColor = PrecisionBlue,
        fractionDigits = if (showPressureChart) 2 else 1,
        headerAction = {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceRecessed)
                    .border(0.7.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (!showPressureChart) PrecisionBlue else Color.Transparent)
                        .clickable {
                            if (showPressureChart) onSelectPressureChart(false)
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                        .testTag("altimeter_chart_mode_altitude")
                ) {
                    Text(
                        text = "海拔",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (!showPressureChart) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (!showPressureChart) OnPrecisionBlue else TextNeutralGray
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (showPressureChart) PrecisionBlue else Color.Transparent)
                        .clickable {
                            if (!showPressureChart) onSelectPressureChart(true)
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                        .testTag("altimeter_chart_mode_pressure")
                ) {
                    Text(
                        text = "气压",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (showPressureChart) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (showPressureChart) OnPrecisionBlue else TextNeutralGray
                    )
                }
            }
        },
        modifier = modifier.testTag("altimeter_sparkline_card")
    )
}

@Composable
private fun AltimeterActionBar(
    uiState: AltimeterUiState,
    onSetZero: () -> Unit,
    onClearZero: () -> Unit,
    onOpenCalibration: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onSetZero,
            enabled = uiState.altitudeMeters != null,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("altimeter_set_zero_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(0.8.dp, SurfaceBorderHighlight),
            colors = ButtonDefaults.buttonColors(
                containerColor = SurfaceControl,
                contentColor = TextPureWhite
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.Flag,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.altimeter_set_zero),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1
            )
        }

        if (uiState.relativeZeroMeters != null) {
            FilledTonalIconButton(
                onClick = onClearZero,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("altimeter_clear_zero_button"),
                shape = RoundedCornerShape(14.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = SurfaceControl,
                    contentColor = TextNeutralGray
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.altimeter_clear_zero)
                )
            }
        }

        Button(
            onClick = onOpenCalibration,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("altimeter_open_calibration_button"),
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
                text = "气压校准",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AltimeterMetricCell(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextNeutralGray,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
