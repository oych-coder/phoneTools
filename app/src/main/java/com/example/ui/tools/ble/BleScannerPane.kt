package com.example.ui.tools.ble

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.components.RssiSignalBars
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnPrecisionBlue
import com.example.ui.theme.PrecisionBlue
import com.example.ui.theme.PrecisionBlueContainer
import com.example.ui.theme.PrecisionGreen
import com.example.ui.theme.PrecisionGreenContainer
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceRecessed
import com.example.ui.theme.SurfaceSheet
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import java.util.Locale

@Composable
fun BleScannerPane(
    uiState: BleUiState,
    isLandscape: Boolean,
    onUpdateConfig: ((BleScannerConfig) -> BleScannerConfig) -> Unit,
    onOpenConfigDialog: () -> Unit,
    onSelectDevice: (String) -> Unit,
    onConnect: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val filtered = uiState.filteredDevices
    val selectedDevice = filtered.firstOrNull { it.macAddress == uiState.selectedScanMac }

    if (isLandscape) {
        LandscapeTwoPane(
            leftWeight = 1.08f,
            rightWeight = 1.0f,
            spacing = 10.dp,
            leftPane = {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BleScannerFilterCard(
                        uiState = uiState,
                        onUpdateConfig = onUpdateConfig,
                        onOpenConfigDialog = onOpenConfigDialog
                    )
                    BleScannerListCard(
                        uiState = uiState,
                        filtered = filtered,
                        isLandscape = true,
                        onSelectDevice = onSelectDevice,
                        onConnect = onConnect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            },
            rightPane = {
                FlatInstrumentCard(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("ble_scanner_detail_pane"),
                    containerColor = SurfaceCard,
                    contentPadding = 12.dp
                ) {
                    if (selectedDevice == null) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "在左侧点击任意 BLE 设备，即可在此查看完整 AD 广播结构、PHY 参数与原始 HEX 并发起连接",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMutedGray,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedDevice.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPureWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${selectedDevice.macAddress} · ${selectedDevice.bondStateLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextNeutralGray
                                    )
                                }
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onConnect(selectedDevice.macAddress)
                                    },
                                    enabled = selectedDevice.isConnectable,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrecisionBlue,
                                        contentColor = OnPrecisionBlue
                                    ),
                                    modifier = Modifier.testTag("ble_connect_button_${selectedDevice.macAddress}")
                                ) {
                                    Text("CONNECT", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                                }
                            }
                            BleDeviceAdInspectorContent(device = selectedDevice)
                        }
                    }
                }
            }
        )
    } else {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BleScannerFilterCard(
                uiState = uiState,
                onUpdateConfig = onUpdateConfig,
                onOpenConfigDialog = onOpenConfigDialog
            )
            BleScannerListCard(
                uiState = uiState,
                filtered = filtered,
                isLandscape = false,
                onSelectDevice = onSelectDevice,
                onConnect = onConnect,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

@Composable
private fun BleScannerFilterCard(
    uiState: BleUiState,
    onUpdateConfig: ((BleScannerConfig) -> BleScannerConfig) -> Unit,
    onOpenConfigDialog: () -> Unit
) {
    val cfg = uiState.scannerConfig
    val haptic = LocalHapticFeedback.current

    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_filter_bar"),
        containerColor = SurfaceCard,
        contentPadding = 10.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceRecessed)
                    .border(0.7.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "过滤设备",
                    tint = TextMutedGray,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (cfg.filterQuery.isEmpty()) {
                        Text(
                            text = "过滤名称 / MAC / 厂商 / UUID",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMutedGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = cfg.filterQuery,
                        onValueChange = { q -> onUpdateConfig { it.copy(filterQuery = q) } },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = TextPureWhite),
                        cursorBrush = SolidColor(PrecisionBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ble_filter_input")
                    )
                }
                if (cfg.filterQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "清除过滤",
                        tint = TextNeutralGray,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onUpdateConfig { it.copy(filterQuery = "") } }
                    )
                }
            }

            // Scanner Config button (nRF Connect Scanner Settings)
            Row(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceControl)
                    .border(0.7.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenConfigDialog()
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("ble_scanner_config_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "扫描器配置",
                    tint = PrecisionBlue,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "配置",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = PrecisionBlue
                )
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val rssiSteps = listOf(-100, -90, -80, -70, -60)
            ScannerQuickFilterChip(
                label = if (cfg.minRssiThreshold <= -100) "RSSI 全部" else "≥${cfg.minRssiThreshold} dBm",
                active = cfg.minRssiThreshold > -100,
                testTag = "ble_rssi_filter_chip",
                onClick = {
                    val next = rssiSteps[(rssiSteps.indexOf(cfg.minRssiThreshold) + 1) % rssiSteps.size]
                    onUpdateConfig { it.copy(minRssiThreshold = next) }
                }
            )
            ScannerQuickFilterChip(
                label = "仅可连接",
                active = cfg.onlyConnectable,
                testTag = "ble_connectable_filter_chip",
                onClick = { onUpdateConfig { it.copy(onlyConnectable = !it.onlyConnectable) } }
            )
            ScannerQuickFilterChip(
                label = "仅具名",
                active = cfg.onlyNamed,
                testTag = "ble_named_filter_chip",
                onClick = { onUpdateConfig { it.copy(onlyNamed = !it.onlyNamed) } }
            )
            ScannerQuickFilterChip(
                label = "温湿度计 (${uiState.hygrometerCount})",
                active = cfg.onlyHygrometers,
                testTag = "ble_hygro_filter_chip",
                onClick = { onUpdateConfig { it.copy(onlyHygrometers = !it.onlyHygrometers) } }
            )
        }
    }
}

@Composable
private fun ScannerQuickFilterChip(
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) PrecisionBlueContainer else SurfaceControl)
            .border(
                0.6.dp,
                if (active) PrecisionBlue.copy(alpha = 0.45f) else SurfaceBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal),
            color = if (active) PrecisionBlue else TextNeutralGray,
            maxLines = 1
        )
    }
}

@Composable
private fun BleScannerListCard(
    uiState: BleUiState,
    filtered: List<BleScannedDevice>,
    isLandscape: Boolean,
    onSelectDevice: (String) -> Unit,
    onConnect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    FlatInstrumentCard(
        modifier = modifier.testTag("ble_device_list_card"),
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
                text = uiState.statusNotice,
                style = MaterialTheme.typography.labelSmall,
                color = if (uiState.isScanning) PrecisionBlue else TextNeutralGray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${filtered.size} 台",
                style = MaterialTheme.typography.labelSmall,
                color = TextMutedGray
            )
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (uiState.isScanning) {
                        "正在监听周边低功耗蓝牙广播包（支持 Legacy / BLE 5 扩展广播及温湿度计自动解析）..."
                    } else {
                        "暂无匹配设备，点击右上角「扫描」开始捕获"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMutedGray,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ble_device_lazy_list"),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(
                    items = filtered,
                    key = { it.macAddress }
                ) { device ->
                    val isSelected = uiState.selectedScanMac == device.macAddress
                    val isAlreadyConnected = uiState.sessions[device.macAddress]?.status == BleConnectionStatus.CONNECTED
                    BleDeviceCardRow(
                        device = device,
                        isSelected = isSelected,
                        isAlreadyConnected = isAlreadyConnected,
                        showInlineExpansion = !isLandscape && isSelected,
                        onToggleSelect = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectDevice(device.macAddress)
                        },
                        onConnect = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onConnect(device.macAddress)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BleDeviceCardRow(
    device: BleScannedDevice,
    isSelected: Boolean,
    isAlreadyConnected: Boolean,
    showInlineExpansion: Boolean,
    onToggleSelect: () -> Unit,
    onConnect: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(SurfaceRecessed)
            .border(
                width = if (isSelected) 1.dp else 0.7.dp,
                color = if (isSelected) PrecisionBlue.copy(alpha = 0.65f) else SurfaceBorder,
                shape = RoundedCornerShape(13.dp)
            )
            .clickable(onClick = onToggleSelect)
            .padding(10.dp)
            .testTag("ble_device_row_${device.macAddress}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (device.hygrometerReading != null) PrecisionBlueContainer else SurfaceControl),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = bleCategoryIcon(device.category),
                    contentDescription = device.category.label,
                    tint = if (device.hygrometerReading != null) PrecisionBlue else TextPureWhite,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(modifier = Modifier.width(9.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (device.name.isNullOrBlank()) TextMutedGray else TextPureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isAlreadyConnected) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(PrecisionGreenContainer)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text("已连", style = MaterialTheme.typography.labelSmall, color = PrecisionGreen)
                        }
                    }
                    if (!device.isLegacy) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(PrecisionBlueContainer)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text("BLE 5", style = MaterialTheme.typography.labelSmall, color = PrecisionBlue)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                val meta = buildString {
                    append(device.macAddress)
                    device.vendorName?.let { append(" · $it") }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextNeutralGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                device.hygrometerReading?.let { hygro ->
                    Spacer(modifier = Modifier.height(4.dp))
                    val readingText = buildString {
                        append(hygro.protocol)
                        if (hygro.isEncrypted) {
                            append(" · 广播已加密")
                        } else {
                            hygro.temperatureCelsius?.let { append(String.format(Locale.US, " · %.1f°C", it)) }
                            hygro.humidityPercent?.let { append(String.format(Locale.US, " · %.0f%%", it)) }
                            hygro.batteryPercent?.let { append(" · $it%") }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(PrecisionBlueContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = readingText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = PrecisionBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${device.rssiDbm} dBm",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (device.rssiDbm >= -70) TextPureWhite else TextNeutralGray
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    RssiSignalBars(rssiDbm = device.rssiDbm)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = device.advIntervalMs?.let { "$it ms" } ?: "-- ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray
                )
            }
        }

        AnimatedVisibility(visible = showInlineExpansion) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 9.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.7.dp)
                        .background(SurfaceDivider)
                )
                BleDeviceAdInspectorContent(device = device)
                Button(
                    onClick = onConnect,
                    enabled = device.isConnectable,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("ble_connect_button_${device.macAddress}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionBlue,
                        contentColor = OnPrecisionBlue,
                        disabledContainerColor = SurfaceControl,
                        disabledContentColor = TextMutedGray
                    )
                ) {
                    Text(
                        text = if (device.isConnectable) {
                            if (isAlreadyConnected) "查看已连接会话" else "连接 (CONNECT)"
                        } else "不可连接（仅广播）",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun BleDeviceAdInspectorContent(device: BleScannedDevice) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "类型: ${if (device.isLegacy) "Legacy" else "Extended"} · PHY: ${device.primaryPhyLabel}${device.secondaryPhyLabel?.let { "/$it" } ?: ""}",
                style = MaterialTheme.typography.labelSmall,
                color = TextNeutralGray
            )
            Text(
                text = "Tx: ${device.txPowerDbm?.let { "$it dBm" } ?: "N/A"}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMutedGray
            )
        }

        if (device.adStructures.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceCard)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "AD 数据结构解析 (${device.adStructures.size})",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = PrecisionBlue
                )
                device.adStructures.forEach { ad ->
                    val typeHex = String.format(Locale.US, "0x%02X", ad.typeCode)
                    Text(
                        text = "[$typeHex ${ad.typeName}] ${ad.decoded}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPureWhite
                    )
                    if (ad.hexValue.isNotBlank()) {
                        Text(
                            text = "  HEX: ${ad.hexValue}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = TextMutedGray
                        )
                    }
                }
            }
        }

        if (device.serviceUuids.isNotEmpty()) {
            BleDetailBlock(label = "Service UUIDs", value = device.serviceUuids.joinToString(" · "))
        }

        BleDetailBlock(
            label = "Raw Advertising Bytes (HEX)",
            value = device.rawAdvHex.ifBlank { "N/A" }
        )
    }
}

@Composable
private fun BleDetailBlock(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceCard)
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = TextNeutralGray
        )
    }
}

@Composable
fun BleScannerConfigDialog(
    config: BleScannerConfig,
    onUpdate: ((BleScannerConfig) -> BleScannerConfig) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSheet,
        title = {
            Text("扫描器参数配置 (Scanner Config)", style = MaterialTheme.typography.titleMedium, color = TextPureWhite)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("扫描功耗与延迟模式", style = MaterialTheme.typography.labelMedium, color = TextNeutralGray)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BleScanModeOption.entries.forEach { mode ->
                        val selected = config.scanMode == mode
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) PrecisionBlueContainer else SurfaceControl)
                                .border(
                                    0.7.dp,
                                    if (selected) PrecisionBlue else SurfaceBorder,
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable { onUpdate { it.copy(scanMode = mode) } }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                                color = if (selected) PrecisionBlue else TextPureWhite
                            )
                        }
                    }
                }

                Text("物理层 PHY 选择 (BLE 5.0+)", style = MaterialTheme.typography.labelMedium, color = TextNeutralGray)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BleScanPhyOption.entries.forEach { phy ->
                        val selected = config.phyMode == phy
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) PrecisionBlueContainer else SurfaceControl)
                                .border(0.7.dp, if (selected) PrecisionBlue else SurfaceBorder, RoundedCornerShape(8.dp))
                                .clickable { onUpdate { it.copy(phyMode = phy) } }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = phy.label.replace("支持 PHY", "").replace("仅 ", ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) PrecisionBlue else TextNeutralGray,
                                maxLines = 1
                            )
                        }
                    }
                }

                Text("批处理延迟 (Report Delay)", style = MaterialTheme.typography.labelMedium, color = TextNeutralGray)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0L to "实时 (0ms)", 500L to "500ms", 1500L to "1500ms").forEach { (delayMs, label) ->
                        val selected = config.reportDelayMs == delayMs
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) PrecisionBlueContainer else SurfaceControl)
                                .border(0.7.dp, if (selected) PrecisionBlue else SurfaceBorder, RoundedCornerShape(8.dp))
                                .clickable { onUpdate { it.copy(reportDelayMs = delayMs) } }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) PrecisionBlue else TextNeutralGray
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("仅扫描 Legacy 传统广播", style = MaterialTheme.typography.bodySmall, color = TextPureWhite)
                        Text("关闭后可接收 BLE 5 Extended Advertising", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
                    }
                    Switch(
                        checked = config.legacyOnly,
                        onCheckedChange = { checked -> onUpdate { it.copy(legacyOnly = checked) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = PrecisionBlue)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = PrecisionBlue)
            }
        }
    )
}

private fun bleCategoryIcon(category: BleDeviceCategory): ImageVector = when (category) {
    BleDeviceCategory.HYGROMETER -> Icons.Outlined.Thermostat
    BleDeviceCategory.AUDIO -> Icons.Outlined.Headphones
    BleDeviceCategory.WEARABLE -> Icons.Outlined.Watch
    BleDeviceCategory.PHONE -> Icons.Outlined.Smartphone
    BleDeviceCategory.COMPUTER -> Icons.Outlined.Laptop
    BleDeviceCategory.PERIPHERAL -> Icons.Outlined.Keyboard
    BleDeviceCategory.BEACON -> Icons.Outlined.Sensors
    BleDeviceCategory.GENERIC -> Icons.Outlined.Bluetooth
}
