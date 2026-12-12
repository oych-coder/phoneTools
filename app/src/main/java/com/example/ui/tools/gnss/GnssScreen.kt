package com.example.ui.tools.gnss

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.preferences.CalibrationPreferences
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Color
import com.example.ui.components.AdaptiveInstrumentContainer
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryOrientationAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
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
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GnssScreen(
    viewModel: GnssViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedOnce by remember { mutableStateOf(false) }
    var showAltitudeSheet by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        hasLocationPermission = granted
        hasRequestedOnce = true
        if (granted) {
            viewModel.startListening()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission && !hasRequestedOnce) {
            hasRequestedOnce = true
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // Automatically unregister LocationManager & GnssStatus.Callback on pause or page exit
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    hasLocationPermission = granted
                    if (granted) {
                        viewModel.startListening()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    viewModel.stopListening()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (hasLocationPermission && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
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
                title = stringResource(R.string.tool_gnss),
                onNavigateBack = onNavigateBack,
                actions = {
                    if (hasLocationPermission) {
                        IconButton(
                            onClick = { showAltitudeSheet = true },
                            modifier = Modifier.testTag("gnss_altitude_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "海拔修正设置",
                                tint = TextPureWhite
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val openAppSettings = {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
            Unit
        }
        val requestPermissions = {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        AdaptiveInstrumentContainer(
            modifier = Modifier.padding(innerPadding),
            portraitMaxWidth = 600.dp,
            portraitContent = { _, _ ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!hasLocationPermission) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            GnssPermissionCard(
                                onOpenSettings = openAppSettings,
                                onRequestPermission = requestPermissions
                            )
                        }
                    } else {
                        GnssTelemetryHeaderCard(
                            uiState = uiState,
                            onOpenAltitudeSheet = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showAltitudeSheet = true
                            }
                        )
                        GnssGraphicCard(
                            uiState = uiState,
                            onSelectTab = { tab ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectChartTab(tab)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1.12f)
                        )
                        GnssSatelliteListCard(
                            satellites = uiState.satellites,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.88f)
                        )
                    }
                }
            },
            landscapeContent = { _, _ ->
                if (!hasLocationPermission) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.widthIn(max = 520.dp)) {
                            GnssPermissionCard(
                                onOpenSettings = openAppSettings,
                                onRequestPermission = requestPermissions
                            )
                        }
                    }
                } else {
                    LandscapeTwoPane(
                        leftWeight = 1.0f,
                        rightWeight = 1.15f,
                        spacing = 12.dp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        leftPane = {
                            GnssGraphicCard(
                                uiState = uiState,
                                onSelectTab = { tab ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectChartTab(tab)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        },
                        rightPane = {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GnssTelemetryHeaderCard(
                                    uiState = uiState,
                                    onOpenAltitudeSheet = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showAltitudeSheet = true
                                    }
                                )
                                GnssSatelliteListCard(
                                    satellites = uiState.satellites,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                )
                            }
                        }
                    )
                }
            }
        )
    }
    }

    // Manual Altitude Offset & Android 14+ Orthometric Correction Info Sheet
    if (showAltitudeSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAltitudeSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceSheet,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.testTag("gnss_altitude_sheet")
        ) {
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
                        text = "海拔正高与偏差设置",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPureWhite
                    )
                    val sign = if (uiState.manualAltitudeOffsetMeters >= 0f) "+" else ""
                    Text(
                        text = String.format(Locale.US, "%s%.1f m", sign, uiState.manualAltitudeOffsetMeters),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                        ),
                        color = PrecisionBlue
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                val converterStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    if (uiState.hasMslOrthometricCorrection) {
                        "已启用 Android 14+ AltitudeConverter 正高修正（EGM96/2008 大地水准面）"
                    } else {
                        "已支持 Android 14+ AltitudeConverter，待定位后自动应用正高修正"
                    }
                } else {
                    "当前系统低于 Android 14，默认显示 WGS84 椭球高，可手动叠加大地水准面偏差"
                }

                Text(
                    text = converterStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextNeutralGray
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.stepManualAltitudeOffset(-1.0f)
                        },
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Icon(Icons.Outlined.Remove, contentDescription = "减小偏差")
                    }

                    Slider(
                        value = uiState.manualAltitudeOffsetMeters,
                        onValueChange = viewModel::updateManualAltitudeOffset,
                        valueRange = CalibrationPreferences.MIN_GNSS_ALTITUDE_OFFSET_M..CalibrationPreferences.MAX_GNSS_ALTITUDE_OFFSET_M,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = PrecisionBlue,
                            activeTrackColor = PrecisionBlue,
                            inactiveTrackColor = SurfaceDivider
                        )
                    )

                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.stepManualAltitudeOffset(1.0f)
                        },
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "增大偏差")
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
                            viewModel.resetManualAltitudeOffset()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceControl,
                            contentColor = TextPureWhite
                        )
                    ) {
                        Text("归零 0.0 m", style = MaterialTheme.typography.titleSmall)
                    }

                    Button(
                        onClick = { showAltitudeSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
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

@Composable
private fun GnssPermissionCard(
    onOpenSettings: () -> Unit,
    onRequestPermission: () -> Unit
) {
    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gnss_permission_card"),
        containerColor = SurfaceCard,
        contentPadding = 22.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(PrecisionBlueContainer)
                    .border(0.8.dp, PrecisionBlue.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOff,
                    contentDescription = "需要精确定位权限",
                    tint = PrecisionBlue,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "需要精确定位权限",
                style = MaterialTheme.typography.titleLarge,
                color = TextPureWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "用于直读北斗/GPS/GLONASS/Galileo 卫星星历与载噪比信号，页面退出后立即关闭定位以节省电量。",
                style = MaterialTheme.typography.bodyMedium,
                color = TextNeutralGray,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("gnss_open_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.8.dp, SurfaceBorderHighlight),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceControl,
                        contentColor = TextPureWhite
                    )
                ) {
                    Text(
                        text = "系统设置",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("gnss_grant_permission_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionBlue,
                        contentColor = OnPrecisionBlue
                    )
                ) {
                    Text(
                        text = "授予权限",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun GnssTelemetryHeaderCard(
    uiState: GnssUiState,
    onOpenAltitudeSheet: () -> Unit
) {
    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gnss_telemetry_header"),
        containerColor = SurfaceCard,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val coordText = if (uiState.latitude != null && uiState.longitude != null) {
                String.format(Locale.US, "%.5f, %.5f", uiState.latitude, uiState.longitude)
            } else if (!uiState.isGpsProviderEnabled) {
                "系统位置服务未开启"
            } else {
                "搜星定位中..."
            }

            Text(
                text = coordText,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (!uiState.isGpsProviderEnabled) InternationalOrange else TextPureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (uiState.isDualFrequency) PrecisionBlueContainer else SurfaceControl
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("gnss_dual_freq_badge")
            ) {
                Text(
                    text = uiState.frequencyBandSummary,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = if (uiState.isDualFrequency) PrecisionBlue else TextNeutralGray,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val accText = uiState.accuracyMeters?.let { String.format(Locale.US, "±%.1f m", it) } ?: "-- m"
            val altText = uiState.effectiveAltitudeMeters?.let { String.format(Locale.US, "%.1f m", it) } ?: "-- m"
            val altTag = when {
                uiState.hasMslOrthometricCorrection && uiState.manualAltitudeOffsetMeters != 0f -> "正高+偏差"
                uiState.hasMslOrthometricCorrection -> "正高修正"
                uiState.manualAltitudeOffsetMeters != 0f -> "椭球+偏差"
                else -> "椭球高"
            }

            GnssCompactMetric("精度", accText)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenAltitudeSheet)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("gnss_altitude_metric_button")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "海拔 ($altTag)",
                        style = MaterialTheme.typography.labelSmall,
                        color = PrecisionBlue
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "调节海拔偏差",
                        tint = PrecisionBlue,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Text(
                    text = altText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPureWhite
                )
            }
            GnssCompactMetric("卫星", "${uiState.totalUsedCount}/${uiState.totalVisibleCount}")
        }
    }
}

@Composable
private fun GnssGraphicCard(
    uiState: GnssUiState,
    onSelectTab: (GnssChartTab) -> Unit,
    modifier: Modifier = Modifier
) {
    FlatInstrumentCard(
        modifier = modifier,
        containerColor = SurfaceCard,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceRecessed)
                .border(0.8.dp, SurfaceBorder, RoundedCornerShape(14.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GnssSegmentButton(
                label = "星空极坐标图",
                selected = uiState.selectedChartTab == GnssChartTab.SKY_PLOT,
                onClick = { onSelectTab(GnssChartTab.SKY_PLOT) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("gnss_tab_skyplot")
            )
            GnssSegmentButton(
                label = "信噪比 C/N0",
                selected = uiState.selectedChartTab == GnssChartTab.SNR_BARS,
                onClick = { onSelectTab(GnssChartTab.SNR_BARS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("gnss_tab_snr")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            uiState.constellationCounts.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(item.group.color)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${item.group.chineseName} ${item.usedCount}/${item.visibleCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextNeutralGray,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            if (uiState.selectedChartTab == GnssChartTab.SKY_PLOT) {
                val size = minOf(maxWidth, maxHeight) * 0.96f
                SkyPlotCanvas(
                    satellites = uiState.satellites,
                    plotSize = size,
                    modifier = Modifier.testTag("gnss_skyplot_canvas")
                )
            } else {
                SnrBarChartCanvas(
                    satellites = uiState.satellites,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("gnss_snr_canvas")
                )
            }
        }
    }
}

@Composable
private fun GnssSatelliteListCard(
    satellites: List<SatelliteInfo>,
    modifier: Modifier = Modifier
) {
    FlatInstrumentCard(
        modifier = modifier.testTag("gnss_satellite_list_card"),
        containerColor = SurfaceCard,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("星座 (●用/○见)", style = MaterialTheme.typography.labelSmall, color = TextMutedGray, modifier = Modifier.weight(1.25f), maxLines = 1)
            Text("PRN", style = MaterialTheme.typography.labelSmall, color = TextMutedGray, modifier = Modifier.weight(0.65f))
            Text("频段", style = MaterialTheme.typography.labelSmall, color = TextMutedGray, modifier = Modifier.weight(0.8f))
            Text("C/N0", style = MaterialTheme.typography.labelSmall, color = TextMutedGray, modifier = Modifier.weight(0.85f), textAlign = TextAlign.End)
            Text("仰角 / 方位", style = MaterialTheme.typography.labelSmall, color = TextMutedGray, modifier = Modifier.weight(1.35f), textAlign = TextAlign.End)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(SurfaceDivider)
        )

        if (satellites.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "正在扫描天空可见卫星（室内信号较弱请移至窗边）",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMutedGray,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("gnss_satellite_lazy_list")
            ) {
                items(
                    items = satellites,
                    key = { it.uniqueKey }
                ) { sat ->
                    SatelliteListRow(sat = sat)
                }
            }
        }
    }
}

@Composable
private fun GnssCompactMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMutedGray
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = TextPureWhite
        )
    }
}

@Composable
private fun GnssSegmentButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PrecisionBlue else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (selected) OnPrecisionBlue else TextNeutralGray
        )
    }
}

@Composable
private fun SatelliteListRow(sat: SatelliteInfo) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1.25f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (sat.usedInFix) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(sat.constellation.color)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .border(1.4.dp, sat.constellation.color, CircleShape)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = sat.constellation.shortCode,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = if (sat.usedInFix) TextPureWhite else TextNeutralGray
            )
        }

        Text(
            text = sat.svid.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = if (sat.usedInFix) TextPureWhite else TextNeutralGray,
            modifier = Modifier.weight(0.65f)
        )

        Text(
            text = sat.bandLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (sat.isSecondaryBand) PrecisionBlue else TextNeutralGray,
            modifier = Modifier.weight(0.8f)
        )

        Text(
            text = String.format(Locale.US, "%.1f", sat.cn0DbHz),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = if (sat.usedInFix) TextPureWhite else TextNeutralGray,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.85f)
        )

        Text(
            text = String.format(Locale.US, "%02d° / %03d°", sat.elevationDeg.toInt(), sat.azimuthDeg.toInt()),
            style = MaterialTheme.typography.labelSmall,
            color = TextMutedGray,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.35f)
        )
    }
}
