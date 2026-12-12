package com.example.ui.tools.classicbt

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import java.util.Locale

enum class ClassicBtTab(val label: String) {
    PAIRED("已配对设备"),
    DISCOVERED("周边发现设备")
}

enum class ClassicBtDeviceCategory(val label: String) {
    AUDIO("音频"),
    WEARABLE("穿戴"),
    PHONE("手机"),
    COMPUTER("电脑"),
    PERIPHERAL("外设"),
    IMAGING("影像"),
    OTHER("蓝牙设备")
}

data class ClassicBtDeviceItem(
    val macAddress: String,
    val name: String?,
    val category: ClassicBtDeviceCategory,
    val transportLabel: String,
    val isBonded: Boolean,
    val isBonding: Boolean,
    val isConnected: Boolean,
    val connectedProfiles: List<String> = emptyList(),
    val rssiDbm: Int? = null,
    val deviceClassHex: String = "--",
    val supportedProfiles: List<String> = emptyList()
) {
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: "N/A"

    val connectionStatusLabel: String
        get() = when {
            isConnected && connectedProfiles.isNotEmpty() -> "已连接 · ${connectedProfiles.joinToString("/")}"
            isConnected -> "已连接"
            isBonding -> "配对中..."
            isBonded -> "已配对"
            else -> "未配对"
        }
}

object ClassicBtClassifier {

    fun classifyDevice(btClass: BluetoothClass?, name: String?): ClassicBtDeviceCategory {
        val major = btClass?.majorDeviceClass
        when (major) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> return ClassicBtDeviceCategory.AUDIO
            BluetoothClass.Device.Major.WEARABLE -> return ClassicBtDeviceCategory.WEARABLE
            BluetoothClass.Device.Major.PHONE -> return ClassicBtDeviceCategory.PHONE
            BluetoothClass.Device.Major.COMPUTER -> return ClassicBtDeviceCategory.COMPUTER
            BluetoothClass.Device.Major.PERIPHERAL -> return ClassicBtDeviceCategory.PERIPHERAL
            BluetoothClass.Device.Major.IMAGING -> return ClassicBtDeviceCategory.IMAGING
        }

        // Fallback to device name heuristic for uncategorized devices
        val lower = name?.lowercase(Locale.US).orEmpty()
        return when {
            lower.contains("airpod") || lower.contains("buds") || lower.contains("headphone") ||
                lower.contains("speaker") || lower.contains("wh-") || lower.contains("wf-") ||
                lower.contains("audio") || lower.contains("jbl") || lower.contains("bose") ||
                lower.contains("car") -> ClassicBtDeviceCategory.AUDIO
            lower.contains("watch") || lower.contains("band") || lower.contains("garmin") ->
                ClassicBtDeviceCategory.WEARABLE
            lower.contains("phone") || lower.contains("pixel") || lower.contains("galaxy") ||
                lower.contains("xiaomi") || lower.contains("huawei") || lower.contains("oppo") ||
                lower.contains("vivo") -> ClassicBtDeviceCategory.PHONE
            lower.contains("macbook") || lower.contains("laptop") || lower.contains("pc") ||
                lower.contains("desktop") || lower.contains("thinkpad") -> ClassicBtDeviceCategory.COMPUTER
            lower.contains("mouse") || lower.contains("keyboard") || lower.contains("gamepad") ||
                lower.contains("controller") -> ClassicBtDeviceCategory.PERIPHERAL
            else -> ClassicBtDeviceCategory.OTHER
        }
    }

    fun formatTransportType(type: Int): String = when (type) {
        BluetoothDevice.DEVICE_TYPE_CLASSIC -> "BR/EDR"
        BluetoothDevice.DEVICE_TYPE_DUAL -> "双模"
        BluetoothDevice.DEVICE_TYPE_LE -> "BLE"
        else -> "未知"
    }

    fun mapServiceUuidShortName(uuidString: String): String {
        val upper = uuidString.uppercase(Locale.US)
        val short4 = if (upper.startsWith("0000") && upper.length >= 8) upper.substring(4, 8) else upper.take(8)
        return when (short4) {
            "110A" -> "A2DP Source"
            "110B" -> "A2DP Sink"
            "110C" -> "AVRCP Target"
            "110E" -> "AVRCP Controller"
            "111E" -> "Handsfree (HFP)"
            "1108" -> "Headset (HSP)"
            "1101" -> "Serial Port (SPP)"
            "1124" -> "HID"
            "1105" -> "OBEX Push"
            "1115" -> "PANU"
            "112F" -> "PBAP"
            "1132" -> "MAP"
            else -> "0x$short4"
        }
    }
}
