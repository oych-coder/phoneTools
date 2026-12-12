package com.example.ui.tools.ble

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.FlatInstrumentCard
import com.example.ui.components.LandscapeTwoPane
import com.example.ui.theme.InternationalOrange
import com.example.ui.theme.JetBrainsMonoFamily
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

@Composable
fun BleDeviceInfoPane(
    info: BleLocalDeviceInfo,
    isLandscape: Boolean,
    onRefresh: () -> Unit
) {
    if (isLandscape) {
        LandscapeTwoPane(
            leftWeight = 0.95f,
            rightWeight = 1.15f,
            spacing = 10.dp,
            leftPane = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LocalAdapterSummaryCard(info = info, onRefresh = onRefresh)
                }
            },
            rightPane = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Ble5CapabilityMatrixCard(info = info)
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
            LocalAdapterSummaryCard(info = info, onRefresh = onRefresh)
            Ble5CapabilityMatrixCard(info = info)
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun LocalAdapterSummaryCard(
    info: BleLocalDeviceInfo,
    onRefresh: () -> Unit
) {
    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_device_info_summary_card"),
        containerColor = SurfaceCard,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PrecisionBlueContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = "本机蓝牙信息",
                        tint = PrecisionBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "本机蓝牙适配器 (Device Info)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPureWhite
                    )
                    Text(
                        text = info.androidVersionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextNeutralGray
                    )
                }
            }
            IconButton(onClick = onRefresh, modifier = Modifier.testTag("ble_device_info_refresh")) {
                Icon(Icons.Outlined.Refresh, contentDescription = "刷新硬件信息", tint = TextPureWhite)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceRecessed)
                .border(0.6.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            InfoKeyValueRow("本机蓝牙名称", info.adapterName)
            InfoDivider()
            InfoKeyValueRow(
                "蓝牙开关状态",
                if (info.isBluetoothEnabled) "已开启 (STATE_ON)" else "已关闭",
                valueColor = if (info.isBluetoothEnabled) PrecisionGreen else InternationalOrange
            )
            InfoDivider()
            InfoKeyValueRow("系统已配对设备数", "${info.bondedDevicesCount} 台")
            InfoDivider()
            InfoKeyValueRow(
                "最大广播载荷长度",
                "${info.leMaximumAdvDataLength} Bytes",
                valueColor = if (info.leMaximumAdvDataLength > 31) PrecisionBlue else TextPureWhite
            )
        }
    }
}

@Composable
private fun Ble5CapabilityMatrixCard(info: BleLocalDeviceInfo) {
    FlatInstrumentCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_device_info_capabilities_card"),
        containerColor = SurfaceCard,
        contentPadding = 12.dp
    ) {
        Text(
            text = "BLE 4.x / 5.x 控制器硬件能力探测",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextPureWhite
        )
        Spacer(modifier = Modifier.height(8.dp))

        val rows = listOf(
            Triple("Bluetooth LE 低功耗核心", "FEATURE_BLUETOOTH_LE", info.isBleSupported),
            Triple("外设模式 (Peripheral Mode)", "BluetoothLeAdvertiser", info.isPeripheralModeSupported),
            Triple("多路并发广播", "Multiple Advertisement", info.isMultipleAdvSupported),
            Triple("BLE 5.0 2M PHY 高速物理层", "LE 2M PHY (2 Mbps)", info.isLe2MPhySupported),
            Triple("BLE 5.0 Coded PHY 远距模式", "LE Coded PHY (S=2 / S=8)", info.isLeCodedPhySupported),
            Triple("BLE 5.0 扩展广播", "LE Extended Advertising", info.isLeExtendedAdvSupported),
            Triple("BLE 5.0 周期广播", "LE Periodic Advertising", info.isLePeriodicAdvSupported),
            Triple("硬件级扫描过滤", "Offloaded Filtering", info.isOffloadedFilteringSupported),
            Triple("硬件级扫描批处理", "Offloaded Scan Batching", info.isOffloadedBatchingSupported)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceRecessed)
                .border(0.6.dp, SurfaceBorder, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rows.forEachIndexed { idx, (title, subtitle, supported) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.bodySmall, color = TextPureWhite)
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = TextMutedGray
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (supported) PrecisionGreenContainer else SurfaceControl)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (supported) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (supported) PrecisionGreen else TextMutedGray,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (supported) "支持" else "不支持",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = if (supported) PrecisionGreen else TextMutedGray
                        )
                    }
                }
                if (idx < rows.lastIndex) {
                    InfoDivider()
                }
            }
        }
    }
}

@Composable
private fun InfoKeyValueRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = TextPureWhite
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextNeutralGray)
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = valueColor
        )
    }
}

@Composable
private fun InfoDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.6.dp)
            .background(SurfaceDivider.copy(alpha = 0.6f))
    )
}
