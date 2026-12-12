package com.example.ui.tools.temperature

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.os.Build
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryMeasurementAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemperatureScreen(
    viewModel: TemperatureViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToBle: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    var showBleHygroSheet by remember { mutableStateOf(false) }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
        if (granted) {
            viewModel.triggerQuickBleHygrometerScan()
        }
    }

    val triggerBleQuickScan: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val required = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        val granted = required.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (granted) {
            viewModel.triggerQuickBleHygrometerScan()
        } else {
            blePermissionLauncher.launch(required)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.refreshOutdoorWeather()
        } else {
            viewModel.onOutdoorLocationPermissionDenied()
        }
    }

    val triggerOutdoorRefresh: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            viewModel.refreshOutdoorWeather()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    // Strictly release ambient temperature sensor and battery broadcast receiver on pause / page exit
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

    val isCriticalThermal = uiState.thermalLevel == ThermalStateLevel.OVERHEAT ||
        uiState.thermalLevel == ThermalStateLevel.WARM
    val heroValueColor = if (isCriticalThermal) InternationalOrange else TextPureWhite
    val chartColor = if (uiState.thermalLevel == ThermalStateLevel.OVERHEAT) InternationalOrange else PrecisionBlue

    Box(
        modifier = Modifier
            .fillMaxSize()
            .precisionInstrumentBackdrop(glowColor = CategoryMeasurementAccent.copy(alpha = 0.14f))
    ) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            MinimalTopBar(
                title = stringResource(R.string.tool_temperature),
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        val openBleHygroSheet = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            showBleHygroSheet = true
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
                    TemperatureHeroReadout(
                        uiState = uiState,
                        heroValueColor = heroValueColor,
                        isCriticalThermal = isCriticalThermal,
                        compact = false,
                        modifier = Modifier.padding(top = 10.dp, bottom = 18.dp)
                    )

                    MinimalTrendChartCard(
                        title = stringResource(R.string.temp_battery_trend_title),
                        samples = uiState.batteryHistory,
                        unit = "°C",
                        lineColor = chartColor,
                        fractionDigits = 1,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("temp_sparkline_card")
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    TemperatureStatusStripCard(
                        uiState = uiState,
                        onRefreshOutdoor = triggerOutdoorRefresh,
                        onOpenBleHygro = openBleHygroSheet,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            },
            landscapeContent = { _, _ ->
                LandscapeTwoPane(
                    leftWeight = 0.96f,
                    rightWeight = 1.04f,
                    spacing = 14.dp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    leftPane = {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TemperatureHeroReadout(
                                uiState = uiState,
                                heroValueColor = heroValueColor,
                                isCriticalThermal = isCriticalThermal,
                                compact = true
                            )
                            TemperatureStatusStripCard(
                                uiState = uiState,
                                onRefreshOutdoor = triggerOutdoorRefresh,
                                onOpenBleHygro = openBleHygroSheet
                            )
                        }
                    },
                    rightPane = {
                        MinimalTrendChartCard(
                            title = stringResource(R.string.temp_battery_trend_title),
                            samples = uiState.batteryHistory,
                            unit = "°C",
                            lineColor = chartColor,
                            fractionDigits = 1,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("temp_sparkline_card")
                        )
                    }
                )
            }
        )
    }
    }

    if (showBleHygroSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showBleHygroSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceSheet,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.testTag("temp_ble_hygro_sheet")
        ) {
            val hygro = uiState.bleHygrometer
            val isScanning = uiState.bleHygrometerScanState is BleHygrometerScanState.Scanning

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "BLE 蓝牙温湿度计联动",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPureWhite
                    )
                    if (hygro != null) {
                        Text(
                            text = hygro.protocol,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = PrecisionBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (hygro == null) {
                    Text(
                        text = "支持自动识别标准 BLE 环境传感广播协议（0xFE95 / 0x181A / 0xFCD2），并在 BLE 调试页扫描后自动同步至此处。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextNeutralGray
                    )
                } else {
                    val timeStr = remember(hygro.updatedAtMs) {
                        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(hygro.updatedAtMs))
                    }
                    FlatInstrumentCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = SurfaceRecessed,
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = hygro.deviceName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPureWhite
                                )
                                Text(
                                    text = "${hygro.macAddress} · ${hygro.rssiDbm} dBm",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMutedGray
                                )
                            }
                            Text(
                                text = timeStr,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMutedGray
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatusStripSlot(
                                label = "温度",
                                value = hygro.temperatureCelsius?.let { String.format(Locale.US, "%.1f °C", it) } ?: "--",
                                valueColor = TextPureWhite,
                                modifier = Modifier.weight(1f)
                            )
                            StatusStripSlot(
                                label = "湿度",
                                value = hygro.humidityPercent?.let { String.format(Locale.US, "%.1f %%", it) } ?: "--",
                                valueColor = TextPureWhite,
                                modifier = Modifier.weight(1f)
                            )
                            StatusStripSlot(
                                label = "电量",
                                value = hygro.batteryPercent?.let { "$it%" } ?: "--",
                                valueColor = TextPureWhite,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (isScanning) {
                                viewModel.stopBleHygrometerScan()
                            } else {
                                triggerBleQuickScan()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("temp_ble_quick_scan_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.8.dp, SurfaceBorderHighlight),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Text(
                            text = if (isScanning) "停止扫描" else "快速扫描广播",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Button(
                        onClick = {
                            showBleHygroSheet = false
                            onNavigateToBle()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("temp_open_ble_debugger_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrecisionBlue,
                            contentColor = OnPrecisionBlue
                        )
                    ) {
                        Text(
                            text = "前往 BLE 调试",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TemperatureHeroReadout(
    uiState: TemperatureUiState,
    heroValueColor: Color,
    isCriticalThermal: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("temp_battery_card"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.temp_battery_title),
            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = TextNeutralGray
        )
        Spacer(modifier = Modifier.height(if (compact) 2.dp else 6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = uiState.batteryTempCelsius?.let { String.format(Locale.US, "%.1f", it) } ?: "--.-",
                style = if (compact) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
                color = heroValueColor
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "°C",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                color = TextNeutralGray,
                modifier = Modifier.padding(bottom = if (compact) 4.dp else 8.dp)
            )
        }
        Spacer(modifier = Modifier.height(if (compact) 4.dp else 8.dp))

        val metaDetails = buildList {
            add(uiState.thermalStatusLabel)
            uiState.batteryLevelPercent?.let { add("电量 $it%") }
            uiState.batteryVoltageMv?.let { add(String.format(Locale.US, "%.2fV", it / 1000f)) }
        }.joinToString(" · ")

        Text(
            text = metaDetails,
            style = MaterialTheme.typography.labelMedium,
            color = if (isCriticalThermal) InternationalOrange else TextNeutralGray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TemperatureStatusStripCard(
    uiState: TemperatureUiState,
    onRefreshOutdoor: () -> Unit,
    onOpenBleHygro: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlatInstrumentCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("temp_bottom_status_strip"),
        containerColor = SurfaceCard,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatusStripSlot(
                label = "环境温度",
                value = if (uiState.hasAmbientSensor) {
                    uiState.ambientTempCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--.-°C"
                } else {
                    "无传感器"
                },
                valueColor = if (uiState.hasAmbientSensor) TextPureWhite else TextMutedGray,
                modifier = Modifier
                    .weight(0.95f)
                    .testTag("temp_ambient_card")
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(42.dp)
                    .background(SurfaceDivider)
            )

            val weatherValue: String
            val weatherSubValue: String?
            val weatherColor: Color
            when (val ws = uiState.outdoorWeatherState) {
                OutdoorWeatherState.Idle -> {
                    weatherValue = "点击刷新"
                    weatherSubValue = "气温 · 体感 · 湿度"
                    weatherColor = PrecisionBlue
                }
                OutdoorWeatherState.Loading -> {
                    weatherValue = "获取中..."
                    weatherSubValue = "同步当地气象"
                    weatherColor = PrecisionBlue
                }
                is OutdoorWeatherState.Success -> {
                    weatherValue = String.format(Locale.US, "%.1f°C", ws.snapshot.temperatureCelsius)
                    weatherSubValue = String.format(
                        Locale.US,
                        "体感 %.1f° · %d%%",
                        ws.snapshot.apparentTemperatureCelsius,
                        ws.snapshot.relativeHumidityPercent
                    )
                    weatherColor = TextPureWhite
                }
                is OutdoorWeatherState.Error -> {
                    weatherValue = ws.message
                    weatherSubValue = "点击重试"
                    weatherColor = InternationalOrange
                }
            }

            Column(
                modifier = Modifier
                    .weight(1.45f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onRefreshOutdoor)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("temp_ext_weather_card"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "室外气象温度",
                        style = MaterialTheme.typography.bodySmall,
                        color = PrecisionBlue,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "刷新室外气象温度",
                        tint = PrecisionBlue,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = weatherValue,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = weatherColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (weatherSubValue != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = weatherSubValue,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextNeutralGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(42.dp)
                    .background(SurfaceDivider)
            )

            val hygro = uiState.bleHygrometer
            val bleScanState = uiState.bleHygrometerScanState
            val bleValue: String
            val bleValueColor: Color
            when {
                bleScanState is BleHygrometerScanState.Scanning -> {
                    bleValue = "扫描中..."
                    bleValueColor = PrecisionBlue
                }
                hygro != null && hygro.temperatureCelsius != null -> {
                    bleValue = if (hygro.humidityPercent != null) {
                        String.format(Locale.US, "%.1f° %.0f%%", hygro.temperatureCelsius, hygro.humidityPercent)
                    } else {
                        String.format(Locale.US, "%.1f°C", hygro.temperatureCelsius)
                    }
                    bleValueColor = TextPureWhite
                }
                hygro != null && hygro.isEncrypted -> {
                    bleValue = "已加密"
                    bleValueColor = InternationalOrange
                }
                bleScanState is BleHygrometerScanState.Notice -> {
                    bleValue = bleScanState.message
                    bleValueColor = InternationalOrange
                }
                else -> {
                    bleValue = "点击同步"
                    bleValueColor = PrecisionBlue
                }
            }

            Column(
                modifier = Modifier
                    .weight(1.15f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenBleHygro)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("temp_ext_ble_card"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "BLE 温湿度",
                        style = MaterialTheme.typography.bodySmall,
                        color = PrecisionBlue,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Outlined.BluetoothSearching,
                        contentDescription = "BLE 温湿度计联动",
                        tint = PrecisionBlue,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = bleValue,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = bleValueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StatusStripSlot(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextNeutralGray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (valueColor == TextPureWhite) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
