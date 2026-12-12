package com.example.ui.tools.ble

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanSettings
import com.example.data.wireless.BleHygrometerReading
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID

enum class BleWorkbenchTab(val label: String) {
    SCANNER("扫描"),
    ADVERTISER("广播"),
    CONNECTED("已连接"),
    DEVICE_INFO("本机信息")
}

enum class BleLogLevel(val shortTag: String, val label: String, val priority: Int) {
    VERBOSE("V", "Verbose", 0),
    DEBUG("D", "Debug", 1),
    INFO("I", "Info", 2),
    APPLICATION("A", "App", 3),
    WARNING("W", "Warn", 4),
    ERROR("E", "Error", 5)
}

data class BleLogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: BleLogLevel,
    val deviceTag: String, // MAC address, "ADV", "GATT_SRV", or "SCANNER"
    val message: String
)

enum class BleScanModeOption(val label: String, val androidValue: Int) {
    LOW_POWER("低功耗 (Low Power)", ScanSettings.SCAN_MODE_LOW_POWER),
    BALANCED("均衡 (Balanced)", ScanSettings.SCAN_MODE_BALANCED),
    LOW_LATENCY("低延迟 (Low Latency)", ScanSettings.SCAN_MODE_LOW_LATENCY)
}

enum class BleScanPhyOption(val label: String) {
    ALL_SUPPORTED("全部支持 PHY"),
    LE_1M("仅 LE 1M"),
    LE_CODED("仅 LE Coded")
}

data class BleScannerConfig(
    val scanMode: BleScanModeOption = BleScanModeOption.LOW_LATENCY,
    val phyMode: BleScanPhyOption = BleScanPhyOption.ALL_SUPPORTED,
    val legacyOnly: Boolean = false,
    val reportDelayMs: Long = 0L,
    val onlyConnectable: Boolean = false,
    val onlyNamed: Boolean = false,
    val onlyHygrometers: Boolean = false,
    val minRssiThreshold: Int = -100,
    val filterQuery: String = ""
)

enum class BleDeviceCategory(val label: String) {
    HYGROMETER("温湿度计"),
    AUDIO("音频"),
    WEARABLE("穿戴"),
    PHONE("移动终端"),
    COMPUTER("计算机"),
    PERIPHERAL("外设"),
    BEACON("信标"),
    GENERIC("BLE 外设")
}

data class BleManufacturerEntry(
    val companyId: Int,
    val companyName: String,
    val hexPayload: String
)

data class BleServiceDataEntry(
    val uuidShort: String,
    val hexPayload: String
)

data class BleAdStructure(
    val length: Int,
    val typeCode: Int,
    val typeName: String,
    val hexValue: String,
    val decoded: String
)

data class BleScannedDevice(
    val macAddress: String,
    val name: String?,
    val rssiDbm: Int,
    val advIntervalMs: Int?,
    val txPowerDbm: Int?,
    val isConnectable: Boolean,
    val isLegacy: Boolean,
    val primaryPhyLabel: String,
    val secondaryPhyLabel: String?,
    val bondStateLabel: String,
    val vendorName: String?,
    val category: BleDeviceCategory,
    val rawAdvHex: String,
    val adStructures: List<BleAdStructure>,
    val manufacturerData: List<BleManufacturerEntry>,
    val serviceUuids: List<String>,
    val serviceData: List<BleServiceDataEntry>,
    val hygrometerReading: BleHygrometerReading?,
    val lastSeenMs: Long
) {
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: "N/A"
}

enum class BleConnectionStatus(val label: String) {
    DISCONNECTED("未连接"),
    CONNECTING("连接中..."),
    DISCOVERING("发现服务中..."),
    CONNECTED("已连接"),
    ERROR("连接异常")
}

enum class BlePhyChoice(val label: String, val mask: Int, val codedOption: Int = 0) {
    LE_1M("LE 1M", BluetoothDevice.PHY_LE_1M_MASK),
    LE_2M("LE 2M", BluetoothDevice.PHY_LE_2M_MASK),
    LE_CODED_S2("LE Coded (S=2)", BluetoothDevice.PHY_LE_CODED_MASK, BluetoothDevice.PHY_OPTION_S2),
    LE_CODED_S8("LE Coded (S=8)", BluetoothDevice.PHY_LE_CODED_MASK, BluetoothDevice.PHY_OPTION_S8)
}

enum class BleConnectionPriorityChoice(val label: String, val androidValue: Int) {
    BALANCED("Balanced", BluetoothGatt.CONNECTION_PRIORITY_BALANCED),
    HIGH("High (低延迟)", BluetoothGatt.CONNECTION_PRIORITY_HIGH),
    LOW_POWER("Low Power", BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER)
}

data class BleGattDescriptorItem(
    val serviceUuid: UUID,
    val serviceInstanceId: Int,
    val characteristicUuid: UUID,
    val characteristicInstanceId: Int,
    val uuid: UUID,
    val shortUuid: String,
    val displayName: String,
    val lastHexValue: String? = null,
    val lastDecodedValue: String? = null
)

data class BleGattCharacteristicItem(
    val serviceUuid: UUID,
    val serviceInstanceId: Int = 0,
    val uuid: UUID,
    val instanceId: Int = 0,
    val shortUuid: String,
    val displayName: String,
    val properties: Int,
    val isReadable: Boolean,
    val isWritable: Boolean,
    val isWriteNoResponse: Boolean,
    val isNotifiable: Boolean,
    val isIndicatable: Boolean,
    val isNotifying: Boolean = false,
    val lastHexValue: String? = null,
    val lastDecodedValue: String? = null,
    val lastUpdatedMs: Long? = null,
    val descriptors: List<BleGattDescriptorItem> = emptyList()
)

data class BleGattServiceItem(
    val uuid: UUID,
    val instanceId: Int = 0,
    val shortUuid: String,
    val displayName: String,
    val isPrimary: Boolean,
    val characteristics: List<BleGattCharacteristicItem>
)

data class BleDeviceSession(
    val macAddress: String,
    val deviceName: String,
    val status: BleConnectionStatus = BleConnectionStatus.DISCONNECTED,
    val statusMessage: String = "",
    val mtu: Int = 23,
    val txPhyLabel: String = "LE 1M",
    val rxPhyLabel: String = "LE 1M",
    val connectionPriority: BleConnectionPriorityChoice = BleConnectionPriorityChoice.BALANCED,
    val services: List<BleGattServiceItem> = emptyList(),
    val rssiHistory: List<Float> = emptyList(),
    val currentRssiDbm: Int? = null,
    val isRssiAutoPolling: Boolean = true,
    val connectedAtMs: Long? = null
)

enum class BleAdvIntervalOption(val label: String, val legacyMode: Int, val extendedIntervalUnits: Int) {
    LOW_LATENCY("高速 (~100ms)", AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY, 160),
    BALANCED("均衡 (~250ms)", AdvertiseSettings.ADVERTISE_MODE_BALANCED, 400),
    LOW_POWER("省电 (~1000ms)", AdvertiseSettings.ADVERTISE_MODE_LOW_POWER, 1600)
}

enum class BleAdvTxPowerOption(val label: String, val legacyLevel: Int, val extendedDbm: Int) {
    ULTRA_LOW("极低 (-21 dBm)", AdvertiseSettings.ADVERTISE_TX_POWER_ULTRA_LOW, -21),
    LOW("低 (-15 dBm)", AdvertiseSettings.ADVERTISE_TX_POWER_LOW, -15),
    MEDIUM("中 (-7 dBm)", AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM, -7),
    HIGH("高 (+1 dBm)", AdvertiseSettings.ADVERTISE_TX_POWER_HIGH, 1)
}

data class BleAdvertiserConfig(
    val profileName: String = "Nordic UART 外设",
    val useExtendedAdv: Boolean = false,
    val primaryPhy: BlePhyChoice = BlePhyChoice.LE_1M,
    val secondaryPhy: BlePhyChoice = BlePhyChoice.LE_2M,
    val interval: BleAdvIntervalOption = BleAdvIntervalOption.BALANCED,
    val txPower: BleAdvTxPowerOption = BleAdvTxPowerOption.MEDIUM,
    val connectable: Boolean = true,
    val scannable: Boolean = true,
    val includeDeviceName: Boolean = true,
    val includeTxPower: Boolean = true,
    val serviceUuid: String = "6E400001-B5A3-F393-E0A9-E50E24DCCA9E",
    val manufacturerIdHex: String = "0059",
    val manufacturerDataHex: String = "01 02 03 04",
    val serviceDataUuid: String = "",
    val serviceDataHex: String = "",
    val scanResponseIncludeName: Boolean = true
) {
    fun estimateLegacyAdvBytes(adapterNameLength: Int): Int {
        var bytes = 3 // Flags AD structure
        if (includeDeviceName && !scanResponseIncludeName) {
            bytes += 2 + adapterNameLength.coerceAtMost(20)
        }
        if (includeTxPower) bytes += 3
        if (serviceUuid.isNotBlank()) {
            bytes += if (serviceUuid.trim().length <= 8) 4 else 18
        }
        val mfgLen = BleMetadataLookup.parseHexInput(manufacturerDataHex)?.size ?: 0
        if (manufacturerIdHex.isNotBlank() && mfgLen > 0) {
            bytes += 4 + mfgLen
        }
        val svcDataLen = BleMetadataLookup.parseHexInput(serviceDataHex)?.size ?: 0
        if (serviceDataUuid.isNotBlank() && svcDataLen > 0) {
            bytes += 4 + svcDataLen
        }
        return bytes
    }
}

data class BleConnectedCentral(
    val macAddress: String,
    val name: String,
    val connectedAtMs: Long,
    val subscribedCount: Int
)

data class BleLocalGattServiceInfo(
    val uuid: UUID,
    val shortUuid: String,
    val displayName: String,
    val characteristicsSummary: String
)

data class BleAdvertiserState(
    val config: BleAdvertiserConfig = BleAdvertiserConfig(),
    val isAdvertising: Boolean = false,
    val statusMessage: String = "未广播 · 支持 Legacy / BLE 5 扩展广播",
    val isGattServerRunning: Boolean = false,
    val gattServerStatus: String = "本地 GATT Server 未启动",
    val localServices: List<BleLocalGattServiceInfo> = emptyList(),
    val connectedCentrals: List<BleConnectedCentral> = emptyList(),
    val batteryLevelPercent: Int = 88,
    val lastCentralWriteHex: String? = null,
    val lastCentralWriteText: String? = null,
    val lastServerNotifyText: String? = null
)

data class BleLocalDeviceInfo(
    val adapterName: String = "Unknown",
    val androidVersionLabel: String = "",
    val isBluetoothEnabled: Boolean = false,
    val isBleSupported: Boolean = false,
    val isPeripheralModeSupported: Boolean = false,
    val isMultipleAdvSupported: Boolean = false,
    val isOffloadedFilteringSupported: Boolean = false,
    val isOffloadedBatchingSupported: Boolean = false,
    val isLe2MPhySupported: Boolean = false,
    val isLeCodedPhySupported: Boolean = false,
    val isLeExtendedAdvSupported: Boolean = false,
    val isLePeriodicAdvSupported: Boolean = false,
    val leMaximumAdvDataLength: Int = 31,
    val bondedDevicesCount: Int = 0
)

object BleMetadataLookup {

    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    val NUS_SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    val NUS_RX_CHAR_UUID: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
    val NUS_TX_CHAR_UUID: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
    val DIS_SERVICE_UUID: UUID = UUID.fromString("0000180A-0000-1000-8000-00805f9b34fb")
    val DIS_MANUF_CHAR_UUID: UUID = UUID.fromString("00002A29-0000-1000-8000-00805f9b34fb")
    val DIS_MODEL_CHAR_UUID: UUID = UUID.fromString("00002A24-0000-1000-8000-00805f9b34fb")
    val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180F-0000-1000-8000-00805f9b34fb")
    val BATTERY_LEVEL_CHAR_UUID: UUID = UUID.fromString("00002A19-0000-1000-8000-00805f9b34fb")

    private val companyIds = mapOf(
        0x0002 to "Intel",
        0x0006 to "Microsoft",
        0x000A to "Qualcomm",
        0x000D to "Texas Instruments",
        0x000F to "Broadcom",
        0x004C to "Apple",
        0x0059 to "Nordic Semi",
        0x005D to "Realtek",
        0x0075 to "Samsung",
        0x0087 to "Garmin",
        0x00E0 to "Google",
        0x012D to "Sony",
        0x0131 to "Cypress",
        0x0157 to "Huami / Zepp",
        0x0171 to "Amazon",
        0x027D to "Huawei",
        0x02E5 to "Espressif",
        0x038F to "Xiaomi",
        0x0499 to "Ruuvi",
        0x0583 to "Telink",
        0x0822 to "Shenzhen Goodix"
    )

    private val standardServices = mapOf(
        "1800" to "Generic Access",
        "1801" to "Generic Attribute",
        "180A" to "Device Information",
        "180D" to "Heart Rate",
        "180F" to "Battery Service",
        "1810" to "Blood Pressure",
        "1812" to "Human Interface Device",
        "181A" to "Environmental Sensing",
        "181C" to "User Data",
        "FE95" to "Xiaomi MiBeacon",
        "FCD2" to "BTHome v2",
        "FDCD" to "Qingping Sensor",
        "FEAA" to "Eddystone",
        "FEE0" to "Mi Band / Huami"
    )

    private val standardCharacteristics = mapOf(
        "2A00" to "Device Name",
        "2A01" to "Appearance",
        "2A04" to "Peripheral Preferred Conn Params",
        "2A05" to "Service Changed",
        "2A19" to "Battery Level",
        "2A24" to "Model Number",
        "2A25" to "Serial Number",
        "2A26" to "Firmware Revision",
        "2A27" to "Hardware Revision",
        "2A28" to "Software Revision",
        "2A29" to "Manufacturer Name",
        "2A37" to "Heart Rate Measurement",
        "2A6E" to "Temperature",
        "2A6F" to "Humidity",
        "2A6D" to "Pressure"
    )

    private val standardDescriptors = mapOf(
        "2900" to "Characteristic Extended Properties",
        "2901" to "Characteristic User Description",
        "2902" to "Client Characteristic Config (CCCD)",
        "2903" to "Server Characteristic Config",
        "2904" to "Characteristic Presentation Format"
    )

    fun companyName(companyId: Int): String? = companyIds[companyId]

    fun formatUuidShort(uuid: UUID): String {
        val full = uuid.toString().uppercase(Locale.US)
        return if (full.endsWith("-0000-1000-8000-00805F9B34FB") && full.startsWith("0000")) {
            "0x${full.substring(4, 8)}"
        } else {
            full
        }
    }

    fun parseFlexibleUuid(input: String): UUID? {
        val cleaned = input.trim().removePrefix("0x").removePrefix("0X")
        if (cleaned.isEmpty()) return null
        return try {
            when (cleaned.length) {
                4 -> UUID.fromString("0000$cleaned-0000-1000-8000-00805F9B34FB")
                8 -> UUID.fromString("$cleaned-0000-1000-8000-00805F9B34FB")
                else -> UUID.fromString(cleaned)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun serviceName(uuid: UUID): String {
        val full = uuid.toString().uppercase(Locale.US)
        if (full == "6E400001-B5A3-F393-E0A9-E50E24DCCA9E") return "Nordic UART Service (NUS)"
        if (full == "EBE0CCB0-7A0A-4B0C-8A1A-6FF2997DA3A6") return "Hygrometer Service"
        if (full.endsWith("-0000-1000-8000-00805F9B34FB") && full.startsWith("0000")) {
            val short4 = full.substring(4, 8)
            standardServices[short4]?.let { return it }
        }
        return "Custom Service"
    }

    fun characteristicName(uuid: UUID): String {
        val full = uuid.toString().uppercase(Locale.US)
        if (full == "6E400002-B5A3-F393-E0A9-E50E24DCCA9E") return "UART RX (Write)"
        if (full == "6E400003-B5A3-F393-E0A9-E50E24DCCA9E") return "UART TX (Notify)"
        if (full == "EBE0CCC1-7A0A-4B0C-8A1A-6FF2997DA3A6") return "Xiaomi Temp & Humidity"
        if (full.endsWith("-0000-1000-8000-00805F9B34FB") && full.startsWith("0000")) {
            val short4 = full.substring(4, 8)
            standardCharacteristics[short4]?.let { return it }
        }
        return "Custom Characteristic"
    }

    fun descriptorName(uuid: UUID): String {
        val full = uuid.toString().uppercase(Locale.US)
        if (full.endsWith("-0000-1000-8000-00805F9B34FB") && full.startsWith("0000")) {
            val short4 = full.substring(4, 8)
            standardDescriptors[short4]?.let { return it }
        }
        return "Custom Descriptor"
    }

    fun phyIntToLabel(phy: Int): String = when (phy) {
        BluetoothDevice.PHY_LE_1M -> "LE 1M"
        BluetoothDevice.PHY_LE_2M -> "LE 2M"
        BluetoothDevice.PHY_LE_CODED -> "LE Coded"
        else -> "N/A"
    }

    fun bondStateToLabel(state: Int): String = when (state) {
        BluetoothDevice.BOND_BONDED -> "已配对"
        BluetoothDevice.BOND_BONDING -> "配对中"
        else -> "未配对"
    }

    /**
     * Parses raw BLE advertising bytes into standard TLV (Length-Type-Value) AD structures
     * mirroring nRF Connect's "Raw" inspector view.
     */
    fun parseAdStructures(rawBytes: ByteArray?): List<BleAdStructure> {
        if (rawBytes == null || rawBytes.isEmpty()) return emptyList()
        val result = mutableListOf<BleAdStructure>()
        var idx = 0
        while (idx < rawBytes.size) {
            val len = rawBytes[idx].toInt() and 0xFF
            if (len == 0 || idx + len >= rawBytes.size) break
            val type = rawBytes[idx + 1].toInt() and 0xFF
            val payload = rawBytes.copyOfRange(idx + 2, idx + 1 + len)
            val hex = bytesToHex(payload)
            val (typeName, decoded) = describeAdType(type, payload)
            result.add(
                BleAdStructure(
                    length = len,
                    typeCode = type,
                    typeName = typeName,
                    hexValue = hex,
                    decoded = decoded
                )
            )
            idx += len + 1
        }
        return result
    }

    private fun describeAdType(type: Int, data: ByteArray): Pair<String, String> = when (type) {
        0x01 -> {
            val f = if (data.isNotEmpty()) data[0].toInt() and 0xFF else 0
            val flags = buildList {
                if ((f and 0x01) != 0) add("LE Limited")
                if ((f and 0x02) != 0) add("LE General")
                if ((f and 0x04) != 0) add("BR/EDR Not Supported")
            }.joinToString(", ").ifBlank { String.format(Locale.US, "0x%02X", f) }
            "Flags" to flags
        }
        0x02, 0x03 -> "16-bit Service UUIDs" to parse16BitUuidList(data)
        0x06, 0x07 -> "128-bit Service UUIDs" to "${data.size / 16} UUID(s)"
        0x08 -> "Shortened Local Name" to data.toString(Charsets.UTF_8).trimEnd('\u0000')
        0x09 -> "Complete Local Name" to data.toString(Charsets.UTF_8).trimEnd('\u0000')
        0x0A -> "Tx Power Level" to if (data.isNotEmpty()) "${data[0].toInt()} dBm" else "N/A"
        0x16 -> {
            val uuidStr = if (data.size >= 2) {
                val u = ((data[1].toInt() and 0xFF) shl 8) or (data[0].toInt() and 0xFF)
                String.format(Locale.US, "0x%04X", u)
            } else "N/A"
            "Service Data (16-bit)" to "$uuidStr (${(data.size - 2).coerceAtLeast(0)} B)"
        }
        0x19 -> "Appearance" to bytesToHex(data)
        0xFF -> {
            if (data.size >= 2) {
                val cid = ((data[1].toInt() and 0xFF) shl 8) or (data[0].toInt() and 0xFF)
                val cname = companyName(cid) ?: "Unknown"
                "Manufacturer Specific" to String.format(Locale.US, "0x%04X (%s)", cid, cname)
            } else {
                "Manufacturer Specific" to bytesToHex(data)
            }
        }
        else -> String.format(Locale.US, "AD Type 0x%02X", type) to "${data.size} B"
    }

    private fun parse16BitUuidList(data: ByteArray): String {
        val items = mutableListOf<String>()
        var i = 0
        while (i + 1 < data.size) {
            val u = ((data[i + 1].toInt() and 0xFF) shl 8) or (data[i].toInt() and 0xFF)
            items.add(String.format(Locale.US, "0x%04X", u))
            i += 2
        }
        return items.joinToString(", ")
    }

    fun inferCategory(
        name: String?,
        companyIdsPresent: List<Int>,
        serviceUuids: List<String>,
        hasHygrometer: Boolean
    ): BleDeviceCategory {
        if (hasHygrometer) return BleDeviceCategory.HYGROMETER
        val lower = name?.lowercase(Locale.US).orEmpty()
        return when {
            lower.contains("lywsd") || lower.contains("atc_") || lower.contains("therm") || lower.contains("hygro") ||
                serviceUuids.any { it.contains("181A", true) || it.contains("FE95", true) || it.contains("FCD2", true) } ->
                BleDeviceCategory.HYGROMETER
            lower.contains("airpod") || lower.contains("buds") || lower.contains("headphone") ||
                lower.contains("speaker") || lower.contains("wh-") || lower.contains("wf-") || lower.contains("bose") ->
                BleDeviceCategory.AUDIO
            lower.contains("watch") || lower.contains("band") || lower.contains("fit") || lower.contains("mi band") ||
                serviceUuids.any { it.contains("180D", true) } ->
                BleDeviceCategory.WEARABLE
            lower.contains("mouse") || lower.contains("keyboard") || lower.contains("keychron") ||
                serviceUuids.any { it.contains("1812", true) } ->
                BleDeviceCategory.PERIPHERAL
            lower.contains("macbook") || lower.contains("imac") || lower.contains("thinkpad") || lower.contains("pc") ->
                BleDeviceCategory.COMPUTER
            lower.contains("iphone") || lower.contains("ipad") || lower.contains("pixel") || lower.contains("galaxy") ->
                BleDeviceCategory.PHONE
            serviceUuids.any { it.contains("FEAA", true) } ->
                BleDeviceCategory.BEACON
            companyIdsPresent.contains(0x004C) -> BleDeviceCategory.PHONE
            else -> BleDeviceCategory.GENERIC
        }
    }

    fun bytesToHex(bytes: ByteArray?): String {
        if (bytes == null || bytes.isEmpty()) return ""
        return bytes.joinToString(" ") { b -> String.format(Locale.US, "%02X", b.toInt() and 0xFF) }
    }

    fun parseHexInput(input: String): ByteArray? {
        val cleaned = input.replace("0x", "", ignoreCase = true)
            .replace(" ", "")
            .replace(":", "")
            .replace("-", "")
            .trim()
        if (cleaned.isEmpty() || cleaned.length % 2 != 0) return null
        return try {
            ByteArray(cleaned.length / 2) { idx ->
                cleaned.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeCharacteristicValue(uuid: UUID, value: ByteArray): String {
        if (value.isEmpty()) return "(空)"
        val full = uuid.toString().uppercase(Locale.US)
        val short4 = if (full.startsWith("0000") && full.endsWith("-0000-1000-8000-00805F9B34FB")) {
            full.substring(4, 8)
        } else {
            ""
        }

        return when {
            short4 == "2A19" && value.isNotEmpty() -> "${value[0].toInt() and 0xFF}%"
            short4 == "2902" && value.size >= 2 -> when {
                value[0].toInt() == 1 && value[1].toInt() == 0 -> "Notifications Enabled"
                value[0].toInt() == 2 && value[1].toInt() == 0 -> "Indications Enabled"
                else -> "Disabled"
            }
            short4 == "2A6E" && value.size >= 2 -> {
                val temp = ByteBuffer.wrap(value, 0, 2).order(ByteOrder.LITTLE_ENDIAN).short / 100f
                String.format(Locale.US, "%.2f °C", temp)
            }
            short4 == "2A6F" && value.size >= 2 -> {
                val hum = (ByteBuffer.wrap(value, 0, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF) / 100f
                String.format(Locale.US, "%.2f %%", hum)
            }
            full == "EBE0CCC1-7A0A-4B0C-8A1A-6FF2997DA3A6" && value.size >= 3 -> {
                val temp = ByteBuffer.wrap(value, 0, 2).order(ByteOrder.LITTLE_ENDIAN).short / 100f
                val hum = value[2].toInt() and 0xFF
                String.format(Locale.US, "%.2f °C · %d%%", temp, hum)
            }
            short4 in setOf("2A00", "2A24", "2A25", "2A26", "2A27", "2A28", "2A29", "2901") -> {
                value.toString(Charsets.UTF_8).trimEnd('\u0000')
            }
            else -> {
                val printable = value.all { b ->
                    val c = b.toInt() and 0xFF
                    c in 0x20..0x7E || c == 0x0A || c == 0x0D || c == 0x09
                }
                if (printable) {
                    "\"${value.toString(Charsets.UTF_8).trim()}\""
                } else {
                    "${value.size} B"
                }
            }
        }
    }

    fun buildCharacteristicItem(
        serviceUuid: UUID,
        serviceInstanceId: Int,
        characteristic: BluetoothGattCharacteristic
    ): BleGattCharacteristicItem {
        val props = characteristic.properties
        val descriptors = characteristic.descriptors.orEmpty().map { d: BluetoothGattDescriptor ->
            BleGattDescriptorItem(
                serviceUuid = serviceUuid,
                serviceInstanceId = serviceInstanceId,
                characteristicUuid = characteristic.uuid,
                characteristicInstanceId = characteristic.instanceId,
                uuid = d.uuid,
                shortUuid = formatUuidShort(d.uuid),
                displayName = descriptorName(d.uuid)
            )
        }
        return BleGattCharacteristicItem(
            serviceUuid = serviceUuid,
            serviceInstanceId = serviceInstanceId,
            uuid = characteristic.uuid,
            instanceId = characteristic.instanceId,
            shortUuid = formatUuidShort(characteristic.uuid),
            displayName = characteristicName(characteristic.uuid),
            properties = props,
            isReadable = (props and BluetoothGattCharacteristic.PROPERTY_READ) != 0,
            isWritable = (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0,
            isWriteNoResponse = (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0,
            isNotifiable = (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0,
            isIndicatable = (props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0,
            descriptors = descriptors
        )
    }
}
