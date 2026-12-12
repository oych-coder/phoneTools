package com.example.ui.tools.classicbt

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothDisabled
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.components.PrecisionTopActionPill
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryWirelessAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.InternationalOrangeContainer
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import androidx.compose.ui.graphics.Color

private fun requiredClassicBtPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT
        )
    } else {
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}

private fun checkClassicBtPermissions(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }
}

@Composable
fun ClassicBtScreen(
    viewModel: ClassicBtViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasPermission by remember { mutableStateOf(checkClassicBtPermissions(context)) }
    var requestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = checkClassicBtPermissions(context)
        hasPermission = granted
        requestedOnce = true
        if (granted) {
            viewModel.activate()
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.activate()
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && !requestedOnce) {
            requestedOnce = true
            permissionLauncher.launch(requiredClassicBtPermissions())
        }
    }

    // Strict lifecycle rule: cancel discovery & release receivers/profile proxies on pause / stop / exit
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val granted = checkClassicBtPermissions(context)
                    hasPermission = granted
                    if (granted) {
                        viewModel.activate()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    viewModel.releaseAllResources()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.releaseAllResources()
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
                title = stringResource(R.string.tool_classic_bt),
                onNavigateBack = onNavigateBack,
                actions = {
                    if (hasPermission && uiState.isBluetoothSupported && uiState.isBluetoothEnabled) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.refreshPairedDevices()
                            },
                            modifier = Modifier.testTag("bt_refresh_paired_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "刷新已配对设备",
                                tint = TextNeutralGray
                            )
                        }
                        PrecisionTopActionPill(
                            label = if (uiState.isDiscovering) "停止" else "搜索周边",
                            containerColor = if (uiState.isDiscovering) InternationalOrangeContainer else PrecisionBlue,
                            contentColor = if (uiState.isDiscovering) InternationalOrange else OnPrecisionBlue,
                            borderColor = if (uiState.isDiscovering) InternationalOrange.copy(alpha = 0.45f) else Color.Transparent,
                            testTag = "bt_discovery_toggle_button",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleDiscovery()
                            }
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val gateOrUnavailableContent: (@Composable () -> Unit)? = when {
            !uiState.isBluetoothSupported -> {
                {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MinimalUnavailableView(
                            icon = Icons.Outlined.BluetoothDisabled,
                            title = "当前设备不支持经典蓝牙",
                            description = "未检测到系统蓝牙硬件适配器，无法读取已配对设备或发现周边终端。"
                        )
                    }
                }
            }

            !hasPermission -> {
                {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val permDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            "Android 12+ 需要「附近设备扫描与连接」权限以读取已配对终端及搜索周边经典蓝牙设备，退出后立即释放扫描资源。"
                        } else {
                            "当前系统版本需要精确定位权限以执行经典蓝牙设备发现，退出页面后立即停止搜索。"
                        }
                        WirelessActionGateCard(
                            icon = Icons.Outlined.BluetoothSearching,
                            title = "需要蓝牙权限",
                            description = permDesc,
                            primaryButtonText = "授予权限",
                            onPrimaryClick = { permissionLauncher.launch(requiredClassicBtPermissions()) },
                            secondaryButtonText = "系统设置",
                            onSecondaryClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                context.startActivity(intent)
                            },
                            testTagPrefix = "bt_permission"
                        )
                    }
                }
            }

            !uiState.isBluetoothEnabled -> {
                {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        WirelessActionGateCard(
                            icon = Icons.Outlined.BluetoothDisabled,
                            title = "蓝牙尚未开启",
                            description = "开启系统蓝牙后即可查看已配对终端链路状态，并发现周边音频、穿戴及计算机设备。",
                            primaryButtonText = "开启蓝牙",
                            onPrimaryClick = {
                                try {
                                    enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                } catch (_: Exception) {
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                                    } catch (_: Exception) {
                                    }
                                }
                            },
                            testTagPrefix = "bt_enable"
                        )
                    }
                }
            }

            else -> null
        }

        val headerControlCard: @Composable (Modifier) -> Unit = { cardMod ->
            FlatInstrumentCard(
                modifier = cardMod.testTag("bt_header_card"),
                containerColor = SurfaceCard,
                contentPadding = 12.dp
            ) {
                val tabs = ClassicBtTab.entries
                val segmentItems = listOf(
                    "已配对设备 (${uiState.pairedDevices.size})" to "bt_tab_paired",
                    "周边发现设备 (${uiState.discoveredDevices.size})" to "bt_tab_discovered"
                )
                MinimalSegmentRow(
                    items = segmentItems,
                    selectedIndex = tabs.indexOf(uiState.selectedTab),
                    onSelect = { idx ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectTab(tabs[idx])
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = uiState.statusNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.isDiscovering) PrecisionBlue else TextNeutralGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = uiState.adapterName,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMutedGray,
                        maxLines = 1
                    )
                }

                if (uiState.isDiscovering) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp)),
                        color = PrecisionBlue,
                        trackColor = SurfaceDivider
                    )
                }
            }
        }

        val deviceListCard: @Composable (Modifier) -> Unit = { listMod ->
            FlatInstrumentCard(
                modifier = listMod.testTag("bt_device_list_card"),
                containerColor = SurfaceCard,
                contentPadding = 12.dp
            ) {
                val list = uiState.activeList
                if (list.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = when {
                                    uiState.selectedTab == ClassicBtTab.PAIRED ->
                                        "当前系统暂无已配对的经典蓝牙设备"
                                    uiState.isDiscovering ->
                                        "正在搜索周边可被发现的经典蓝牙终端..."
                                    else ->
                                        "点击开始搜索周边可被发现的蓝牙终端"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMutedGray,
                                textAlign = TextAlign.Center
                            )
                            if (uiState.selectedTab == ClassicBtTab.DISCOVERED && !uiState.isDiscovering) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.startDiscovery()
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("bt_empty_start_discovery_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrecisionBlue,
                                        contentColor = OnPrecisionBlue
                                    )
                                ) {
                                    Text(
                                        text = "搜索周边设备",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("bt_device_lazy_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = list,
                            key = { "${uiState.selectedTab.name}_${it.macAddress}" }
                        ) { device ->
                            ClassicBtDeviceRow(
                                device = device,
                                isExpanded = uiState.expandedMac == device.macAddress,
                                onToggleExpand = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleExpanded(device.macAddress)
                                },
                                onBond = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.initiateBonding(device.macAddress)
                                }
                            )
                        }
                    }
                }
            }
        }

        AdaptiveInstrumentContainer(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            portraitContent = { _, _ ->
                if (gateOrUnavailableContent != null) {
                    gateOrUnavailableContent()
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        headerControlCard(Modifier.fillMaxWidth())
                        deviceListCard(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            },
            landscapeContent = { _, _ ->
                if (gateOrUnavailableContent != null) {
                    gateOrUnavailableContent()
                } else {
                    LandscapeTwoPane(
                        leftWeight = 0.78f,
                        rightWeight = 1.22f,
                        spacing = 12.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        leftPane = {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                headerControlCard(Modifier.fillMaxWidth())
                                FlatInstrumentCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    containerColor = SurfaceCard,
                                    contentPadding = 12.dp
                                ) {
                                    val connectedCount = uiState.pairedDevices.count { it.isConnected }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        ClassicBtStatPill("已配对", "${uiState.pairedDevices.size}", Modifier.weight(1f))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        ClassicBtStatPill("已连接", "$connectedCount", Modifier.weight(1f), highlight = connectedCount > 0)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        ClassicBtStatPill("已发现", "${uiState.discoveredDevices.size}", Modifier.weight(1f))
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "点击右侧设备条目可展开设备类码、已缓存协议配置（Profiles）并发起配对。",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMutedGray
                                    )
                                }
                            }
                        },
                        rightPane = {
                            deviceListCard(Modifier.fillMaxSize())
                        }
                    )
                }
            }
        )
    }
    }
}

@Composable
private fun ClassicBtStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) PrecisionBlueContainer else SurfaceRecessed)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (highlight) PrecisionBlue else TextPureWhite,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMutedGray,
            maxLines = 1
        )
    }
}

@Composable
private fun ClassicBtDeviceRow(
    device: ClassicBtDeviceItem,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onBond: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceRecessed)
            .border(
                width = if (isExpanded) 1.dp else 0.7.dp,
                color = if (isExpanded) PrecisionBlue.copy(alpha = 0.65f) else SurfaceBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onToggleExpand)
            .padding(12.dp)
            .testTag("bt_device_row_${device.macAddress}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (device.isConnected) PrecisionBlueContainer else SurfaceControl),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = classicCategoryIcon(device.category),
                    contentDescription = device.category.label,
                    tint = if (device.isConnected) PrecisionBlue else TextPureWhite,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (device.name.isNullOrBlank()) TextMutedGray else TextPureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "${device.category.label} · ${device.transportLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMutedGray,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = device.macAddress,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextNeutralGray,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                // Connection status pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when {
                                device.isConnected -> PrecisionBlueContainer
                                device.isBonding -> InternationalOrangeContainer
                                else -> SurfaceControl
                            }
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = device.connectionStatusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (device.isConnected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = when {
                            device.isConnected -> PrecisionBlue
                            device.isBonding -> InternationalOrange
                            device.isBonded -> TextNeutralGray
                            else -> TextMutedGray
                        },
                        maxLines = 1
                    )
                }

                // Signal strength (RSSI + bars) when discovered
                device.rssiDbm?.let { rssi ->
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$rssi dBm",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextNeutralGray
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        RssiSignalBars(rssiDbm = rssi, maxHeight = 12.dp)
                    }
                }
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.8.dp)
                        .background(SurfaceDivider)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "设备类码: ${device.deviceClassHex}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextNeutralGray
                    )
                    Text(
                        text = "传输制式: ${device.transportLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextNeutralGray
                    )
                }
                if (device.supportedProfiles.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceCard)
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "已缓存协议配置 (Profiles)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMutedGray
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = device.supportedProfiles.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextNeutralGray
                        )
                    }
                }
                if (!device.isBonded && !device.isBonding) {
                    Button(
                        onClick = onBond,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("bt_bond_button_${device.macAddress}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrecisionBlue,
                            contentColor = OnPrecisionBlue
                        )
                    ) {
                        Text(
                            text = "发起配对 (Pair)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

private fun classicCategoryIcon(category: ClassicBtDeviceCategory): ImageVector = when (category) {
    ClassicBtDeviceCategory.AUDIO -> Icons.Outlined.Headphones
    ClassicBtDeviceCategory.WEARABLE -> Icons.Outlined.Watch
    ClassicBtDeviceCategory.PHONE -> Icons.Outlined.Smartphone
    ClassicBtDeviceCategory.COMPUTER -> Icons.Outlined.Laptop
    ClassicBtDeviceCategory.PERIPHERAL -> Icons.Outlined.Keyboard
    ClassicBtDeviceCategory.IMAGING -> Icons.Outlined.CameraAlt
    ClassicBtDeviceCategory.OTHER -> Icons.Outlined.Bluetooth
}
