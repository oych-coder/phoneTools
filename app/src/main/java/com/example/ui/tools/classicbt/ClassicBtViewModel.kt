package com.example.ui.tools.classicbt

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ClassicBtUiState(
    val isBluetoothSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = true,
    val adapterName: String = "本机蓝牙",
    val selectedTab: ClassicBtTab = ClassicBtTab.PAIRED,
    val isDiscovering: Boolean = false,
    val pairedDevices: List<ClassicBtDeviceItem> = emptyList(),
    val discoveredDevices: List<ClassicBtDeviceItem> = emptyList(),
    val expandedMac: String? = null,
    val statusNotice: String = "已加载系统配对设备"
) {
    val activeList: List<ClassicBtDeviceItem>
        get() = when (selectedTab) {
            ClassicBtTab.PAIRED -> pairedDevices
            ClassicBtTab.DISCOVERED -> discoveredDevices
        }

    val connectedPairedCount: Int
        get() = pairedDevices.count { it.isConnected }
}

class ClassicBtViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _uiState = MutableStateFlow(
        ClassicBtUiState(
            isBluetoothSupported = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) &&
                bluetoothAdapter != null,
            isBluetoothEnabled = bluetoothAdapter?.isEnabled == true
        )
    )
    val uiState: StateFlow<ClassicBtUiState> = _uiState.asStateFlow()

    private val discoveredMap = ConcurrentHashMap<String, ClassicBtDeviceItem>()
    private val rawDeviceMap = ConcurrentHashMap<String, BluetoothDevice>()
    private val aclConnectedMacs = ConcurrentHashMap.newKeySet<String>()
    private val a2dpConnectedMacs = ConcurrentHashMap.newKeySet<String>()
    private val hfpConnectedMacs = ConcurrentHashMap.newKeySet<String>()

    private var a2dpProxy: BluetoothProfile? = null
    private var hfpProxy: BluetoothProfile? = null
    private var isReceiverRegistered = false

    private val profileListener = object : BluetoothProfile.ServiceListener {
        @SuppressLint("MissingPermission")
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (!hasClassicBtPermissions()) {
                try { bluetoothAdapter?.closeProfileProxy(profile, proxy) } catch (_: Exception) {}
                return
            }
            when (profile) {
                BluetoothProfile.A2DP -> {
                    a2dpProxy = proxy
                    a2dpConnectedMacs.clear()
                    try {
                        proxy.connectedDevices.forEach { d -> d.address?.let { a2dpConnectedMacs.add(it) } }
                    } catch (_: Exception) {
                    }
                }
                BluetoothProfile.HEADSET -> {
                    hfpProxy = proxy
                    hfpConnectedMacs.clear()
                    try {
                        proxy.connectedDevices.forEach { d -> d.address?.let { hfpConnectedMacs.add(it) } }
                    } catch (_: Exception) {
                    }
                }
            }
            refreshPairedDevices()
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> {
                    a2dpProxy = null
                    a2dpConnectedMacs.clear()
                }
                BluetoothProfile.HEADSET -> {
                    hfpProxy = null
                    hfpConnectedMacs.clear()
                }
            }
            refreshPairedDevices()
        }
    }

    private val btReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = state == BluetoothAdapter.STATE_ON
                    _uiState.update { it.copy(isBluetoothEnabled = enabled) }
                    if (enabled) {
                        attachProfileProxies()
                        refreshPairedDevices()
                    } else {
                        _uiState.update {
                            it.copy(
                                isDiscovering = false,
                                pairedDevices = emptyList(),
                                discoveredDevices = emptyList(),
                                statusNotice = "系统蓝牙已关闭"
                            )
                        }
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _uiState.update {
                        it.copy(
                            isDiscovering = true,
                            statusNotice = "正在搜索周边经典蓝牙设备（约 12 秒）..."
                        )
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _uiState.update { state ->
                        state.copy(
                            isDiscovering = false,
                            statusNotice = "周边搜索完成 · 共发现 ${state.discoveredDevices.size} 台设备"
                        )
                    }
                }

                BluetoothDevice.ACTION_FOUND -> {
                    val device = extractDeviceExtra(intent) ?: return
                    val rawRssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    val rssi = if (rawRssi != Short.MIN_VALUE.toInt()) rawRssi else null
                    recordDiscoveredDevice(device, rssi)
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    refreshPairedDevices()
                    val device = extractDeviceExtra(intent) ?: return
                    val existing = discoveredMap[device.address]
                    if (existing != null) {
                        recordDiscoveredDevice(device, existing.rssiDbm)
                    }
                }

                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val device = extractDeviceExtra(intent) ?: return
                    device.address?.let { aclConnectedMacs.add(it) }
                    refreshPairedDevices()
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val device = extractDeviceExtra(intent) ?: return
                    device.address?.let {
                        aclConnectedMacs.remove(it)
                        a2dpConnectedMacs.remove(it)
                        hfpConnectedMacs.remove(it)
                    }
                    refreshPairedDevices()
                }
            }
        }
    }

    fun hasClassicBtPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun activate() {
        val adapter = bluetoothAdapter
        val enabled = adapter?.isEnabled == true
        val localName = if (enabled && hasClassicBtPermissions()) {
            try { adapter?.name?.takeIf { it.isNotBlank() } ?: "本机蓝牙" } catch (_: Exception) { "本机蓝牙" }
        } else {
            "本机蓝牙"
        }
        _uiState.update { it.copy(isBluetoothEnabled = enabled, adapterName = localName) }

        if (!isReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
            ContextCompat.registerReceiver(
                appContext,
                btReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            isReceiverRegistered = true
        }

        if (enabled && hasClassicBtPermissions()) {
            attachProfileProxies()
            refreshPairedDevices()
        }
    }

    /**
     * Strict lifecycle cleanup: cancel discovery, unregister receivers, and close profile proxies.
     */
    @SuppressLint("MissingPermission")
    fun releaseAllResources() {
        stopDiscovery()
        if (isReceiverRegistered) {
            try {
                appContext.unregisterReceiver(btReceiver)
            } catch (_: IllegalArgumentException) {
            }
            isReceiverRegistered = false
        }
        val adapter = bluetoothAdapter
        a2dpProxy?.let { proxy ->
            try { adapter?.closeProfileProxy(BluetoothProfile.A2DP, proxy) } catch (_: Exception) {}
            a2dpProxy = null
        }
        hfpProxy?.let { proxy ->
            try { adapter?.closeProfileProxy(BluetoothProfile.HEADSET, proxy) } catch (_: Exception) {}
            hfpProxy = null
        }
    }

    fun selectTab(tab: ClassicBtTab) {
        _uiState.update { it.copy(selectedTab = tab, expandedMac = null) }
    }

    fun toggleExpanded(macAddress: String) {
        _uiState.update { state ->
            state.copy(expandedMac = if (state.expandedMac == macAddress) null else macAddress)
        }
    }

    fun toggleDiscovery() {
        if (_uiState.value.isDiscovering) {
            stopDiscovery()
        } else {
            startDiscovery()
        }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        if (!hasClassicBtPermissions()) return
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) {
            _uiState.update { it.copy(isBluetoothEnabled = false, isDiscovering = false) }
            return
        }

        try {
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
            discoveredMap.clear()
            _uiState.update {
                it.copy(
                    selectedTab = ClassicBtTab.DISCOVERED,
                    discoveredDevices = emptyList(),
                    expandedMac = null
                )
            }
            val started = adapter.startDiscovery()
            if (!started) {
                _uiState.update {
                    it.copy(isDiscovering = false, statusNotice = "无法启动经典蓝牙搜索，请检查蓝牙状态")
                }
            }
        } catch (_: SecurityException) {
            _uiState.update { it.copy(isDiscovering = false, statusNotice = "缺少蓝牙扫描权限") }
        } catch (_: Exception) {
            _uiState.update { it.copy(isDiscovering = false, statusNotice = "启动搜索异常") }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        val adapter = bluetoothAdapter ?: return
        val wasDiscovering = _uiState.value.isDiscovering
        try {
            if (hasClassicBtPermissions() && adapter.isEnabled && adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
        } catch (_: Exception) {
        }
        _uiState.update { state ->
            state.copy(
                isDiscovering = false,
                statusNotice = if (wasDiscovering) {
                    "已停止搜索 · 共发现 ${state.discoveredDevices.size} 台设备"
                } else {
                    state.statusNotice
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshPairedDevices() {
        if (!hasClassicBtPermissions()) return
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) return

        // Also inspect active GATT connections to detect dual-mode wearables / peripherals
        try {
            bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT)?.forEach { d ->
                d.address?.let { aclConnectedMacs.add(it) }
            }
        } catch (_: Exception) {
        }

        val bonded = try {
            adapter.bondedDevices.orEmpty()
        } catch (_: SecurityException) {
            emptySet()
        }

        val items = bonded.map { device ->
            rawDeviceMap[device.address] = device
            mapBluetoothDevice(device, rssi = discoveredMap[device.address]?.rssiDbm)
        }.sortedWith(
            compareByDescending<ClassicBtDeviceItem> { it.isConnected }
                .thenBy { it.displayName.lowercase(Locale.US) }
        )

        _uiState.update { state ->
            state.copy(
                pairedDevices = items,
                statusNotice = if (state.isDiscovering) {
                    state.statusNotice
                } else {
                    "已配对 ${items.size} 台 · 当前活跃连接 ${items.count { it.isConnected }} 台"
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun initiateBonding(macAddress: String) {
        if (!hasClassicBtPermissions()) return
        val device = rawDeviceMap[macAddress] ?: bluetoothAdapter?.getRemoteDevice(macAddress) ?: return
        stopDiscovery()
        try {
            device.createBond()
            _uiState.update { it.copy(statusNotice = "已向 ${device.address} 发起系统配对请求") }
        } catch (_: Exception) {
            _uiState.update { it.copy(statusNotice = "发起配对失败") }
        }
    }

    @SuppressLint("MissingPermission")
    private fun attachProfileProxies() {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled || !hasClassicBtPermissions()) return
        try {
            if (a2dpProxy == null) {
                adapter.getProfileProxy(appContext, profileListener, BluetoothProfile.A2DP)
            }
            if (hfpProxy == null) {
                adapter.getProfileProxy(appContext, profileListener, BluetoothProfile.HEADSET)
            }
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun recordDiscoveredDevice(device: BluetoothDevice, rssi: Int?) {
        val mac = device.address ?: return
        rawDeviceMap[mac] = device
        val item = mapBluetoothDevice(device, rssi = rssi)
        discoveredMap[mac] = item
        val sorted = discoveredMap.values.sortedWith(
            compareByDescending<ClassicBtDeviceItem> { it.rssiDbm ?: Int.MIN_VALUE }
                .thenByDescending { it.isBonded }
        )
        _uiState.update { state ->
            state.copy(
                discoveredDevices = sorted,
                statusNotice = if (state.isDiscovering) {
                    "正在搜索周边经典蓝牙 · 已发现 ${sorted.size} 台"
                } else {
                    state.statusNotice
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun mapBluetoothDevice(device: BluetoothDevice, rssi: Int?): ClassicBtDeviceItem {
        val mac = device.address.orEmpty()
        val name = try { device.name } catch (_: SecurityException) { null }
        val btClass = try { device.bluetoothClass } catch (_: SecurityException) { null }
        val type = try { device.type } catch (_: SecurityException) { BluetoothDevice.DEVICE_TYPE_UNKNOWN }
        val bondState = try { device.bondState } catch (_: SecurityException) { BluetoothDevice.BOND_NONE }
        val uuids = try {
            device.uuids?.map { ClassicBtClassifier.mapServiceUuidShortName(it.uuid.toString()) }
                ?.distinct()
                .orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        val activeProfiles = buildList {
            if (a2dpConnectedMacs.contains(mac)) add("A2DP")
            if (hfpConnectedMacs.contains(mac)) add("HFP")
        }
        val connected = activeProfiles.isNotEmpty() || aclConnectedMacs.contains(mac)
        val classHex = btClass?.deviceClass?.let { String.format(Locale.US, "0x%04X", it) } ?: "--"

        return ClassicBtDeviceItem(
            macAddress = mac,
            name = name,
            category = ClassicBtClassifier.classifyDevice(btClass, name),
            transportLabel = ClassicBtClassifier.formatTransportType(type),
            isBonded = bondState == BluetoothDevice.BOND_BONDED,
            isBonding = bondState == BluetoothDevice.BOND_BONDING,
            isConnected = connected,
            connectedProfiles = activeProfiles,
            rssiDbm = rssi,
            deviceClassHex = classHex,
            supportedProfiles = uuids
        )
    }

    private fun extractDeviceExtra(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    override fun onCleared() {
        releaseAllResources()
        super.onCleared()
    }
}
