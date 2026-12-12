package com.example.ui.tools.ble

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BroadcastOnPersonal
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.components.LandscapeTwoPane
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
import com.example.ui.theme.TextMutedGray
import com.example.ui.theme.TextNeutralGray
import com.example.ui.theme.TextPureWhite
import kotlin.math.roundToInt

@Composable
fun BleAdvertiserPane(
    uiState: BleUiState,
    isLandscape: Boolean,
    onApplyPreset: (Int) -> Unit,
    onUpdateConfig: ((BleAdvertiserConfig) -> BleAdvertiserConfig) -> Unit,
    onToggleAdvertising: () -> Unit,
    onToggleGattServer: () -> Unit,
    onUpdateBatteryLevel: (Int) -> Unit,
    onSendNusNotify: (String, Boolean) -> Unit
) {
    if (isLandscape) {
        LandscapeTwoPane(
            leftWeight = 1.05f,
            rightWeight = 1.0f,
            spacing = 10.dp,
            leftPane = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdvertiserControlCard(
                        adv = uiState.advertiser,
                        localInfo = uiState.localDeviceInfo,
                        onApplyPreset = onApplyPreset,
                        onUpdateConfig = onUpdateConfig,
                        onToggleAdvertising = onToggleAdvertising
                    )
                }
            },
            rightPane = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LocalGattServerCard(
                        adv = uiState.advertiser,
                        onToggleGattServer = onToggleGattServer,
                        onUpdateBatteryLevel = onUpdateBatteryLevel,
                        onSendNusNotify = onSendNusNotify
                    )
                }
            }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AdvertiserControlCard(
                adv = uiState.advertiser,
                localInfo = uiState.localDeviceInfo,
                onApplyPreset = onApplyPreset,
                onUpdateConfig = onUpdateConfig,
                onToggleAdvertising = onToggleAdvertising
            )
            LocalGattServerCard(
                adv = uiState.advertiser,
                onToggleGattServer = onToggleGattServer,
                onUpdateBatteryLevel = onUpdateBatteryLevel,
                onSendNusNotify = onSendNusNotify
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun AdvertiserControlCard(
    adv: BleAdvertiserState,
    localInfo: BleLocalDeviceInfo,
    onApplyPreset: (Int) -> Unit,
    onUpdateConfig: ((BleAdvertiserConfig) -> BleAdvertiserConfig) -> Unit,
    onToggleAdvertising: () -> Unit
) {
    val cfg = adv.config
    val estimatedBytes = cfg.estimateLegacyAdvBytes(localInfo.adapterName.length)
    val maxBytes = if (cfg.useExtendedAdv && localInfo.isLeExtendedAdvSupported) {
        localInfo.leMaximumAdvDataLength
    } else {
        31
    }
    val overLimit = !cfg.useExtendedAdv && estimatedBytes > 31

    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_advertiser_card"),
        containerColor = SurfaceCard,
        borderColor = if (adv.isAdvertising) PrecisionGreen.copy(alpha = 0.5f) else SurfaceBorder,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (adv.isAdvertising) PrecisionGreenContainer else SurfaceControl),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BroadcastOnPersonal,
                        contentDescription = "BLE 广播",
                        tint = if (adv.isAdvertising) PrecisionGreen else PrecisionBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BLE 广播器 (Advertiser)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPureWhite
                    )
                    Text(
                        text = adv.statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (adv.isAdvertising) PrecisionGreen else TextNeutralGray,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onToggleAdvertising,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (adv.isAdvertising) InternationalOrangeContainer else PrecisionBlue,
                    contentColor = if (adv.isAdvertising) InternationalOrange else OnPrecisionBlue
                ),
                modifier = Modifier.testTag("ble_adv_toggle_button")
            ) {
                Text(
                    text = if (adv.isAdvertising) "停止广播" else "开始广播",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Quick Preset Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Nordic UART 外设", "电量/信息外设", "厂商信标 (非连接)").forEachIndexed { idx, label ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceControl)
                        .border(0.6.dp, SurfaceBorder, RoundedCornerShape(8.dp))
                        .clickable(enabled = !adv.isAdvertising) { onApplyPreset(idx) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = TextNeutralGray)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Byte counter + Extended toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(SurfaceRecessed)
                .border(0.6.dp, SurfaceBorder, RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "估算广播载荷: $estimatedBytes / $maxBytes B",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (overLimit) InternationalOrange else PrecisionBlue
                )
                Text(
                    text = if (localInfo.isLeExtendedAdvSupported) "设备支持 BLE 5 Extended Advertising" else "设备仅支持 Legacy 31 B 广播",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedGray
                )
            }
            if (localInfo.isLeExtendedAdvSupported) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("BLE 5", style = MaterialTheme.typography.labelSmall, color = TextNeutralGray)
                    Spacer(modifier = Modifier.width(4.dp))
                    Switch(
                        checked = cfg.useExtendedAdv,
                        enabled = !adv.isAdvertising,
                        onCheckedChange = { ext -> onUpdateConfig { it.copy(useExtendedAdv = ext) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = PrecisionBlue)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Interval & Tx Power Selectors
        Text("广播间隔 (Interval)", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BleAdvIntervalOption.entries.forEach { opt ->
                val selected = cfg.interval == opt
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) PrecisionBlueContainer else SurfaceControl)
                        .border(0.6.dp, if (selected) PrecisionBlue else SurfaceBorder, RoundedCornerShape(8.dp))
                        .clickable(enabled = !adv.isAdvertising) { onUpdateConfig { it.copy(interval = opt) } }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = opt.label.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) PrecisionBlue else TextNeutralGray
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text("发射功率 (Tx Power)", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BleAdvTxPowerOption.entries.forEach { opt ->
                val selected = cfg.txPower == opt
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) PrecisionBlueContainer else SurfaceControl)
                        .border(0.6.dp, if (selected) PrecisionBlue else SurfaceBorder, RoundedCornerShape(8.dp))
                        .clickable(enabled = !adv.isAdvertising) { onUpdateConfig { it.copy(txPower = opt) } }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = opt.label.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) PrecisionBlue else TextNeutralGray
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Flags Row: Connectable / Include Name / Include Tx Power
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AdvFlagToggleChip(
                label = "可连接",
                checked = cfg.connectable,
                enabled = !adv.isAdvertising,
                onClick = { onUpdateConfig { it.copy(connectable = !it.connectable) } },
                modifier = Modifier.weight(1f)
            )
            AdvFlagToggleChip(
                label = "含设备名",
                checked = cfg.includeDeviceName,
                enabled = !adv.isAdvertising,
                onClick = { onUpdateConfig { it.copy(includeDeviceName = !it.includeDeviceName) } },
                modifier = Modifier.weight(1f)
            )
            AdvFlagToggleChip(
                label = "含 TxPower",
                checked = cfg.includeTxPower,
                enabled = !adv.isAdvertising,
                onClick = { onUpdateConfig { it.copy(includeTxPower = !it.includeTxPower) } },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // AD Payload Fields
        CompactMonoTextField(
            label = "Service UUID (16-bit 或 128-bit)",
            value = cfg.serviceUuid,
            enabled = !adv.isAdvertising,
            onValueChange = { v -> onUpdateConfig { it.copy(serviceUuid = v) } }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactMonoTextField(
                label = "厂商 ID (HEX)",
                value = cfg.manufacturerIdHex,
                enabled = !adv.isAdvertising,
                onValueChange = { v -> onUpdateConfig { it.copy(manufacturerIdHex = v) } },
                modifier = Modifier.weight(0.38f)
            )
            CompactMonoTextField(
                label = "Manufacturer Data (HEX)",
                value = cfg.manufacturerDataHex,
                enabled = !adv.isAdvertising,
                onValueChange = { v -> onUpdateConfig { it.copy(manufacturerDataHex = v) } },
                modifier = Modifier.weight(0.62f)
            )
        }
    }
}

@Composable
private fun LocalGattServerCard(
    adv: BleAdvertiserState,
    onToggleGattServer: () -> Unit,
    onUpdateBatteryLevel: (Int) -> Unit,
    onSendNusNotify: (String, Boolean) -> Unit
) {
    var notifyInput by remember { mutableStateOf("HELLO_BLE") }
    var isHex by remember { mutableStateOf(false) }

    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_gatt_server_card"),
        containerColor = SurfaceCard,
        borderColor = if (adv.isGattServerRunning) PrecisionBlue.copy(alpha = 0.45f) else SurfaceBorder,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (adv.isGattServerRunning) PrecisionBlueContainer else SurfaceControl),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Dns,
                        contentDescription = "本地 GATT Server",
                        tint = if (adv.isGattServerRunning) PrecisionBlue else TextNeutralGray,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "内置本地 GATT Server",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPureWhite
                    )
                    Text(
                        text = adv.gattServerStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (adv.isGattServerRunning) PrecisionBlue else TextMutedGray,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = adv.isGattServerRunning,
                onCheckedChange = { onToggleGattServer() },
                colors = SwitchDefaults.colors(checkedTrackColor = PrecisionBlue),
                modifier = Modifier.testTag("ble_gatt_server_switch")
            )
        }

        if (adv.isGattServerRunning) {
            Spacer(modifier = Modifier.height(10.dp))

            // Built-in services list
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceRecessed)
                    .border(0.6.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                    .padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("已注册本地服务 (${adv.localServices.size})", style = MaterialTheme.typography.labelSmall, color = TextMutedGray)
                adv.localServices.forEach { svc ->
                    Text(
                        text = "• ${svc.displayName} (${svc.shortUuid}): ${svc.characteristicsSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextNeutralGray
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Connected Centrals
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceRecessed)
                    .border(0.6.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                    .padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "已连入的外部 Central 设备 (${adv.connectedCentrals.size})",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (adv.connectedCentrals.isNotEmpty()) PrecisionGreen else TextMutedGray
                )
                if (adv.connectedCentrals.isEmpty()) {
                    Text(
                        text = "开启「可连接广播」后，可用另一部手机或 nRF Connect 扫描并连接本机",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMutedGray
                    )
                } else {
                    adv.connectedCentrals.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(PrecisionGreen)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${c.name} (${c.macAddress}) · 订阅 ${c.subscribedCount} 项",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPureWhite
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Simulated Battery Level slider for 0x2A19 Notify testing
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("模拟电量特征 (0x2A19)", style = MaterialTheme.typography.labelSmall, color = TextNeutralGray)
                Text("${adv.batteryLevelPercent}%", style = MaterialTheme.typography.labelMedium, color = PrecisionBlue)
            }
            Slider(
                value = adv.batteryLevelPercent.toFloat(),
                onValueChange = { onUpdateBatteryLevel(it.roundToInt()) },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(thumbColor = PrecisionBlue, activeTrackColor = PrecisionBlue)
            )

            // NUS TX Notify push bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isHex) PrecisionBlueContainer else SurfaceControl)
                        .clickable { isHex = !isHex }
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (isHex) "HEX" else "TXT",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isHex) PrecisionBlue else TextNeutralGray
                    )
                }
                CompactMonoTextField(
                    label = "向已订阅端推送 NUS TX Notify",
                    value = notifyInput,
                    enabled = true,
                    onValueChange = { notifyInput = it },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onSendNusNotify(notifyInput, isHex) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrecisionBlue, contentColor = OnPrecisionBlue)
                ) {
                    Icon(Icons.Outlined.Send, contentDescription = "推送 Notify", modifier = Modifier.size(16.dp))
                }
            }

            if (adv.lastCentralWriteHex != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "最近收到写入 (RX): ${adv.lastCentralWriteText.orEmpty()} [${adv.lastCentralWriteHex}]",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = PrecisionGreen
                )
            }
        }
    }
}

@Composable
private fun AdvFlagToggleChip(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (checked) PrecisionBlueContainer else SurfaceControl)
            .border(0.6.dp, if (checked) PrecisionBlue.copy(alpha = 0.5f) else SurfaceBorder, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (checked) PrecisionBlue else TextNeutralGray
        )
    }
}

@Composable
private fun CompactMonoTextField(
    label: String,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        label = { Text(label, style = MaterialTheme.typography.labelSmall, color = TextMutedGray) },
        textStyle = MaterialTheme.typography.labelSmall.copy(
            fontFamily = JetBrainsMonoFamily,
            color = TextPureWhite
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PrecisionBlue,
            unfocusedBorderColor = SurfaceDivider,
            disabledBorderColor = SurfaceBorder,
            cursorColor = PrecisionBlue
        ),
        modifier = modifier.fillMaxWidth()
    )
}
