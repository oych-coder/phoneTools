package com.example.ui.tools.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Real Android BLE Peripheral Engine powering nRF Connect-style Advertising (Legacy + BLE 5 Extended)
 * and a connectable Local GATT Server (Device Info 0x180A, Battery 0x180F, Nordic UART NUS).
 */
class BleAdvertiserGattEngine(
    private val context: Context,
    private val bluetoothManager: BluetoothManager?,
    private val onStateChanged: ((BleAdvertiserState) -> BleAdvertiserState) -> Unit,
    private val onLog: (BleLogLevel, String, String) -> Unit
) {
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private var gattServer: BluetoothGattServer? = null
    private var nusTxCharacteristic: BluetoothGattCharacteristic? = null
    private var batteryCharacteristic: BluetoothGattCharacteristic? = null
    private var batteryLevelValue: Int = 88

    private val connectedDevices = ConcurrentHashMap<String, BluetoothDevice>()
    private val subscribedCentrals = ConcurrentHashMap<String, MutableSet<UUID>>()
    private val connectedAtMap = ConcurrentHashMap<String, Long>()

    private var activeLegacyCallback: AdvertiseCallback? = null
    private var activeExtendedCallback: Any? = null // AdvertisingSetCallback (API 26+)

    @SuppressLint("MissingPermission")
    fun startGattServer(): Boolean {
        if (gattServer != null) return true
        val manager = bluetoothManager ?: run {
            onLog(BleLogLevel.ERROR, "GATT_SRV", "BluetoothManager 不可用")
            return false
        }
        return try {
            val server = manager.openGattServer(context, gattServerCallback)
            if (server == null) {
                onLog(BleLogLevel.ERROR, "GATT_SRV", "无法打开本地 BluetoothGattServer")
                onStateChanged { it.copy(isGattServerRunning = false, gattServerStatus = "无法启动本地 GATT Server") }
                return false
            }
            gattServer = server
            registerBuiltInServices(server)
            val serviceSummaries = listOf(
                BleLocalGattServiceInfo(
                    uuid = BleMetadataLookup.DIS_SERVICE_UUID,
                    shortUuid = "0x180A",
                    displayName = "Device Information",
                    characteristicsSummary = "Manufacturer (0x2A29 R) · Model (0x2A24 R)"
                ),
                BleLocalGattServiceInfo(
                    uuid = BleMetadataLookup.BATTERY_SERVICE_UUID,
                    shortUuid = "0x180F",
                    displayName = "Battery Service",
                    characteristicsSummary = "Battery Level (0x2A19 R/N)"
                ),
                BleLocalGattServiceInfo(
                    uuid = BleMetadataLookup.NUS_SERVICE_UUID,
                    shortUuid = "6E400001...",
                    displayName = "Nordic UART Service (NUS)",
                    characteristicsSummary = "RX Write (6E400002) · TX Notify (6E400003)"
                )
            )
            onStateChanged {
                it.copy(
                    isGattServerRunning = true,
                    gattServerStatus = "已启动 · 3 项内置服务就绪 (DIS / Battery / NUS)",
                    localServices = serviceSummaries
                )
            }
            onLog(BleLogLevel.INFO, "GATT_SRV", "本地 GATT Server 已启动，已注册 DIS / Battery / NUS 服务")
            true
        } catch (e: SecurityException) {
            onLog(BleLogLevel.ERROR, "GATT_SRV", "缺少蓝牙连接权限，无法启动 GATT Server")
            onStateChanged { it.copy(isGattServerRunning = false, gattServerStatus = "缺少 BLUETOOTH_CONNECT 权限") }
            false
        } catch (e: Exception) {
            onLog(BleLogLevel.ERROR, "GATT_SRV", "GATT Server 启动异常: ${e.localizedMessage}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerBuiltInServices(server: BluetoothGattServer) {
        // 1. Device Information Service (0x180A)
        val dis = BluetoothGattService(
            BleMetadataLookup.DIS_SERVICE_UUID,
            BluetoothGattService.SERVICE_TYPE_PRIMARY
        )
        val manufChar = BluetoothGattCharacteristic(
            BleMetadataLookup.DIS_MANUF_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        val modelChar = BluetoothGattCharacteristic(
            BleMetadataLookup.DIS_MODEL_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        dis.addCharacteristic(manufChar)
        dis.addCharacteristic(modelChar)
        server.addService(dis)

        // 2. Battery Service (0x180F)
        val batterySvc = BluetoothGattService(
            BleMetadataLookup.BATTERY_SERVICE_UUID,
            BluetoothGattService.SERVICE_TYPE_PRIMARY
        )
        val batChar = BluetoothGattCharacteristic(
            BleMetadataLookup.BATTERY_LEVEL_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        batChar.addDescriptor(
            BluetoothGattDescriptor(
                BleMetadataLookup.CCCD_UUID,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            )
        )
        batteryCharacteristic = batChar
        batterySvc.addCharacteristic(batChar)
        server.addService(batterySvc)

        // 3. Nordic UART Service (NUS)
        val nus = BluetoothGattService(
            BleMetadataLookup.NUS_SERVICE_UUID,
            BluetoothGattService.SERVICE_TYPE_PRIMARY
        )
        val rxChar = BluetoothGattCharacteristic(
            BleMetadataLookup.NUS_RX_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        val txChar = BluetoothGattCharacteristic(
            BleMetadataLookup.NUS_TX_CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        txChar.addDescriptor(
            BluetoothGattDescriptor(
                BleMetadataLookup.CCCD_UUID,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            )
        )
        nusTxCharacteristic = txChar
        nus.addCharacteristic(rxChar)
        nus.addCharacteristic(txChar)
        server.addService(nus)
    }

    @SuppressLint("MissingPermission")
    fun stopGattServer() {
        val srv = gattServer ?: return
        gattServer = null
        nusTxCharacteristic = null
        batteryCharacteristic = null
        connectedDevices.clear()
        subscribedCentrals.clear()
        connectedAtMap.clear()
        try {
            srv.clearServices()
            srv.close()
        } catch (_: Exception) {
        }
        onStateChanged {
            it.copy(
                isGattServerRunning = false,
                gattServerStatus = "本地 GATT Server 已停止",
                connectedCentrals = emptyList()
            )
        }
        onLog(BleLogLevel.INFO, "GATT_SRV", "本地 GATT Server 已关闭")
    }

    @SuppressLint("MissingPermission")
    fun updateBatteryLevelAndNotify(percent: Int) {
        batteryLevelValue = percent.coerceIn(0, 100)
        onStateChanged { it.copy(batteryLevelPercent = batteryLevelValue) }
        val srv = gattServer ?: return
        val batChar = batteryCharacteristic ?: return
        val payload = byteArrayOf(batteryLevelValue.toByte())
        var sentCount = 0
        for ((mac, device) in connectedDevices) {
            if (subscribedCentrals[mac]?.contains(BleMetadataLookup.BATTERY_LEVEL_CHAR_UUID) == true) {
                notifyDevice(srv, device, batChar, payload)
                sentCount++
            }
        }
        if (sentCount > 0) {
            onLog(BleLogLevel.APPLICATION, "GATT_SRV", "已向 $sentCount 台订阅客户端推送电量 $batteryLevelValue%")
        }
    }

    @SuppressLint("MissingPermission")
    fun sendNusNotification(payload: ByteArray, label: String): Int {
        val srv = gattServer ?: return 0
        val txChar = nusTxCharacteristic ?: return 0
        var count = 0
        for ((mac, device) in connectedDevices) {
            val isSubscribed = subscribedCentrals[mac]?.contains(BleMetadataLookup.NUS_TX_CHAR_UUID) == true
            if (isSubscribed || connectedDevices.size == 1) {
                notifyDevice(srv, device, txChar, payload)
                count++
            }
        }
        val hex = BleMetadataLookup.bytesToHex(payload)
        onStateChanged { it.copy(lastServerNotifyText = "$label [$hex]") }
        onLog(
            BleLogLevel.APPLICATION,
            "GATT_SRV",
            if (count > 0) "NUS TX Notify -> $count 台设备: $label ($hex)" else "当前无连入的 Central 设备可推送 ($label)"
        )
        return count
    }

    @SuppressLint("MissingPermission")
    private fun notifyDevice(
        server: BluetoothGattServer,
        device: BluetoothDevice,
        characteristic: BluetoothGattCharacteristic,
        payload: ByteArray
    ) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                server.notifyCharacteristicChanged(device, characteristic, false, payload)
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = payload
                @Suppress("DEPRECATION")
                server.notifyCharacteristicChanged(device, characteristic, false)
            }
        } catch (e: Exception) {
            onLog(BleLogLevel.WARNING, "GATT_SRV", "推送 Notify 失败: ${e.localizedMessage}")
        }
    }

    @SuppressLint("MissingPermission")
    fun startAdvertising(config: BleAdvertiserConfig) {
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            onStateChanged { it.copy(isAdvertising = false, statusMessage = "蓝牙未开启，无法发送广播") }
            return
        }
        val advertiser = btAdapter.bluetoothLeAdvertiser
        if (advertiser == null) {
            onStateChanged { it.copy(isAdvertising = false, statusMessage = "当前设备硬件不支持 BLE 外设广播模式") }
            onLog(BleLogLevel.ERROR, "ADV", "BluetoothLeAdvertiser 为 null（硬件不支持外设广播）")
            return
        }

        stopAdvertising(silent = true)

        // Ensure connectable GATT Server is ready if connectable advertising is enabled
        if (config.connectable && gattServer == null) {
            startGattServer()
        }

        val advDataBuilder = AdvertiseData.Builder()
            .setIncludeDeviceName(config.includeDeviceName && !config.scanResponseIncludeName)
            .setIncludeTxPowerLevel(config.includeTxPower)

        BleMetadataLookup.parseFlexibleUuid(config.serviceUuid)?.let { uuid ->
            advDataBuilder.addServiceUuid(ParcelUuid(uuid))
        }

        val mfgId = config.manufacturerIdHex.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
        val mfgBytes = BleMetadataLookup.parseHexInput(config.manufacturerDataHex)
        if (mfgId != null && mfgBytes != null) {
            advDataBuilder.addManufacturerData(mfgId, mfgBytes)
        }

        val svcDataUuid = BleMetadataLookup.parseFlexibleUuid(config.serviceDataUuid)
        val svcDataBytes = BleMetadataLookup.parseHexInput(config.serviceDataHex)
        if (svcDataUuid != null && svcDataBytes != null) {
            advDataBuilder.addServiceData(ParcelUuid(svcDataUuid), svcDataBytes)
        }

        val advData = advDataBuilder.build()
        val scanResponse = if (config.scannable && config.scanResponseIncludeName) {
            AdvertiseData.Builder()
                .setIncludeDeviceName(true)
                .build()
        } else {
            null
        }

        val useExtended = config.useExtendedAdv && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            btAdapter.isLeExtendedAdvertisingSupported

        try {
            if (useExtended && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val primaryPhy = if (config.primaryPhy == BlePhyChoice.LE_CODED_S2 ||
                    config.primaryPhy == BlePhyChoice.LE_CODED_S8
                ) {
                    BluetoothDevice.PHY_LE_CODED
                } else {
                    BluetoothDevice.PHY_LE_1M
                }
                val secondaryPhy = when (config.secondaryPhy) {
                    BlePhyChoice.LE_2M -> BluetoothDevice.PHY_LE_2M
                    BlePhyChoice.LE_CODED_S2, BlePhyChoice.LE_CODED_S8 -> BluetoothDevice.PHY_LE_CODED
                    else -> BluetoothDevice.PHY_LE_1M
                }
                val params = AdvertisingSetParameters.Builder()
                    .setLegacyMode(false)
                    .setConnectable(config.connectable)
                    .setScannable(false) // BLE 5 spec: extended advertising cannot be both connectable & scannable
                    .setPrimaryPhy(primaryPhy)
                    .setSecondaryPhy(secondaryPhy)
                    .setInterval(config.interval.extendedIntervalUnits)
                    .setTxPowerLevel(config.txPower.extendedDbm)
                    .build()

                val extCallback = object : AdvertisingSetCallback() {
                    override fun onAdvertisingSetStarted(advertisingSet: AdvertisingSet?, txPower: Int, status: Int) {
                        if (status == ADVERTISE_SUCCESS) {
                            onStateChanged {
                                it.copy(
                                    isAdvertising = true,
                                    statusMessage = "BLE 5 扩展广播运行中 · Tx ${txPower} dBm · ${config.primaryPhy.label}/${config.secondaryPhy.label}"
                                )
                            }
                            onLog(
                                BleLogLevel.INFO,
                                "ADV",
                                "BLE 5 扩展广播已启动 (Tx=${txPower}dBm, Primary=${config.primaryPhy.label}, Secondary=${config.secondaryPhy.label})"
                            )
                        } else {
                            onStateChanged {
                                it.copy(isAdvertising = false, statusMessage = "扩展广播启动失败 (错误码 $status)")
                            }
                            onLog(BleLogLevel.ERROR, "ADV", "扩展广播启动失败: status=$status")
                        }
                    }

                    override fun onAdvertisingSetStopped(advertisingSet: AdvertisingSet?) {
                        onStateChanged { it.copy(isAdvertising = false, statusMessage = "扩展广播已停止") }
                    }
                }
                activeExtendedCallback = extCallback
                advertiser.startAdvertisingSet(params, advData, null, null, null, extCallback)
            } else {
                val settings = AdvertiseSettings.Builder()
                    .setAdvertiseMode(config.interval.legacyMode)
                    .setTxPowerLevel(config.txPower.legacyLevel)
                    .setConnectable(config.connectable)
                    .setTimeout(0)
                    .build()

                val legacyCallback = object : AdvertiseCallback() {
                    override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
                        onStateChanged {
                            it.copy(
                                isAdvertising = true,
                                statusMessage = "Legacy 广播运行中 · ${config.interval.label} · ${config.txPower.label}"
                            )
                        }
                        onLog(
                            BleLogLevel.INFO,
                            "ADV",
                            "Legacy 广播已启动 (${config.profileName}, connectable=${config.connectable}, mode=${config.interval.label})"
                        )
                    }

                    override fun onStartFailure(errorCode: Int) {
                        val reason = when (errorCode) {
                            ADVERTISE_FAILED_DATA_TOO_LARGE -> "载荷超过 31 字节上限，请精简字段或启用 BLE 5 扩展广播"
                            ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "系统并发广播实例已满"
                            ADVERTISE_FAILED_ALREADY_STARTED -> "广播已在运行"
                            ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "当前芯片不支持该广播参数"
                            else -> "广播启动失败 (错误码 $errorCode)"
                        }
                        onStateChanged { it.copy(isAdvertising = false, statusMessage = reason) }
                        onLog(BleLogLevel.ERROR, "ADV", reason)
                    }
                }
                activeLegacyCallback = legacyCallback
                if (scanResponse != null) {
                    advertiser.startAdvertising(settings, advData, scanResponse, legacyCallback)
                } else {
                    advertiser.startAdvertising(settings, advData, legacyCallback)
                }
            }
        } catch (e: SecurityException) {
            onStateChanged { it.copy(isAdvertising = false, statusMessage = "缺少 BLUETOOTH_ADVERTISE 权限") }
            onLog(BleLogLevel.ERROR, "ADV", "缺少 BLUETOOTH_ADVERTISE 权限")
        } catch (e: Exception) {
            onStateChanged { it.copy(isAdvertising = false, statusMessage = "广播启动异常: ${e.localizedMessage}") }
            onLog(BleLogLevel.ERROR, "ADV", "广播异常: ${e.localizedMessage}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopAdvertising(silent: Boolean = false) {
        val advertiser = adapter?.bluetoothLeAdvertiser
        activeLegacyCallback?.let { cb ->
            activeLegacyCallback = null
            try {
                advertiser?.stopAdvertising(cb)
            } catch (_: Exception) {
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (activeExtendedCallback as? AdvertisingSetCallback)?.let { cb ->
                activeExtendedCallback = null
                try {
                    advertiser?.stopAdvertisingSet(cb)
                } catch (_: Exception) {
                }
            }
        }
        if (!silent) {
            onStateChanged { it.copy(isAdvertising = false, statusMessage = "广播已停止") }
            onLog(BleLogLevel.INFO, "ADV", "BLE 广播已停止")
        }
    }

    fun release() {
        stopAdvertising(silent = true)
        stopGattServer()
    }

    private fun refreshCentralsSnapshot() {
        val list = connectedDevices.entries.map { (mac, dev) ->
            @SuppressLint("MissingPermission")
            val name = try { dev.name?.takeIf { it.isNotBlank() } } catch (_: Exception) { null } ?: "Central 设备"
            BleConnectedCentral(
                macAddress = mac,
                name = name,
                connectedAtMs = connectedAtMap[mac] ?: System.currentTimeMillis(),
                subscribedCount = subscribedCentrals[mac]?.size ?: 0
            )
        }
        onStateChanged { it.copy(connectedCentrals = list) }
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            val mac = device.address ?: return
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedDevices[mac] = device
                    connectedAtMap[mac] = System.currentTimeMillis()
                    subscribedCentrals.putIfAbsent(mac, mutableSetOf())
                    onLog(BleLogLevel.INFO, "GATT_SRV", "外部 Central 已连入: $mac")
                    refreshCentralsSnapshot()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    connectedDevices.remove(mac)
                    connectedAtMap.remove(mac)
                    subscribedCentrals.remove(mac)
                    onLog(BleLogLevel.INFO, "GATT_SRV", "外部 Central 已断开: $mac")
                    refreshCentralsSnapshot()
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic
        ) {
            val value = when (characteristic.uuid) {
                BleMetadataLookup.DIS_MANUF_CHAR_UUID -> Build.MANUFACTURER.toByteArray(Charsets.UTF_8)
                BleMetadataLookup.DIS_MODEL_CHAR_UUID -> Build.MODEL.toByteArray(Charsets.UTF_8)
                BleMetadataLookup.BATTERY_LEVEL_CHAR_UUID -> byteArrayOf(batteryLevelValue.toByte())
                BleMetadataLookup.NUS_TX_CHAR_UUID -> "READY".toByteArray(Charsets.UTF_8)
                else -> ByteArray(0)
            }
            val sliced = if (offset in 0 until value.size) value.copyOfRange(offset, value.size) else ByteArray(0)
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, sliced)
            onLog(
                BleLogLevel.DEBUG,
                "GATT_SRV",
                "Read ${BleMetadataLookup.formatUuidShort(characteristic.uuid)} from ${device.address}"
            )
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            val payload = value ?: ByteArray(0)
            val hex = BleMetadataLookup.bytesToHex(payload)
            val decoded = BleMetadataLookup.decodeCharacteristicValue(characteristic.uuid, payload)
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, payload)
            }
            onStateChanged {
                it.copy(lastCentralWriteHex = hex, lastCentralWriteText = decoded)
            }
            onLog(
                BleLogLevel.APPLICATION,
                "GATT_SRV",
                "RX Write ${BleMetadataLookup.formatUuidShort(characteristic.uuid)} <- ${device.address}: $decoded [$hex]"
            )
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            val mac = device.address
            if (descriptor.uuid == BleMetadataLookup.CCCD_UUID && value != null && value.size >= 2) {
                val charUuid = descriptor.characteristic.uuid
                val enabled = value[0].toInt() != 0
                val set = subscribedCentrals.getOrPut(mac) { mutableSetOf() }
                if (enabled) set.add(charUuid) else set.remove(charUuid)
                onLog(
                    BleLogLevel.INFO,
                    "GATT_SRV",
                    "${if (enabled) "订阅" else "取消订阅"} ${BleMetadataLookup.formatUuidShort(charUuid)} ($mac)"
                )
                refreshCentralsSnapshot()
            }
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            descriptor: BluetoothGattDescriptor
        ) {
            val subscribed = subscribedCentrals[device.address]?.contains(descriptor.characteristic.uuid) == true
            val resp = if (subscribed) {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            } else {
                BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            }
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, resp)
        }
    }
}
