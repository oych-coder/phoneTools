package com.example.ui.tools.wifi

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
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
import com.example.ui.components.AdaptiveInstrumentContainer
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.MinimalSegmentRow
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.MinimalUnavailableView
import com.example.ui.components.RssiSignalBars
import com.example.ui.components.WirelessActionGateCard
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryWirelessAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.InternationalOrangeContainer
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.PrecisionGreen
import com.example.ui.theme.PrecisionGreenContainer
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WifiScreen(
    viewModel: WifiViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var requestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        hasPermission = granted
        requestedOnce = true
        if (granted) {
            viewModel.startScanning()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && !requestedOnce) {
            requestedOnce = true
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    hasPermission = granted
                    if (granted) {
                        viewModel.startScanning()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    viewModel.stopScanning()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopScanning()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .precisionInstrumentBackdrop(glowColor = CategoryWirelessAccent.copy(alpha = 0.14f))
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                MinimalTopBar(
                    title = stringResource(R.string.tool_wifi),
                    onNavigateBack = onNavigateBack,
                    actions = {
                        if (hasPermission && uiState.isWifiHardwareAvailable) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.triggerManualScan()
                                },
                                modifier = Modifier.testTag("wifi_manual_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "手动刷新扫描",
                                    tint = TextPureWhite
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleAutoScan()
                                },
                                modifier = Modifier.testTag("wifi_toggle_autoscan_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isAutoScanActive) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = if (uiState.isAutoScanActive) "暂停自动扫描" else "恢复自动扫描",
                                    tint = if (uiState.isAutoScanActive) PrecisionBlue else TextNeutralGray
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when {
                    !uiState.isWifiHardwareAvailable -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            MinimalUnavailableView(
                                icon = Icons.Outlined.WifiOff,
                                title = "当前设备不支持 WiFi 模块",
                                description = "未检测到无线网卡硬件，无法进行周边信道与热点扫描。"
                            )
                        }
                    }

                    !hasPermission -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            WirelessActionGateCard(
                                icon = Icons.Outlined.LocationOff,
                                title = "需要精确定位权限",
                                description = "Android 系统要求精确定位权限以读取周边 WiFi 接入点 SSID、协议标准、BSSID 与信道频宽，退出页面后立即停止扫描。",
                                primaryButtonText = "授予权限",
                                onPrimaryClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                                secondaryButtonText = "系统设置",
                                onSecondaryClick = {
                                    val intent = Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                    context.startActivity(intent)
                                },
                                testTagPrefix = "wifi_permission"
                            )
                        }
                    }

                    !uiState.isWifiEnabled -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            WirelessActionGateCard(
                                icon = Icons.Outlined.WifiOff,
                                title = "WLAN 尚未开启",
                                description = "请先在系统设置中开启 WiFi，即可实时分析 2.4 / 5 / 6 GHz 信道拥挤度、802.11 协议与厂商信息。",
                                primaryButtonText = "打开 WLAN 设置",
                                onPrimaryClick = {
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                                    } catch (_: Exception) {
                                    }
                                },
                                testTagPrefix = "wifi_enable"
                            )
                        }
                    }

                    else -> {
                        AdaptiveInstrumentContainer(
                            portraitContent = { _, _ ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    WifiControlHeaderCard(
                                        uiState = uiState,
                                        onSelectBand = { band ->
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.selectBand(band)
                                        }
                                    )

                                    uiState.connectedWifi?.let { connected ->
                                        ConnectedWifiBanner(
                                            summary = connected,
                                            compact = true
                                        )
                                    }

                                    WifiChannelChartCard(
                                        uiState = uiState,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(0.95f)
                                    )

                                    WifiAccessPointListCard(
                                        uiState = uiState,
                                        onSelectAp = { bssid ->
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.toggleSelectedAp(bssid)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1.1f)
                                    )
                                }
                            },
                            landscapeContent = { _, _ ->
                                LandscapeTwoPane(
                                    leftWeight = 1.0f,
                                    rightWeight = 1.18f,
                                    spacing = 12.dp,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    leftPane = {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            WifiControlHeaderCard(
                                                uiState = uiState,
                                                onSelectBand = { band ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.selectBand(band)
                                                }
                                            )
                                            WifiChannelChartCard(
                                                uiState = uiState,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(1f)
                                            )
                                        }
                                    },
                                    rightPane = {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            uiState.connectedWifi?.let { connected ->
                                                ConnectedWifiBanner(
                                                    summary = connected,
                                                    compact = true
                                                )
                                            }
                                            WifiAccessPointListCard(
                                                uiState = uiState,
                                                onSelectAp = { bssid ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.toggleSelectedAp(bssid)
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(1f)
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WifiControlHeaderCard(
    uiState: WifiUiState,
    onSelectBand: (WifiBand) -> Unit
) {
    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wifi_control_header"),
        containerColor = SurfaceCard,
        contentPadding = 10.dp
    ) {
        val bands = WifiBand.entries
        val segmentItems = listOf(
            "2.4G (${uiState.count24Ghz})" to "wifi_band_24",
            "5G (${uiState.count5Ghz})" to "wifi_band_5",
            "6G (${uiState.count6Ghz})" to "wifi_band_6"
        )
        MinimalSegmentRow(
            items = segmentItems,
            selectedIndex = bands.indexOf(uiState.selectedBand),
            onSelect = { idx -> onSelectBand(bands[idx]) }
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = if (uiState.isThrottled) InternationalOrange else TextMutedGray,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = uiState.statusNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.isThrottled) InternationalOrange else TextNeutralGray,
                    maxLines = if (uiState.isThrottled) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            uiState.lastUpdatedEpochMs?.let { ts ->
                val timeStr = remember(ts) {
                    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ts))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray
                )
            }
        }
    }
}

@Composable
private fun ConnectedWifiBanner(
    summary: ConnectedWifiSummary,
    compact: Boolean
) {
    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wifi_connected_banner"),
        containerColor = SurfaceCard,
        borderColor = PrecisionGreen.copy(alpha = 0.35f),
        contentPadding = if (compact) 10.dp else 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(PrecisionGreenContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Wifi,
                    contentDescription = "当前已连接 Wi-Fi",
                    tint = PrecisionGreen,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = summary.ssid,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    WifiStandardBadge(standard = summary.standard)
                }
                Spacer(modifier = Modifier.height(2.dp))
                val metaText = buildString {
                    append(summary.manufacturer)
                    append(" · ")
                    append("CH ${summary.channel}")
                    if (summary.linkSpeedMbps > 0) append(" · ${summary.linkSpeedMbps} Mbps")
                    summary.ipAddress?.let { append(" · $it") }
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextNeutralGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${summary.rssiDbm} dBm",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = PrecisionGreen
            )
        }
    }
}

@Composable
private fun WifiChannelChartCard(
    uiState: WifiUiState,
    modifier: Modifier = Modifier
) {
    FlatInstrumentCard(
        modifier = modifier.testTag("wifi_channel_chart_card"),
        containerColor = SurfaceCard,
        contentPadding = 10.dp
    ) {
        val rec = uiState.recommendation
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${uiState.selectedBand.label} 信道图 (dBm)",
                style = MaterialTheme.typography.bodySmall,
                color = TextNeutralGray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(PrecisionBlueContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("wifi_recommended_channel_badge")
            ) {
                val chText = rec.bestChannels.joinToString("/") { "CH $it" }
                Text(
                    text = "推荐 $chText · ${rec.crowdingSummary}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = PrecisionBlue,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceRecessed)
                .border(0.7.dp, SurfaceBorder.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                .padding(top = 4.dp, bottom = 2.dp, start = 2.dp, end = 4.dp)
        ) {
            WifiChannelChartCanvas(
                band = uiState.selectedBand,
                accessPoints = uiState.visibleAccessPoints,
                selectedBssid = uiState.selectedBssid,
                recommendedChannels = rec.bestChannels,
                modifier = Modifier.testTag("wifi_channel_canvas")
            )
        }
    }
}

@Composable
private fun WifiAccessPointListCard(
    uiState: WifiUiState,
    onSelectAp: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    FlatInstrumentCard(
        modifier = modifier.testTag("wifi_ap_list_card"),
        containerColor = SurfaceCard,
        contentPadding = 10.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "周边热点明细 (${uiState.visibleAccessPoints.size})",
                style = MaterialTheme.typography.bodySmall,
                color = TextNeutralGray
            )
            Text(
                text = "协议 · 厂商 · SSID/BSSID",
                style = MaterialTheme.typography.labelSmall,
                color = TextMutedGray
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(SurfaceDivider)
        )

        if (uiState.visibleAccessPoints.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (uiState.isScanning) {
                        "正在扫描 ${uiState.selectedBand.label} 热点..."
                    } else {
                        "当前 ${uiState.selectedBand.label} 频段未发现接入点，请切换频段或手动刷新"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMutedGray,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            val connectedBssid = uiState.connectedWifi?.bssid
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("wifi_ap_lazy_list")
            ) {
                items(
                    items = uiState.visibleAccessPoints,
                    key = { "${it.bssid}_${it.frequencyMhz}" }
                ) { ap ->
                    WifiAccessPointRow(
                        ap = ap,
                        isSelected = ap.bssid == uiState.selectedBssid,
                        isConnected = connectedBssid != null && ap.bssid.equals(connectedBssid, ignoreCase = true),
                        onClick = { onSelectAp(ap.bssid) }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.6.dp)
                            .background(SurfaceDivider.copy(alpha = 0.55f))
                    )
                }
            }
        }
    }
}

@Composable
private fun WifiStandardBadge(standard: WifiProtocolStandard) {
    val bg = if (standard.isHighGen) PrecisionBlueContainer else SurfaceControl
    val fg = if (standard.isHighGen) PrecisionBlue else TextNeutralGray
    val border = if (standard.isHighGen) PrecisionBlue.copy(alpha = 0.42f) else SurfaceDivider

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .border(0.5.dp, border, RoundedCornerShape(5.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = "${standard.ieeeLabel} · ${standard.generationLabel}",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun WifiAccessPointRow(
    ap: WifiAccessPoint,
    isSelected: Boolean,
    isConnected: Boolean,
    onClick: () -> Unit
) {
    val accentColor = wifiApColor(ap, isSelected)
    val rowBg = when {
        isSelected -> PrecisionBlueContainer.copy(alpha = 0.45f)
        isConnected -> PrecisionGreenContainer.copy(alpha = 0.25f)
        else -> SurfaceCard
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag("wifi_ap_row_${ap.bssid}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isConnected) PrecisionGreen else accentColor)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            // Line 1: Full SSID + Connected pill + Security badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = ap.ssid,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (ap.isHiddenSsid) TextMutedGray else TextPureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isConnected) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(PrecisionGreenContainer)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "已连接",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrecisionGreen
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            if (ap.security.isWeak) InternationalOrangeContainer else SurfaceControl
                        )
                        .border(
                            width = 0.5.dp,
                            color = if (ap.security.isWeak) InternationalOrange.copy(alpha = 0.4f) else SurfaceDivider,
                            shape = RoundedCornerShape(5.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = ap.security.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ap.security.isWeak) InternationalOrange else TextNeutralGray
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Line 2: 802.11 Protocol Badge + Manufacturer
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WifiStandardBadge(standard = ap.standard)
                Icon(
                    imageVector = Icons.Outlined.Router,
                    contentDescription = null,
                    tint = TextMutedGray,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = ap.manufacturer,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = if (ap.isRandomizedMac) TextMutedGray else TextNeutralGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(3.dp))

            // Line 3: BSSID + Band/Channel/Width
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = ap.bssid,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray,
                    maxLines = 1
                )
                Text(
                    text = "CH ${ap.primaryChannel} · ${ap.channelWidthMhz}MHz",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) PrecisionBlue else TextNeutralGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${ap.rssiDbm} dBm",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (ap.rssiDbm >= -65) TextPureWhite else TextNeutralGray
                )
                Spacer(modifier = Modifier.width(5.dp))
                RssiSignalBars(rssiDbm = ap.rssiDbm)
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${ap.frequencyMhz} MHz",
                style = MaterialTheme.typography.labelSmall,
                color = TextMutedGray
            )
        }
    }
}
