package com.example.data.wireless

import android.bluetooth.le.ScanRecord
import android.os.ParcelUuid
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Decoded real-time temperature/humidity reading from common BLE broadcast hygrometers
 * (Xiaomi MiBeacon FE95, ATC1441 / PVVX 181A, BTHome v2 FCD2, Qingping FDCD, or GATT 0x181A).
 */
data class BleHygrometerReading(
    val macAddress: String,
    val deviceName: String,
    val protocol: String,
    val temperatureCelsius: Float? = null,
    val humidityPercent: Float? = null,
    val batteryPercent: Int? = null,
    val batteryVoltageMv: Int? = null,
    val rssiDbm: Int = -100,
    val isEncrypted: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * App-scoped shared bridge between BLE Debugger and Temperature Monitor.
 * Keeps latest parsed hygrometer broadcasts in memory with zero background polling.
 */
object BleHygrometerRepository {
    private val _readingsByMac = MutableStateFlow<Map<String, BleHygrometerReading>>(emptyMap())
    val readingsByMac: StateFlow<Map<String, BleHygrometerReading>> = _readingsByMac.asStateFlow()

    private val _latestReading = MutableStateFlow<BleHygrometerReading?>(null)
    val latestReading: StateFlow<BleHygrometerReading?> = _latestReading.asStateFlow()

    fun publishReading(reading: BleHygrometerReading) {
        _readingsByMac.update { current ->
            val existing = current[reading.macAddress]
            // Merge partial packets (e.g. MiBeacon alternates temp-only and humidity-only frames)
            val merged = if (existing != null) {
                reading.copy(
                    temperatureCelsius = reading.temperatureCelsius ?: existing.temperatureCelsius,
                    humidityPercent = reading.humidityPercent ?: existing.humidityPercent,
                    batteryPercent = reading.batteryPercent ?: existing.batteryPercent,
                    batteryVoltageMv = reading.batteryVoltageMv ?: existing.batteryVoltageMv,
                    deviceName = reading.deviceName.ifBlank { existing.deviceName }
                )
            } else {
                reading
            }
            if (merged.temperatureCelsius != null || merged.humidityPercent != null) {
                _latestReading.value = merged
            } else if (_latestReading.value == null) {
                _latestReading.value = merged
            }
            current + (reading.macAddress to merged)
        }
    }

    fun clear() {
        _readingsByMac.value = emptyMap()
        _latestReading.value = null
    }
}

/**
 * Pure parser for common BLE environmental/hygrometer advertising payloads and GATT characteristics.
 */
object BleHygrometerParser {
    private val UUID_ENV_SENSING = ParcelUuid(UUID.fromString("0000181a-0000-1000-8000-00805f9b34fb"))
    private val UUID_MI_BEACON = ParcelUuid(UUID.fromString("0000fe95-0000-1000-8000-00805f9b34fb"))
    private val UUID_BTHOME_V2 = ParcelUuid(UUID.fromString("0000fcd2-0000-1000-8000-00805f9b34fb"))
    private val UUID_QINGPING = ParcelUuid(UUID.fromString("0000fdcd-0000-1000-8000-00805f9b34fb"))

    val CHAR_UUID_TEMPERATURE: UUID = UUID.fromString("00002a6e-0000-1000-8000-00805f9b34fb")
    val CHAR_UUID_HUMIDITY: UUID = UUID.fromString("00002a6f-0000-1000-8000-00805f9b34fb")
    val CHAR_UUID_XIAOMI_LYWSD03_DATA: UUID = UUID.fromString("ebe0ccc1-7a0a-4b0c-8a1a-6ff2997da3a6")

    fun parseScanRecord(
        macAddress: String,
        deviceName: String?,
        rssi: Int,
        scanRecord: ScanRecord?
    ): BleHygrometerReading? {
        if (scanRecord == null) return null
        val displayName = deviceName?.takeIf { it.isNotBlank() } ?: "BLE 温湿度计"

        // 1. ATC1441 (13 bytes) & PVVX Custom (15 bytes) on Service Data 0x181A
        scanRecord.getServiceData(UUID_ENV_SENSING)?.let { data ->
            parseAtcOrPvvx(macAddress, displayName, rssi, data)?.let { return it }
        }

        // 2. BTHome v2 on Service Data 0xFCD2
        scanRecord.getServiceData(UUID_BTHOME_V2)?.let { data ->
            parseBTHomeV2(macAddress, displayName, rssi, data)?.let { return it }
        }

        // 3. Xiaomi MiBeacon on Service Data 0xFE95
        scanRecord.getServiceData(UUID_MI_BEACON)?.let { data ->
            parseMiBeacon(macAddress, displayName, rssi, data)?.let { return it }
        }

        // 4. Qingping / ClearGrass on Service Data 0xFDCD
        scanRecord.getServiceData(UUID_QINGPING)?.let { data ->
            parseQingping(macAddress, displayName, rssi, data)?.let { return it }
        }

        return null
    }

    /**
     * Parses standard GATT characteristics (0x2A6E, 0x2A6F) or Xiaomi LYWSD03MMC custom GATT notify payload.
     */
    fun parseGattCharacteristic(
        macAddress: String,
        deviceName: String?,
        rssi: Int,
        characteristicUuid: UUID,
        value: ByteArray
    ): BleHygrometerReading? {
        val displayName = deviceName?.takeIf { it.isNotBlank() } ?: "GATT 温湿度计"
        return when (characteristicUuid) {
            CHAR_UUID_TEMPERATURE -> {
                if (value.size < 2) return null
                val raw = readInt16LE(value, 0)
                val tempC = raw / 100f
                if (tempC !in -50f..120f) return null
                BleHygrometerReading(
                    macAddress = macAddress,
                    deviceName = displayName,
                    protocol = "GATT 0x2A6E",
                    temperatureCelsius = tempC,
                    rssiDbm = rssi
                )
            }
            CHAR_UUID_HUMIDITY -> {
                if (value.size < 2) return null
                val raw = readUInt16LE(value, 0)
                val hum = raw / 100f
                if (hum !in 0f..100f) return null
                BleHygrometerReading(
                    macAddress = macAddress,
                    deviceName = displayName,
                    protocol = "GATT 0x2A6F",
                    humidityPercent = hum,
                    rssiDbm = rssi
                )
            }
            CHAR_UUID_XIAOMI_LYWSD03_DATA -> {
                if (value.size < 3) return null
                val tempC = readInt16LE(value, 0) / 100f
                val hum = (value[2].toInt() and 0xFF).toFloat()
                val mv = if (value.size >= 5) readUInt16LE(value, 3) else null
                val battPct = mv?.let { (((it - 2100) / 1000f) * 100f).toInt().coerceIn(0, 100) }
                if (tempC !in -50f..120f || hum !in 0f..100f) return null
                BleHygrometerReading(
                    macAddress = macAddress,
                    deviceName = displayName,
                    protocol = "Xiaomi GATT",
                    temperatureCelsius = tempC,
                    humidityPercent = hum,
                    batteryPercent = battPct,
                    batteryVoltageMv = mv,
                    rssiDbm = rssi
                )
            }
            else -> null
        }
    }

    private fun parseAtcOrPvvx(
        macAddress: String,
        deviceName: String,
        rssi: Int,
        data: ByteArray
    ): BleHygrometerReading? {
        // ATC1441 format: 13 bytes [MAC(6), Temp_BE(2, /10), Hum(1), Batt%(1), Batt_mV_BE(2), Cnt(1)]
        if (data.size == 13) {
            val tempC = readInt16BE(data, 6) / 10f
            val hum = (data[8].toInt() and 0xFF).toFloat()
            val battPct = data[9].toInt() and 0xFF
            val battMv = readUInt16BE(data, 10)
            if (tempC in -50f..100f && hum in 0f..100f) {
                return BleHygrometerReading(
                    macAddress = macAddress,
                    deviceName = deviceName,
                    protocol = "ATC1441",
                    temperatureCelsius = tempC,
                    humidityPercent = hum,
                    batteryPercent = battPct.coerceIn(0, 100),
                    batteryVoltageMv = battMv,
                    rssiDbm = rssi
                )
            }
        }
        // PVVX custom format: 15 bytes [MAC_rev(6), Temp_LE(2, /100), Hum_LE(2, /100), Batt_mV_LE(2), Batt%(1), Cnt(1), Flags(1)]
        if (data.size == 15) {
            val tempC = readInt16LE(data, 6) / 100f
            val hum = readUInt16LE(data, 8) / 100f
            val battMv = readUInt16LE(data, 10)
            val battPct = data[12].toInt() and 0xFF
            if (tempC in -50f..100f && hum in 0f..100f) {
                return BleHygrometerReading(
                    macAddress = macAddress,
                    deviceName = deviceName,
                    protocol = "ATC/PVVX",
                    temperatureCelsius = tempC,
                    humidityPercent = hum,
                    batteryPercent = battPct.coerceIn(0, 100),
                    batteryVoltageMv = battMv,
                    rssiDbm = rssi
                )
            }
        }
        return null
    }

    private fun parseBTHomeV2(
        macAddress: String,
        deviceName: String,
        rssi: Int,
        data: ByteArray
    ): BleHygrometerReading? {
        if (data.size < 3) return null
        val header = data[0].toInt() and 0xFF
        val version = (header shr 5) and 0x07
        if (version != 2) return null
        val isEncrypted = (header and 0x01) != 0
        if (isEncrypted) {
            return BleHygrometerReading(
                macAddress = macAddress,
                deviceName = deviceName,
                protocol = "BTHome v2",
                rssiDbm = rssi,
                isEncrypted = true
            )
        }

        var tempC: Float? = null
        var hum: Float? = null
        var battPct: Int? = null
        var battMv: Int? = null

        var idx = 1
        while (idx < data.size) {
            val objId = data[idx].toInt() and 0xFF
            idx += 1
            when (objId) {
                0x00 -> idx += 1 // packet id
                0x01 -> { // battery uint8 %
                    if (idx + 1 > data.size) break
                    battPct = (data[idx].toInt() and 0xFF).coerceIn(0, 100)
                    idx += 1
                }
                0x02 -> { // temperature int16 LE * 0.01
                    if (idx + 2 > data.size) break
                    tempC = readInt16LE(data, idx) / 100f
                    idx += 2
                }
                0x03 -> { // humidity uint16 LE * 0.01
                    if (idx + 2 > data.size) break
                    hum = readUInt16LE(data, idx) / 100f
                    idx += 2
                }
                0x0C -> { // voltage uint16 LE * 0.001 V = mV
                    if (idx + 2 > data.size) break
                    battMv = readUInt16LE(data, idx)
                    idx += 2
                }
                0x2E -> { // humidity uint8
                    if (idx + 1 > data.size) break
                    hum = (data[idx].toInt() and 0xFF).toFloat()
                    idx += 1
                }
                0x45 -> { // temperature int16 LE * 0.1
                    if (idx + 2 > data.size) break
                    tempC = readInt16LE(data, idx) / 10f
                    idx += 2
                }
                else -> break // unknown object length; stop safely
            }
        }

        if (tempC == null && hum == null) return null
        return BleHygrometerReading(
            macAddress = macAddress,
            deviceName = deviceName,
            protocol = "BTHome v2",
            temperatureCelsius = tempC?.takeIf { it in -50f..120f },
            humidityPercent = hum?.takeIf { it in 0f..100f },
            batteryPercent = battPct,
            batteryVoltageMv = battMv,
            rssiDbm = rssi
        )
    }

    private fun parseMiBeacon(
        macAddress: String,
        deviceName: String,
        rssi: Int,
        data: ByteArray
    ): BleHygrometerReading? {
        if (data.size < 5) return null
        val frameCtrl = readUInt16LE(data, 0)
        val isEncrypted = (frameCtrl and 0x0008) != 0
        val hasMac = (frameCtrl and 0x0010) != 0
        val hasCapability = (frameCtrl and 0x0020) != 0
        val hasObject = (frameCtrl and 0x0040) != 0
        val productId = readUInt16LE(data, 2)

        val knownHygrometerProduct = productId in setOf(
            0x01AA, // LYWSDCGQ
            0x045B, // LYWSD02
            0x055B, // LYWSD03MMC
            0x0576, // CGD1
            0x0347, // CGG1
            0x0B48, // CGG1-M
            0x03BC, // GCLS002
            0x04E1, // XMMF01JQD
            0x0A83, // CGDK2
            0x1203, // XMWSDJ04MMC
            0x2832  // MJWSD05MMC
        )

        if (isEncrypted) {
            return if (knownHygrometerProduct) {
                BleHygrometerReading(
                    macAddress = macAddress,
                    deviceName = deviceName,
                    protocol = "MiBeacon (已加密)",
                    rssiDbm = rssi,
                    isEncrypted = true
                )
            } else {
                null
            }
        }

        if (!hasObject) return null

        var offset = 5 // frameCtrl(2) + productId(2) + frameCounter(1)
        if (hasMac) offset += 6
        if (hasCapability) {
            if (offset >= data.size) return null
            val cap = data[offset].toInt() and 0xFF
            offset += 1
            if ((cap and 0x20) != 0) offset += 2 // IO capability
        }

        if (offset + 3 > data.size) return null
        val objId = readUInt16LE(data, offset)
        val objLen = data[offset + 2].toInt() and 0xFF
        val payloadOffset = offset + 3
        if (payloadOffset + objLen > data.size) return null

        var tempC: Float? = null
        var hum: Float? = null
        var battPct: Int? = null

        when (objId) {
            0x1004 -> if (objLen >= 2) {
                tempC = readInt16LE(data, payloadOffset) / 10f
            }
            0x1006 -> if (objLen >= 2) {
                hum = readUInt16LE(data, payloadOffset) / 10f
            }
            0x100A -> if (objLen >= 1) {
                battPct = (data[payloadOffset].toInt() and 0xFF).coerceIn(0, 100)
            }
            0x100D -> if (objLen >= 4) {
                tempC = readInt16LE(data, payloadOffset) / 10f
                hum = readUInt16LE(data, payloadOffset + 2) / 10f
            }
            else -> if (!knownHygrometerProduct) return null
        }

        if (tempC == null && hum == null && battPct == null) return null
        return BleHygrometerReading(
            macAddress = macAddress,
            deviceName = deviceName,
            protocol = "MiBeacon",
            temperatureCelsius = tempC?.takeIf { it in -50f..120f },
            humidityPercent = hum?.takeIf { it in 0f..100f },
            batteryPercent = battPct,
            rssiDbm = rssi
        )
    }

    private fun parseQingping(
        macAddress: String,
        deviceName: String,
        rssi: Int,
        data: ByteArray
    ): BleHygrometerReading? {
        // Qingping header: frameCtrl(1) + productId(1) + MAC(6) = 8 bytes, followed by TLV entries
        if (data.size < 10) return null
        var idx = 8
        var tempC: Float? = null
        var hum: Float? = null
        var battPct: Int? = null

        while (idx + 2 <= data.size) {
            val type = data[idx].toInt() and 0xFF
            val len = data[idx + 1].toInt() and 0xFF
            val payload = idx + 2
            if (payload + len > data.size) break
            when (type) {
                0x01 -> if (len >= 4) {
                    tempC = readInt16LE(data, payload) / 10f
                    hum = readUInt16LE(data, payload + 2) / 10f
                }
                0x02 -> if (len >= 1) {
                    battPct = (data[payload].toInt() and 0xFF).coerceIn(0, 100)
                }
            }
            idx = payload + len
        }

        if (tempC == null && hum == null) return null
        return BleHygrometerReading(
            macAddress = macAddress,
            deviceName = deviceName,
            protocol = "Qingping",
            temperatureCelsius = tempC?.takeIf { it in -50f..120f },
            humidityPercent = hum?.takeIf { it in 0f..100f },
            batteryPercent = battPct,
            rssiDbm = rssi
        )
    }

    private fun readInt16LE(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()

    private fun readUInt16LE(bytes: ByteArray, offset: Int): Int =
        readInt16LE(bytes, offset) and 0xFFFF

    private fun readInt16BE(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 2).order(ByteOrder.BIG_ENDIAN).short.toInt()

    private fun readUInt16BE(bytes: ByteArray, offset: Int): Int =
        readInt16BE(bytes, offset) and 0xFFFF
}
