package com.example.ui.tools.ble

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.theme.CategoryMechanicsAccent
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.InternationalOrangeContainer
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BleConnectedPane(
    uiState: BleUiState,
    isLandscape: Boolean,
    viewModel: BleViewModel
) {
    val activeSession = uiState.activeSession
    var showLogInPortrait by remember { mutableStateOf(false) }
    var showMtuDialog by remember { mutableStateOf(false) }
    var showPhyDialog by remember { mutableStateOf(false) }
    var writeTarget by remember { mutableStateOf<BleGattCharacteristicItem?>(null) }

    if (uiState.sessionOrder.isEmpty() || activeSession == null) {
        FlatInstrumentCard(
            modifier = Modifier
                .fillMaxSize()
                .testTag("ble_connected_empty_card"),
            containerColor = SurfaceCard,
            contentPadding = 20.dp
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "尚未连接任何 BLE 设备",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPureWhite
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "前往「扫描」页签点击任意可连接外设的 CONNECT，支持同时保持多台设备独立连接、调试 MTU / PHY / 连接优先级及查看实时工程日志。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMutedGray,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    val mac = activeSession.macAddress

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Multi-device session sub-tab strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("ble_multi_session_tabs"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            uiState.sessionOrder.forEach { sessMac ->
                val sess = uiState.sessions[sessMac] ?: return@forEach
                val isSelected = sessMac == mac
                val dotColor = when (sess.status) {
                    BleConnectionStatus.CONNECTED -> PrecisionGreen
                    BleConnectionStatus.CONNECTING, BleConnectionStatus.DISCOVERING -> PrecisionBlue
                    else -> InternationalOrange
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) PrecisionBlueContainer else SurfaceCard)
                        .border(
                            0.8.dp,
                            if (isSelected) PrecisionBlue else SurfaceBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { viewModel.selectSessionTab(sessMac) }
                        .padding(start = 9.dp, end = 5.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = sess.deviceName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isSelected) TextPureWhite else TextNeutralGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "关闭会话",
                        tint = TextMutedGray,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { viewModel.disconnectSession(sessMac, removeTab = true) }
                    )
                }
            }
        }

        // Session header + nRF Connect Config Bar (MTU / PHY / Priority / RSSI / Refresh Cache / Disconnect)
        BleSessionConfigToolbar(
            session = activeSession,
            showLogToggle = !isLandscape,
            isShowingLog = showLogInPortrait,
            onToggleLog = { showLogInPortrait = !showLogInPortrait },
            onOpenMtu = { showMtuDialog = true },
            onOpenPhy = { showPhyDialog = true },
            onCyclePriority = {
                val entries = BleConnectionPriorityChoice.entries
                val next = entries[(entries.indexOf(activeSession.connectionPriority) + 1) % entries.size]
                viewModel.requestConnectionPriority(mac, next)
            },
            onReadRssi = { viewModel.readRemoteRssiOnce(mac) },
            onRefreshCache = { viewModel.refreshGattCache(mac) },
            onReconnectOrDisconnect = {
                if (activeSession.status == BleConnectionStatus.CONNECTED ||
                    activeSession.status == BleConnectionStatus.CONNECTING ||
                    activeSession.status == BleConnectionStatus.DISCOVERING
                ) {
                    viewModel.disconnectSession(mac, removeTab = false)
                } else {
                    viewModel.connectToDevice(mac)
                }
            }
        )

        // Main workbench body: Landscape = Left GATT Services + Right RSSI & Live Log; Portrait = Toggle Client / Log
        if (isLandscape) {
            LandscapeTwoPane(
                leftWeight = 1.18f,
                rightWeight = 0.95f,
                spacing = 10.dp,
                modifier = Modifier.weight(1f),
                leftPane = {
                    BleGattServicesPane(
                        session = activeSession,
                        onReadChar = { ch -> viewModel.readCharacteristic(mac, ch) },
                        onToggleNotify = { ch -> viewModel.toggleNotification(mac, ch) },
                        onRequestWrite = { ch -> writeTarget = ch },
                        onReadDescriptor = { d -> viewModel.readDescriptor(mac, d) },
                        modifier = Modifier.fillMaxSize()
                    )
                },
                rightPane = {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GattMiniRssiChart(
                            samples = activeSession.rssiHistory,
                            currentRssiDbm = activeSession.currentRssiDbm,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                        )
                        BleLogPanel(
                            logs = uiState.logs,
                            minLevel = uiState.minLogLevel,
                            deviceFilterMac = mac,
                            onSelectMinLevel = viewModel::setMinLogLevel,
                            onClearLogs = viewModel::clearLogs,
                            exportTextProvider = { viewModel.formatLogsForExport(mac) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            )
        } else {
            if (showLogInPortrait) {
                BleLogPanel(
                    logs = uiState.logs,
                    minLevel = uiState.minLogLevel,
                    deviceFilterMac = mac,
                    onSelectMinLevel = viewModel::setMinLogLevel,
                    onClearLogs = viewModel::clearLogs,
                    exportTextProvider = { viewModel.formatLogsForExport(mac) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                GattMiniRssiChart(
                    samples = activeSession.rssiHistory,
                    currentRssiDbm = activeSession.currentRssiDbm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                )
                BleGattServicesPane(
                    session = activeSession,
                    onReadChar = { ch -> viewModel.readCharacteristic(mac, ch) },
                    onToggleNotify = { ch -> viewModel.toggleNotification(mac, ch) },
                    onRequestWrite = { ch -> writeTarget = ch },
                    onReadDescriptor = { d -> viewModel.readDescriptor(mac, d) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }

    if (showMtuDialog) {
        BleMtuConfigDialog(
            currentMtu = activeSession.mtu,
            onDismiss = { showMtuDialog = false },
            onApply = { mtu ->
                viewModel.requestMtu(mac, mtu)
                showMtuDialog = false
            }
        )
    }

    if (showPhyDialog) {
        BlePhyConfigDialog(
            currentTx = activeSession.txPhyLabel,
            currentRx = activeSession.rxPhyLabel,
            onReadPhy = { viewModel.readPhy(mac) },
            onApply = { tx, rx ->
                viewModel.setPreferredPhy(mac, tx, rx)
                showPhyDialog = false
            },
            onDismiss = { showPhyDialog = false }
        )
    }

    writeTarget?.let { target ->
        GattWritePayloadDialog(
            characteristic = target,
            onDismiss = { writeTarget = null },
            onSend = { bytes, noResp ->
                viewModel.writeCharacteristic(mac, target, bytes, writeNoResponse = noResp)
                writeTarget = null
            }
        )
    }
}

@Composable
private fun BleSessionConfigToolbar(
    session: BleDeviceSession,
    showLogToggle: Boolean,
    isShowingLog: Boolean,
    onToggleLog: () -> Unit,
    onOpenMtu: () -> Unit,
    onOpenPhy: () -> Unit,
    onCyclePriority: () -> Unit,
    onReadRssi: () -> Unit,
    onRefreshCache: () -> Unit,
    onReconnectOrDisconnect: () -> Unit
) {
    val isActive = session.status == BleConnectionStatus.CONNECTED ||
        session.status == BleConnectionStatus.CONNECTING ||
        session.status == BleConnectionStatus.DISCOVERING

    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_session_config_toolbar"),
        containerColor = SurfaceCard,
        contentPadding = 10.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = session.deviceName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    val pillBg = when (session.status) {
                        BleConnectionStatus.CONNECTED -> PrecisionGreenContainer
                        BleConnectionStatus.ERROR, BleConnectionStatus.DISCONNECTED -> InternationalOrangeContainer
                        else -> PrecisionBlueContainer
                    }
                    val pillFg = when (session.status) {
                        BleConnectionStatus.CONNECTED -> PrecisionGreen
                        BleConnectionStatus.ERROR, BleConnectionStatus.DISCONNECTED -> InternationalOrange
                        else -> PrecisionBlue
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(pillBg)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(session.status.label, style = MaterialTheme.typography.labelSmall, color = pillFg)
                    }
                }
                Text(
                    text = "${session.macAddress} · ${session.statusMessage}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextNeutralGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (showLogToggle) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isShowingLog) PrecisionBlueContainer else SurfaceControl)
                            .border(0.6.dp, if (isShowingLog) PrecisionBlue else SurfaceBorder, RoundedCornerShape(9.dp))
                            .clickable(onClick = onToggleLog)
                            .padding(horizontal = 9.dp, vertical = 7.dp)
                            .testTag("ble_session_log_toggle")
                    ) {
                        Text(
                            text = if (isShowingLog) "GATT" else "LOG",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isShowingLog) PrecisionBlue else TextPureWhite
                        )
                    }
                }
                IconButton(
                    onClick = onReconnectOrDisconnect,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isActive) InternationalOrangeContainer else PrecisionBlueContainer)
                        .testTag("ble_session_conn_toggle")
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Outlined.LinkOff else Icons.Outlined.Link,
                        contentDescription = if (isActive) "断开连接" else "重新连接",
                        tint = if (isActive) InternationalOrange else PrecisionBlue,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        // nRF Connect Connection Parameter Config Chips: MTU / PHY / Priority / RSSI / Refresh Cache
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConfigParamChip(
                label = "MTU ${session.mtu}",
                enabled = session.status == BleConnectionStatus.CONNECTED,
                testTag = "ble_config_mtu_chip",
                onClick = onOpenMtu
            )
            ConfigParamChip(
                label = "PHY ${session.txPhyLabel}/${session.rxPhyLabel}",
                enabled = session.status == BleConnectionStatus.CONNECTED,
                testTag = "ble_config_phy_chip",
                onClick = onOpenPhy
            )
            ConfigParamChip(
                label = "优先级 ${session.connectionPriority.label.substringBefore(" ")}",
                enabled = session.status == BleConnectionStatus.CONNECTED,
                testTag = "ble_config_priority_chip",
                onClick = onCyclePriority
            )
            ConfigParamChip(
                label = "读 RSSI",
                enabled = session.status == BleConnectionStatus.CONNECTED,
                testTag = "ble_config_rssi_chip",
                onClick = onReadRssi
            )
            ConfigParamChip(
                label = "清缓存/刷新",
                enabled = session.status == BleConnectionStatus.CONNECTED,
                testTag = "ble_config_refresh_chip",
                onClick = onRefreshCache
            )
        }
    }
}

@Composable
private fun ConfigParamChip(
    label: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (enabled) SurfaceControl else SurfaceRecessed)
            .border(0.6.dp, if (enabled) PrecisionBlue.copy(alpha = 0.4f) else SurfaceBorder, RoundedCornerShape(7.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = if (enabled) PrecisionBlue else TextMutedGray,
            maxLines = 1
        )
    }
}

@Composable
private fun BleGattServicesPane(
    session: BleDeviceSession,
    onReadChar: (BleGattCharacteristicItem) -> Unit,
    onToggleNotify: (BleGattCharacteristicItem) -> Unit,
    onRequestWrite: (BleGattCharacteristicItem) -> Unit,
    onReadDescriptor: (BleGattDescriptorItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val expandedServices = remember(session.macAddress) { mutableStateMapOf<String, Boolean>() }

    FlatInstrumentCard(
        modifier = modifier.testTag("ble_gatt_services_pane"),
        containerColor = SurfaceCard,
        contentPadding = 10.dp
    ) {
        Text(
            text = "GATT 服务与特征值 (${session.services.size})",
            style = MaterialTheme.typography.labelMedium,
            color = TextNeutralGray,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        if (session.services.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceRecessed)
                    .border(0.6.dp, SurfaceBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (session.status) {
                        BleConnectionStatus.CONNECTING -> "正在握手建立 GATT 链路..."
                        BleConnectionStatus.DISCOVERING -> "正在发现远程 GATT 服务树..."
                        else -> session.statusMessage.ifBlank { "未发现可用服务" }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMutedGray
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ble_gatt_services_list"),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(
                    items = session.services,
                    key = { "${it.uuid}_${it.instanceId}" }
                ) { service ->
                    val key = "${service.uuid}_${service.instanceId}"
                    val isExpanded = expandedServices[key] ?: true
                    GattServiceCard(
                        service = service,
                        isExpanded = isExpanded,
                        onToggleExpand = { expandedServices[key] = !isExpanded },
                        onRead = onReadChar,
                        onToggleNotify = onToggleNotify,
                        onRequestWrite = onRequestWrite,
                        onReadDescriptor = onReadDescriptor
                    )
                }
            }
        }
    }
}

@Composable
private fun GattServiceCard(
    service: BleGattServiceItem,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onRead: (BleGattCharacteristicItem) -> Unit,
    onToggleNotify: (BleGattCharacteristicItem) -> Unit,
    onRequestWrite: (BleGattCharacteristicItem) -> Unit,
    onReadDescriptor: (BleGattDescriptorItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceRecessed)
            .border(0.7.dp, SurfaceBorder, RoundedCornerShape(12.dp))
            .padding(9.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(PrecisionBlue)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = service.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${if (service.isPrimary) "PRIMARY" else "SECONDARY"} · ${service.shortUuid} · ${service.characteristics.size} 特征",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (isExpanded) "折叠服务" else "展开服务",
                tint = TextNeutralGray,
                modifier = Modifier.size(19.dp)
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                service.characteristics.forEach { ch ->
                    GattCharacteristicRow(
                        item = ch,
                        onRead = { onRead(ch) },
                        onToggleNotify = { onToggleNotify(ch) },
                        onRequestWrite = { onRequestWrite(ch) },
                        onReadDescriptor = onReadDescriptor
                    )
                }
            }
        }
    }
}

@Composable
private fun GattCharacteristicRow(
    item: BleGattCharacteristicItem,
    onRead: () -> Unit,
    onToggleNotify: () -> Unit,
    onRequestWrite: () -> Unit,
    onReadDescriptor: (BleGattDescriptorItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceCard)
            .padding(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.shortUuid,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (item.isReadable) {
                    IconButton(
                        onClick = onRead,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(SurfaceControl)
                            .testTag("gatt_read_${item.shortUuid}")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = "读取", tint = PrecisionBlue, modifier = Modifier.size(17.dp))
                    }
                }
                if (item.isWritable || item.isWriteNoResponse) {
                    IconButton(
                        onClick = onRequestWrite,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(SurfaceControl)
                            .testTag("gatt_write_${item.shortUuid}")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "写入", tint = TextPureWhite, modifier = Modifier.size(17.dp))
                    }
                }
                if (item.isNotifiable || item.isIndicatable) {
                    IconButton(
                        onClick = onToggleNotify,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (item.isNotifying) PrecisionBlueContainer else SurfaceControl)
                            .testTag("gatt_notify_${item.shortUuid}")
                    ) {
                        Icon(
                            imageVector = if (item.isNotifying) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsNone,
                            contentDescription = "订阅开关",
                            tint = if (item.isNotifying) PrecisionBlue else TextNeutralGray,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (item.isReadable) PropertyChip("READ", active = false)
            if (item.isWritable) PropertyChip("WRITE", active = false)
            if (item.isWriteNoResponse) PropertyChip("WRITE_NR", active = false)
            if (item.isNotifiable) PropertyChip("NOTIFY", active = item.isNotifying)
            if (item.isIndicatable) PropertyChip("INDICATE", active = item.isNotifying)
        }

        if (item.lastHexValue != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(SurfaceRecessed)
                    .border(0.5.dp, SurfaceBorder, RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.lastDecodedValue.orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PrecisionBlue
                    )
                    item.lastUpdatedMs?.let { ts ->
                        val t = remember(ts) { SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ts)) }
                        Text(t, style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
                    }
                }
                Text(
                    text = item.lastHexValue,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = TextNeutralGray
                )
            }
        }

        if (item.descriptors.isNotEmpty()) {
            Spacer(modifier = Modifier.height(5.dp))
            item.descriptors.forEach { desc ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceRecessed.copy(alpha = 0.7f))
                        .clickable { onReadDescriptor(desc) }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Desc: ${desc.shortUuid} (${desc.displayName})",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMutedGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = desc.lastDecodedValue ?: "点击读取",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (desc.lastDecodedValue != null) PrecisionBlue else TextMutedGray
                    )
                }
            }
        }
    }
}

@Composable
private fun PropertyChip(label: String, active: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) PrecisionBlueContainer else SurfaceControl)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) PrecisionBlue else TextNeutralGray
        )
    }
}

@Composable
fun BleLogPanel(
    logs: List<BleLogEntry>,
    minLevel: BleLogLevel,
    deviceFilterMac: String?,
    onSelectMinLevel: (BleLogLevel) -> Unit,
    onClearLogs: () -> Unit,
    exportTextProvider: () -> String,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var copiedNotice by remember { mutableStateOf(false) }

    val filteredLogs = remember(logs, minLevel, deviceFilterMac) {
        logs.filter { entry ->
            entry.level.priority >= minLevel.priority &&
                (deviceFilterMac == null || entry.deviceTag == deviceFilterMac || entry.deviceTag == "SYSTEM")
        }.asReversed()
    }

    FlatInstrumentCard(
        modifier = modifier.testTag("ble_log_panel"),
        containerColor = SurfaceCard,
        contentPadding = 10.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "事件日志 (${filteredLogs.size})",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPureWhite
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BleLogLevel.entries.forEach { lvl ->
                    val active = minLevel == lvl
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (active) PrecisionBlueContainer else SurfaceControl)
                            .clickable { onSelectMinLevel(lvl) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = lvl.shortTag,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (active) PrecisionBlue else logLevelColor(lvl)
                        )
                    }
                }
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(exportTextProvider()))
                        copiedNotice = true
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = "复制日志",
                        tint = if (copiedNotice) PrecisionGreen else TextNeutralGray,
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(onClick = onClearLogs, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = "清空日志", tint = TextNeutralGray, modifier = Modifier.size(15.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceRecessed)
                .border(0.6.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            if (filteredLogs.isEmpty()) {
                Text(
                    text = "暂无匹配级别的 BLE 工程事件日志",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                val fmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredLogs, key = { it.id }) { entry ->
                        val ts = remember(entry.timestampMs) { fmt.format(Date(entry.timestampMs)) }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "$ts [${entry.level.shortTag}] ",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = logLevelColor(entry.level)
                            )
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = TextPureWhite.copy(alpha = 0.9f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun logLevelColor(level: BleLogLevel): Color = when (level) {
    BleLogLevel.VERBOSE -> TextMutedGray
    BleLogLevel.DEBUG -> TextNeutralGray
    BleLogLevel.INFO -> PrecisionBlue
    BleLogLevel.APPLICATION -> PrecisionGreen
    BleLogLevel.WARNING -> CategoryMechanicsAccent
    BleLogLevel.ERROR -> InternationalOrange
}

@Composable
private fun GattMiniRssiChart(
    samples: List<Float>,
    currentRssiDbm: Int?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceCard)
            .border(0.7.dp, SurfaceBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("实时 RSSI 曲线", style = MaterialTheme.typography.labelSmall, color = TextNeutralGray)
            Text(
                text = currentRssiDbm?.let { "$it dBm" } ?: "-- dBm",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = PrecisionBlue
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(modifier = Modifier.fillMaxSize()) {
            if (samples.size < 2) {
                Text("采样中...", style = MaterialTheme.typography.labelSmall, color = TextMutedGray, modifier = Modifier.align(Alignment.Center))
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val minVal = (samples.minOrNull() ?: -100f).coerceAtMost(-90f)
                    val maxVal = (samples.maxOrNull() ?: -40f).coerceAtLeast(-40f)
                    val span = (maxVal - minVal).coerceAtLeast(15f)
                    val stepX = w / (samples.size - 1).coerceAtLeast(1)
                    val linePath = Path()
                    val fillPath = Path()
                    var lastX = 0f
                    var lastY = h * 0.5f

                    samples.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val norm = ((v - minVal) / span).coerceIn(0f, 1f)
                        val y = h - norm * h
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                        lastX = x
                        lastY = y
                    }
                    fillPath.lineTo(lastX, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(listOf(PrecisionBlue.copy(alpha = 0.25f), Color.Transparent))
                    )
                    drawPath(
                        path = linePath,
                        color = PrecisionBlue,
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawCircle(color = PrecisionBlue, radius = 2.8.dp.toPx(), center = Offset(lastX, lastY))
                }
            }
        }
    }
}

@Composable
private fun BleMtuConfigDialog(
    currentMtu: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    var input by remember { mutableStateOf(currentMtu.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSheet,
        title = { Text("请求协商 MTU (23 ~ 517)", style = MaterialTheme.typography.titleMedium, color = TextPureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(23, 185, 247, 517).forEach { preset ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (input == preset.toString()) PrecisionBlueContainer else SurfaceControl)
                                .clickable { input = preset.toString() }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$preset",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (input == preset.toString()) PrecisionBlue else TextNeutralGray
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { s -> input = s.filter { it.isDigit() } },
                    singleLine = true,
                    label = { Text("目标 MTU 字节数", style = MaterialTheme.typography.labelSmall) },
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, color = TextPureWhite),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrecisionBlue,
                        unfocusedBorderColor = SurfaceDivider
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply((input.toIntOrNull() ?: 247).coerceIn(23, 517)) },
                colors = ButtonDefaults.buttonColors(containerColor = PrecisionBlue, contentColor = OnPrecisionBlue)
            ) { Text("请求 MTU") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = TextNeutralGray) }
        }
    )
}

@Composable
private fun BlePhyConfigDialog(
    currentTx: String,
    currentRx: String,
    onReadPhy: () -> Unit,
    onApply: (BlePhyChoice, BlePhyChoice) -> Unit,
    onDismiss: () -> Unit
) {
    var txChoice by remember { mutableStateOf(BlePhyChoice.LE_2M) }
    var rxChoice by remember { mutableStateOf(BlePhyChoice.LE_2M) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSheet,
        title = { Text("配置链路 PHY (BLE 5.0+)", style = MaterialTheme.typography.titleMedium, color = TextPureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("当前: TX $currentTx / RX $currentRx", style = MaterialTheme.typography.labelSmall, color = PrecisionBlue)
                    TextButton(onClick = onReadPhy) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = PrecisionBlue, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("读取 PHY", style = MaterialTheme.typography.labelSmall, color = PrecisionBlue)
                    }
                }

                Text("首选 TX PHY", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    BlePhyChoice.entries.forEach { p ->
                        val sel = txChoice == p
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (sel) PrecisionBlueContainer else SurfaceControl)
                                .clickable { txChoice = p }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = p.label.replace("LE ", "").replace("Coded ", ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) PrecisionBlue else TextNeutralGray
                            )
                        }
                    }
                }

                Text("首选 RX PHY", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    BlePhyChoice.entries.forEach { p ->
                        val sel = rxChoice == p
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (sel) PrecisionBlueContainer else SurfaceControl)
                                .clickable { rxChoice = p }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = p.label.replace("LE ", "").replace("Coded ", ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) PrecisionBlue else TextNeutralGray
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(txChoice, rxChoice) },
                colors = ButtonDefaults.buttonColors(containerColor = PrecisionBlue, contentColor = OnPrecisionBlue)
            ) { Text("应用 PHY") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = TextNeutralGray) }
        }
    )
}

@Composable
private fun GattWritePayloadDialog(
    characteristic: BleGattCharacteristicItem,
    onDismiss: () -> Unit,
    onSend: (ByteArray, Boolean) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var isHexMode by remember { mutableStateOf(true) }
    var writeNoResp by remember { mutableStateOf(characteristic.isWriteNoResponse && !characteristic.isWritable) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceSheet,
        title = { Text("写入 ${characteristic.shortUuid}", style = MaterialTheme.typography.titleMedium, color = TextPureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isHexMode) PrecisionBlue else SurfaceControl)
                            .clickable { isHexMode = true; errorMsg = null }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text("HEX", style = MaterialTheme.typography.labelSmall, color = if (isHexMode) OnPrecisionBlue else TextNeutralGray)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (!isHexMode) PrecisionBlue else SurfaceControl)
                            .clickable { isHexMode = false; errorMsg = null }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text("UTF-8", style = MaterialTheme.typography.labelSmall, color = if (!isHexMode) OnPrecisionBlue else TextNeutralGray)
                    }
                    if (characteristic.isWritable && characteristic.isWriteNoResponse) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (writeNoResp) PrecisionBlueContainer else SurfaceControl)
                                .clickable { writeNoResp = !writeNoResp }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (writeNoResp) "WRITE_NR" else "WRITE_REQ",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (writeNoResp) PrecisionBlue else TextNeutralGray
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it; errorMsg = null },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = if (isHexMode) "例如: 01 00 或 A0FF" else "输入 ASCII/UTF-8 文本",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMutedGray
                        )
                    },
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, color = TextPureWhite),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrecisionBlue,
                        unfocusedBorderColor = SurfaceDivider,
                        cursorColor = PrecisionBlue
                    )
                )

                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = InternationalOrange)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bytes = if (isHexMode) {
                        BleMetadataLookup.parseHexInput(inputText)
                    } else {
                        inputText.toByteArray(Charsets.UTF_8).takeIf { it.isNotEmpty() }
                    }
                    if (bytes == null) {
                        errorMsg = if (isHexMode) "请输入偶数位有效十六进制字节" else "内容不能为空"
                    } else {
                        onSend(bytes, writeNoResp)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrecisionBlue, contentColor = OnPrecisionBlue)
            ) { Text("写入") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = TextNeutralGray) }
        }
    )
}
