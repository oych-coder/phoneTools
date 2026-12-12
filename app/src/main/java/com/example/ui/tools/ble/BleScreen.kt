package com.example.ui.tools.ble

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BluetoothDisabled
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AdaptiveInstrumentContainer
import com.example.ui.components.MinimalTopBar
import com.example.ui.components.MinimalUnavailableView
import com.example.ui.components.PrecisionTopActionPill
import com.example.ui.components.WirelessActionGateCard
import com.example.ui.components.precisionInstrumentBackdrop
import com.example.ui.theme.CategoryWirelessAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.InternationalOrangeContainer
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.PrecisionGreen
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceSheet
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite

private fun requiredBlePermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )
    } else {
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}

private fun checkCoreBlePermissions(context: Context): Boolean {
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

private tailrec fun Context.findBleActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findBleActivity()
    else -> null
}

@Composable
fun BleScreen(
    viewModel: BleViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasPermission by remember { mutableStateOf(checkCoreBlePermissions(context)) }
    var requestedOnce by remember { mutableStateOf(false) }
    var showScannerConfigDialog by remember { mutableStateOf(false) }
    var showGlobalLogDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = checkCoreBlePermissions(context)
        hasPermission = granted
        requestedOnce = true
        if (granted) {
            viewModel.registerLifecycleObservers()
            viewModel.startScanIfReady()
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.registerLifecycleObservers()
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && !requestedOnce) {
            requestedOnce = true
            permissionLauncher.launch(requiredBlePermissions())
        }
    }

    // Rotation-safe lifecycle: preserve active multi-device GATT sessions & advertising during orientation change
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val granted = checkCoreBlePermissions(context)
                    hasPermission = granted
                    if (granted) {
                        viewModel.startScanIfReady()
                    } else {
                        viewModel.registerLifecycleObservers()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    val isRotating = context.findBleActivity()?.isChangingConfigurations == true
                    if (!isRotating) {
                        viewModel.pauseTransientScanning()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val isRotating = context.findBleActivity()?.isChangingConfigurations == true
            if (!isRotating) {
                viewModel.pauseTransientScanning()
            }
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
                    title = stringResource(R.string.tool_ble),
                    onNavigateBack = onNavigateBack,
                    actions = {
                        if (hasPermission && uiState.isBleSupported && uiState.isBluetoothEnabled) {
                            // Global engineering event log button
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showGlobalLogDialog = true
                                },
                                modifier = Modifier.testTag("ble_global_log_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Terminal,
                                    contentDescription = "查看 BLE 工程日志",
                                    tint = if (uiState.logs.isNotEmpty()) PrecisionBlue else TextNeutralGray
                                )
                            }

                            if (uiState.activeTab == BleWorkbenchTab.SCANNER) {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.clearDevices()
                                    },
                                    modifier = Modifier.testTag("ble_clear_list_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteSweep,
                                        contentDescription = "清空设备列表",
                                        tint = TextNeutralGray
                                    )
                                }
                                PrecisionTopActionPill(
                                    label = if (uiState.isScanning) "停止" else "扫描",
                                    containerColor = if (uiState.isScanning) InternationalOrangeContainer else PrecisionBlue,
                                    contentColor = if (uiState.isScanning) InternationalOrange else OnPrecisionBlue,
                                    borderColor = if (uiState.isScanning) InternationalOrange.copy(alpha = 0.45f) else Color.Transparent,
                                    testTag = "ble_scan_toggle_button",
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.toggleScan()
                                    }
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
                    !uiState.isBleSupported -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            MinimalUnavailableView(
                                icon = Icons.Outlined.BluetoothDisabled,
                                title = "当前设备不支持低功耗蓝牙 (BLE)",
                                description = "硬件未声明 FEATURE_BLUETOOTH_LE，无法执行 BLE 扫描、广播与 GATT 调试。"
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
                            val permHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                "Android 12+ 需要附近设备扫描、连接与广播权限（BLUETOOTH_SCAN / CONNECT / ADVERTISE）以启用 nRF Connect 全功能调试台。"
                            } else {
                                "当前系统版本需要精确定位权限以接收周边 BLE 广播报文。"
                            }
                            WirelessActionGateCard(
                                icon = Icons.Outlined.BluetoothSearching,
                                title = "需要蓝牙调试权限",
                                description = permHint,
                                primaryButtonText = "授予权限",
                                onPrimaryClick = { permissionLauncher.launch(requiredBlePermissions()) },
                                secondaryButtonText = "系统设置",
                                onSecondaryClick = {
                                    val intent = Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                    context.startActivity(intent)
                                },
                                testTagPrefix = "ble_permission"
                            )
                        }
                    }

                    !uiState.isBluetoothEnabled -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            WirelessActionGateCard(
                                icon = Icons.Outlined.BluetoothDisabled,
                                title = "蓝牙尚未开启",
                                description = "开启系统蓝牙后即可使用扫描、广播、本地 GATT Server 与多设备连接工作台。",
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
                                testTagPrefix = "ble_enable"
                            )
                        }
                    }

                    else -> {
                        AdaptiveInstrumentContainer(
                            portraitContent = { _, _ ->
                                BleWorkbenchScaffoldContent(
                                    uiState = uiState,
                                    isLandscape = false,
                                    viewModel = viewModel,
                                    onRequestAdvertisePermission = {
                                        permissionLauncher.launch(requiredBlePermissions())
                                    },
                                    onOpenScannerConfig = { showScannerConfigDialog = true }
                                )
                            },
                            landscapeContent = { _, _ ->
                                BleWorkbenchScaffoldContent(
                                    uiState = uiState,
                                    isLandscape = true,
                                    viewModel = viewModel,
                                    onRequestAdvertisePermission = {
                                        permissionLauncher.launch(requiredBlePermissions())
                                    },
                                    onOpenScannerConfig = { showScannerConfigDialog = true }
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showScannerConfigDialog) {
        BleScannerConfigDialog(
            config = uiState.scannerConfig,
            onUpdate = viewModel::updateScannerConfig,
            onDismiss = { showScannerConfigDialog = false }
        )
    }

    if (showGlobalLogDialog) {
        AlertDialog(
            onDismissRequest = { showGlobalLogDialog = false },
            containerColor = SurfaceSheet,
            title = { Text("全局 BLE 工程日志", style = MaterialTheme.typography.titleMedium, color = TextPureWhite) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    BleLogPanel(
                        logs = uiState.logs,
                        minLevel = uiState.minLogLevel,
                        deviceFilterMac = null,
                        onSelectMinLevel = viewModel::setMinLogLevel,
                        onClearLogs = viewModel::clearLogs,
                        exportTextProvider = { viewModel.formatLogsForExport(null) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showGlobalLogDialog = false }) {
                    Text("关闭", color = PrecisionBlue)
                }
            }
        )
    }
}

@Composable
private fun BleWorkbenchScaffoldContent(
    uiState: BleUiState,
    isLandscape: Boolean,
    viewModel: BleViewModel,
    onRequestAdvertisePermission: () -> Unit,
    onOpenScannerConfig: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (isLandscape) 12.dp else 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // nRF Connect 4-Tab Top Switcher: 扫描 / 广播 / 已连接(N) / 本机信息
        BleWorkbenchTopTabBar(
            activeTab = uiState.activeTab,
            connectedCount = uiState.sessionOrder.size,
            isAdvertising = uiState.advertiser.isAdvertising,
            onSelectTab = { tab ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.selectTab(tab)
            }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (uiState.activeTab) {
                BleWorkbenchTab.SCANNER -> BleScannerPane(
                    uiState = uiState,
                    isLandscape = isLandscape,
                    onUpdateConfig = viewModel::updateScannerConfig,
                    onOpenConfigDialog = onOpenScannerConfig,
                    onSelectDevice = viewModel::selectScannedDevice,
                    onConnect = viewModel::connectToDevice
                )

                BleWorkbenchTab.ADVERTISER -> BleAdvertiserPane(
                    uiState = uiState,
                    isLandscape = isLandscape,
                    onApplyPreset = viewModel::applyAdvertiserPreset,
                    onUpdateConfig = viewModel::updateAdvertiserConfig,
                    onToggleAdvertising = {
                        if (!viewModel.hasAdvertisePermission()) {
                            onRequestAdvertisePermission()
                        } else {
                            viewModel.toggleAdvertising()
                        }
                    },
                    onToggleGattServer = viewModel::toggleLocalGattServer,
                    onUpdateBatteryLevel = viewModel::updateLocalBatteryLevel,
                    onSendNusNotify = viewModel::sendLocalNusMessage
                )

                BleWorkbenchTab.CONNECTED -> BleConnectedPane(
                    uiState = uiState,
                    isLandscape = isLandscape,
                    viewModel = viewModel
                )

                BleWorkbenchTab.DEVICE_INFO -> BleDeviceInfoPane(
                    info = uiState.localDeviceInfo,
                    isLandscape = isLandscape,
                    onRefresh = viewModel::refreshLocalDeviceInfo
                )
            }
        }
    }
}

@Composable
private fun BleWorkbenchTopTabBar(
    activeTab: BleWorkbenchTab,
    connectedCount: Int,
    isAdvertising: Boolean,
    onSelectTab: (BleWorkbenchTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(SurfaceCard)
            .border(0.7.dp, SurfaceBorder, RoundedCornerShape(13.dp))
            .padding(4.dp)
            .testTag("ble_top_tab_bar"),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        BleWorkbenchTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val label = when (tab) {
                BleWorkbenchTab.CONNECTED -> if (connectedCount > 0) "已连接 ($connectedCount)" else "已连接"
                BleWorkbenchTab.ADVERTISER -> if (isAdvertising) "广播 ●" else "广播"
                else -> tab.label
            }
            val fgColor = when {
                selected -> PrecisionBlue
                tab == BleWorkbenchTab.ADVERTISER && isAdvertising -> PrecisionGreen
                else -> TextNeutralGray
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) PrecisionBlueContainer else Color.Transparent)
                    .border(
                        0.6.dp,
                        if (selected) PrecisionBlue.copy(alpha = 0.5f) else Color.Transparent,
                        RoundedCornerShape(9.dp)
                    )
                    .clickable { onSelectTab(tab) }
                    .testTag("ble_tab_${tab.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
