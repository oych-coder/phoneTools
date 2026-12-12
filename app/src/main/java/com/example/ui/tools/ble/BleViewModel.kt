package com.example.ui.tools.ble

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.wireless.BleHygrometerParser
import com.example.data.wireless.BleHygrometerRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BleUiState(
    val activeTab: BleWorkbenchTab = BleWorkbenchTab.SCANNER,
    val isBleSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = true,
    val isScanning: Boolean = false,
    val scannerConfig: BleScannerConfig = BleScannerConfig(),
    val devices: List<BleScannedDevice> = emptyList(),
    val selectedScanMac: String? = null,
    val statusNotice: String = "点击扫描发现周边低功耗蓝牙设备",
    val sessions: Map<String, BleDeviceSession> = emptyMap(),
    val sessionOrder: List<String> = emptyList(),
    val activeSessionMac: String? = null,
    val advertiser: BleAdvertiserState = BleAdvertiserState(),
    val logs: List<BleLogEntry> = emptyList(),
    val minLogLevel: BleLogLevel = BleLogLevel.VERBOSE,
    val localDeviceInfo: BleLocalDeviceInfo = BleLocalDeviceInfo()
) {
    val hygrometerCount: Int
        get() = devices.count { it.hygrometerReading != null }

    val connectedCount: Int
        get() = sessions.values.count {
            it.status == BleConnectionStatus.CONNECTED ||
                it.status == BleConnectionStatus.CONNECTING ||
                it.status == BleConnectionStatus.DISCOVERING
        }

    val activeSession: BleDeviceSession?
        get() = activeSessionMac?.let { sessions[it] } ?: sessionOrder.firstOrNull()?.let { sessions[it] }

    val filteredDevices: List<BleScannedDevice>
        get() {
            val q = scannerConfig.filterQuery.trim()
            return devices.filter { dev ->
                val matchesRssi = scannerConfig.minRssiThreshold <= -100 || dev.rssiDbm >= scannerConfig.minRssiThreshold
                val matchesHygro = !scannerConfig.onlyHygrometers || dev.hygrometerReading != null
                val matchesConn = !scannerConfig.onlyConnectable || dev.isConnectable
                val matchesNamed = !scannerConfig.onlyNamed || !dev.name.isNullOrBlank()
                val matchesQuery = q.isEmpty() ||
                    dev.displayName.contains(q, ignoreCase = true) ||
                    dev.macAddress.contains(q, ignoreCase = true) ||
                    (dev.vendorName?.contains(q, ignoreCase = true) == true) ||
                    dev.serviceUuids.any { it.contains(q, ignoreCase = true) }
                matchesRssi && matchesHygro && matchesConn && matchesNamed && matchesQuery
            }
        }
}

class BleViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _uiState = MutableStateFlow(
        BleUiState(
            isBleSupported = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) &&
                bluetoothAdapter != null,
            isBluetoothEnabled = bluetoothAdapter?.isEnabled == true
        )
    )
    val uiState: StateFlow<BleUiState> = _uiState.asStateFlow()

    // Scan caches kept off UI recomposition path and flushed at ~3.5 Hz
    private val scannedMap = ConcurrentHashMap<String, BleScannedDevice>()
    private val rawDeviceCache = ConcurrentHashMap<String, BluetoothDevice>()
    private val lastAdvNanosMap = ConcurrentHashMap<String, Long>()
    private val avgIntervalMsMap = ConcurrentHashMap<String, Double>()

    // Multi-device GATT Client connection pool
    private val activeGatts = ConcurrentHashMap<String, BluetoothGatt>()
    private val rssiPollJobs = ConcurrentHashMap<String, Job>()
    private val mtuFallbackJobs = ConcurrentHashMap<String, Job>()
    private val logIdGen = AtomicLong(1L)

    private var leScanner: BluetoothLeScanner? = null
    private var scanFlushJob: Job? = null
    private var isAdapterReceiverRegistered = false

    private val advertiserEngine = BleAdvertiserGattEngine(
        context = appContext,
        bluetoothManager = bluetoothManager,
        onStateChanged = { transform ->
            _uiState.update { it.copy(advertiser = transform(it.advertiser)) }
        },
        onLog = { level, tag, msg -> appendLog(level, tag, msg) }
    )

    companion object {
        private const val UI_FLUSH_MS = 280L
        private const val RSSI_POLL_MS = 1200L
        private const val MTU_FALLBACK_TIMEOUT_MS = 2200L
        private const val MAX_RSSI_SAMPLES = 40
        private const val MAX_LOG_ENTRIES = 500
    }

    init {
        refreshLocalDeviceInfo()
    }

    private val adapterStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            val enabled = state == BluetoothAdapter.STATE_ON
            _uiState.update { it.copy(isBluetoothEnabled = enabled) }
            refreshLocalDeviceInfo()
            if (!enabled) {
                appendLog(BleLogLevel.WARNING, "SYSTEM", "系统蓝牙已关闭，释放活跃扫描与连接")
                stopScan()
                advertiserEngine.stopAdvertising(silent = true)
                disconnectAllSessions()
            } else {
                appendLog(BleLogLevel.INFO, "SYSTEM", "系统蓝牙已就绪")
            }
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            processScanResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { processScanResult(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            appendLog(BleLogLevel.ERROR, "SCANNER", "BLE 扫描启动失败 (错误码 $errorCode)")
            _uiState.update {
                it.copy(
                    isScanning = false,
                    statusNotice = "BLE 扫描启动失败 (错误码 $errorCode)，请检查扫描器参数"
                )
            }
            scanFlushJob?.cancel()
            scanFlushJob = null
        }
    }

    fun selectTab(tab: BleWorkbenchTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == BleWorkbenchTab.DEVICE_INFO) {
            refreshLocalDeviceInfo()
        }
    }

    fun registerLifecycleObservers() {
        _uiState.update { it.copy(isBluetoothEnabled = bluetoothAdapter?.isEnabled == true) }
        refreshLocalDeviceInfo()
        if (!isAdapterReceiverRegistered) {
            ContextCompat.registerReceiver(
                appContext,
                adapterStateReceiver,
                IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
            isAdapterReceiverRegistered = true
        }
    }

    fun pauseTransientScanning() {
        if (_uiState.value.isScanning) {
            stopScan()
        }
    }

    fun releaseAllResources() {
        stopScan()
        advertiserEngine.release()
        disconnectAllSessions()
        if (isAdapterReceiverRegistered) {
            try {
                appContext.unregisterReceiver(adapterStateReceiver)
            } catch (_: IllegalArgumentException) {
            }
            isAdapterReceiverRegistered = false
        }
    }

    fun hasBlePermissions(): Boolean {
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

    fun hasAdvertisePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_ADVERTISE) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    // --- Scanner Control & Configuration ---

    fun toggleScan() {
        if (_uiState.value.isScanning) stopScan() else startScan()
    }

    fun startScanIfReady() {
        registerLifecycleObservers()
        if (hasBlePermissions() &&
            bluetoothAdapter?.isEnabled == true &&
            !_uiState.value.isScanning &&
            _uiState.value.activeTab == BleWorkbenchTab.SCANNER &&
            _uiState.value.sessions.isEmpty()
        ) {
            startScan()
        }
    }

    fun updateScannerConfig(transform: (BleScannerConfig) -> BleScannerConfig) {
        val prev = _uiState.value.scannerConfig
        val next = transform(prev)
        _uiState.update { it.copy(scannerConfig = next) }
        val hardwareParamsChanged = prev.scanMode != next.scanMode ||
            prev.phyMode != next.phyMode ||
            prev.legacyOnly != next.legacyOnly ||
            prev.reportDelayMs != next.reportDelayMs
        if (hardwareParamsChanged) {
            appendLog(
                BleLogLevel.INFO,
                "SCANNER",
                "更新扫描配置: Mode=${next.scanMode.label}, PHY=${next.phyMode.label}, LegacyOnly=${next.legacyOnly}, Delay=${next.reportDelayMs}ms"
            )
            if (_uiState.value.isScanning) {
                stopScan()
                startScan()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!hasBlePermissions()) return
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _uiState.update { it.copy(isBluetoothEnabled = false, isScanning = false) }
            return
        }
        val scanner = adapter.bluetoothLeScanner ?: run {
            _uiState.update { it.copy(isScanning = false, statusNotice = "当前设备 BLE 扫描器不可用") }
            return
        }
        if (_uiState.value.isScanning) return

        val cfg = _uiState.value.scannerConfig
        val builder = ScanSettings.Builder()
            .setScanMode(cfg.scanMode.androidValue)
            .setReportDelay(cfg.reportDelayMs)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setLegacy(cfg.legacyOnly)
            val phyVal = when (cfg.phyMode) {
                BleScanPhyOption.LE_1M -> BluetoothDevice.PHY_LE_1M
                BleScanPhyOption.LE_CODED -> if (adapter.isLeCodedPhySupported) {
                    BluetoothDevice.PHY_LE_CODED
                } else {
                    BluetoothDevice.PHY_LE_1M
                }
                BleScanPhyOption.ALL_SUPPORTED -> ScanSettings.PHY_LE_ALL_SUPPORTED
            }
            builder.setPhy(phyVal)
        }

        try {
            leScanner = scanner
            scanner.startScan(null, builder.build(), scanCallback)
            _uiState.update {
                it.copy(
                    isBluetoothEnabled = true,
                    isScanning = true,
                    statusNotice = "BLE 实时扫描中 · ${cfg.scanMode.label}"
                )
            }
            appendLog(BleLogLevel.INFO, "SCANNER", "开始扫描 (${cfg.scanMode.label}, ${cfg.phyMode.label})")
            startFlushLoop()
        } catch (_: SecurityException) {
            _uiState.update { it.copy(isScanning = false, statusNotice = "缺少蓝牙扫描权限") }
        } catch (e: Exception) {
            _uiState.update { it.copy(isScanning = false, statusNotice = "无法启动 BLE 扫描: ${e.localizedMessage}") }
            appendLog(BleLogLevel.ERROR, "SCANNER", "启动扫描异常: ${e.localizedMessage}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanFlushJob?.cancel()
        scanFlushJob = null
        if (_uiState.value.isScanning) {
            try {
                if (hasBlePermissions() && bluetoothAdapter?.isEnabled == true) {
                    leScanner?.stopScan(scanCallback)
                }
            } catch (_: Exception) {
            }
            appendLog(BleLogLevel.DEBUG, "SCANNER", "停止扫描 · 共捕获 ${scannedMap.size} 台设备")
        }
        flushDevicesToState()
        _uiState.update {
            it.copy(
                isScanning = false,
                statusNotice = if (scannedMap.isEmpty()) "已停止扫描" else "已停止 · 共捕获 ${scannedMap.size} 台设备"
            )
        }
    }

    fun clearDevices() {
        scannedMap.clear()
        lastAdvNanosMap.clear()
        avgIntervalMsMap.clear()
        _uiState.update {
            it.copy(
                devices = emptyList(),
                selectedScanMac = null,
                statusNotice = if (it.isScanning) "已清空列表，继续扫描中..." else "列表已清空"
            )
        }
    }

    fun selectScannedDevice(macAddress: String) {
        _uiState.update { state ->
            state.copy(selectedScanMac = if (state.selectedScanMac == macAddress) null else macAddress)
        }
    }

    // --- Advertiser & Local GATT Server Controls ---

    fun updateAdvertiserConfig(transform: (BleAdvertiserConfig) -> BleAdvertiserConfig) {
        _uiState.update { it.copy(advertiser = it.advertiser.copy(config = transform(it.advertiser.config))) }
    }

    fun applyAdvertiserPreset(presetIndex: Int) {
        val preset = when (presetIndex) {
            0 -> BleAdvertiserConfig(
                profileName = "Nordic UART 外设",
                connectable = true,
                scannable = true,
                includeDeviceName = true,
                includeTxPower = true,
                serviceUuid = "6E400001-B5A3-F393-E0A9-E50E24DCCA9E",
                manufacturerIdHex = "0059",
                manufacturerDataHex = "01 02 03 04"
            )
            1 -> BleAdvertiserConfig(
                profileName = "电量与设备信息服务",
                connectable = true,
                scannable = true,
                includeDeviceName = true,
                includeTxPower = true,
                serviceUuid = "180F",
                manufacturerIdHex = "",
                manufacturerDataHex = "",
                serviceDataUuid = "180F",
                serviceDataHex = "58"
            )
            else -> BleAdvertiserConfig(
                profileName = "自定义厂商信标 (非连接)",
                connectable = false,
                scannable = true,
                includeDeviceName = false,
                includeTxPower = true,
                serviceUuid = "",
                manufacturerIdHex = "0059",
                manufacturerDataHex = "AA BB CC DD 01 02 03 04"
            )
        }
        _uiState.update { it.copy(advertiser = it.advertiser.copy(config = preset)) }
        appendLog(BleLogLevel.INFO, "ADV", "切换广播预设模板: ${preset.profileName}")
    }

    fun toggleAdvertising() {
        if (_uiState.value.advertiser.isAdvertising) {
            advertiserEngine.stopAdvertising()
        } else {
            if (!hasAdvertisePermission()) {
                _uiState.update {
                    it.copy(advertiser = it.advertiser.copy(statusMessage = "请授予 BLUETOOTH_ADVERTISE 广播权限"))
                }
                return
            }
            advertiserEngine.startAdvertising(_uiState.value.advertiser.config)
        }
    }

    fun toggleLocalGattServer() {
        if (_uiState.value.advertiser.isGattServerRunning) {
            advertiserEngine.stopGattServer()
        } else {
            advertiserEngine.startGattServer()
        }
    }

    fun updateLocalBatteryLevel(percent: Int) {
        advertiserEngine.updateBatteryLevelAndNotify(percent)
    }

    fun sendLocalNusMessage(text: String, asHex: Boolean) {
        val bytes = if (asHex) {
            BleMetadataLookup.parseHexInput(text)
        } else {
            text.toByteArray(Charsets.UTF_8).takeIf { it.isNotEmpty() }
        } ?: return
        advertiserEngine.sendNusNotification(bytes, text)
    }

    // --- Multi-Device GATT Client Sessions ---

    fun selectSessionTab(macAddress: String) {
        _uiState.update { it.copy(activeSessionMac = macAddress, activeTab = BleWorkbenchTab.CONNECTED) }
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(macAddress: String) {
        if (!hasBlePermissions()) return
        val device = rawDeviceCache[macAddress] ?: bluetoothAdapter?.getRemoteDevice(macAddress) ?: return
        val knownName = scannedMap[macAddress]?.displayName
            ?: _uiState.value.sessions[macAddress]?.deviceName
            ?: "N/A"
        val initialRssi = scannedMap[macAddress]?.rssiDbm

        if (_uiState.value.isScanning) {
            stopScan()
        }

        // Clean up any stale GATT handle for this MAC before reconnecting
        closeGattHandle(macAddress)

        val newSession = BleDeviceSession(
            macAddress = macAddress,
            deviceName = knownName,
            status = BleConnectionStatus.CONNECTING,
            statusMessage = "正在建立 BLE GATT 链路...",
            mtu = 23,
            rssiHistory = initialRssi?.let { listOf(it.toFloat()) } ?: emptyList(),
            currentRssiDbm = initialRssi
        )

        _uiState.update { state ->
            val nextOrder = if (macAddress in state.sessionOrder) state.sessionOrder else state.sessionOrder + macAddress
            state.copy(
                activeTab = BleWorkbenchTab.CONNECTED,
                sessions = state.sessions + (macAddress to newSession),
                sessionOrder = nextOrder,
                activeSessionMac = macAddress
            )
        }
        appendLog(BleLogLevel.INFO, macAddress, "发起 GATT 连接 -> $knownName ($macAddress)")

        try {
            val gatt = device.connectGatt(
                appContext,
                false,
                createGattCallback(macAddress),
                BluetoothDevice.TRANSPORT_LE
            )
            if (gatt != null) {
                activeGatts[macAddress] = gatt
            }
        } catch (e: SecurityException) {
            updateSession(macAddress) {
                it.copy(status = BleConnectionStatus.ERROR, statusMessage = "缺少 BLUETOOTH_CONNECT 权限")
            }
            appendLog(BleLogLevel.ERROR, macAddress, "缺少 BLUETOOTH_CONNECT 权限")
        } catch (e: Exception) {
            updateSession(macAddress) {
                it.copy(status = BleConnectionStatus.ERROR, statusMessage = "连接异常: ${e.localizedMessage}")
            }
            appendLog(BleLogLevel.ERROR, macAddress, "连接异常: ${e.localizedMessage}")
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectSession(macAddress: String, removeTab: Boolean = false) {
        closeGattHandle(macAddress)
        appendLog(BleLogLevel.INFO, macAddress, if (removeTab) "断开并关闭会话页签" else "主动断开 GATT 连接")
        _uiState.update { state ->
            if (removeTab) {
                val nextSessions = state.sessions - macAddress
                val nextOrder = state.sessionOrder.filterNot { it == macAddress }
                val nextActive = if (state.activeSessionMac == macAddress) nextOrder.firstOrNull() else state.activeSessionMac
                state.copy(
                    sessions = nextSessions,
                    sessionOrder = nextOrder,
                    activeSessionMac = nextActive
                )
            } else {
                val existing = state.sessions[macAddress] ?: return@update state
                state.copy(
                    sessions = state.sessions + (
                        macAddress to existing.copy(
                            status = BleConnectionStatus.DISCONNECTED,
                            statusMessage = "GATT 连接已断开"
                        )
                        )
                )
            }
        }
    }

    private fun disconnectAllSessions() {
        val macs = activeGatts.keys.toList()
        macs.forEach { closeGattHandle(it) }
        _uiState.update { state ->
            val updated = state.sessions.mapValues { (_, sess) ->
                sess.copy(status = BleConnectionStatus.DISCONNECTED, statusMessage = "连接已释放")
            }
            state.copy(sessions = updated)
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGattHandle(macAddress: String) {
        rssiPollJobs.remove(macAddress)?.cancel()
        mtuFallbackJobs.remove(macAddress)?.cancel()
        activeGatts.remove(macAddress)?.let { gatt ->
            try { gatt.disconnect() } catch (_: Exception) {}
            try { gatt.close() } catch (_: Exception) {}
        }
    }

    // --- nRF Connect Connection Configuration (MTU / PHY / Priority / RSSI / Refresh Cache) ---

    @SuppressLint("MissingPermission")
    fun requestMtu(macAddress: String, targetMtu: Int) {
        val gatt = activeGatts[macAddress] ?: return
        val clamped = targetMtu.coerceIn(23, 517)
        val ok = try {
            gatt.requestMtu(clamped)
        } catch (_: Exception) {
            false
        }
        appendLog(
            if (ok) BleLogLevel.INFO else BleLogLevel.WARNING,
            macAddress,
            if (ok) "请求协商 MTU = $clamped 字节" else "MTU 请求未能下发 ($clamped)"
        )
    }

    @SuppressLint("MissingPermission")
    fun readPhy(macAddress: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            appendLog(BleLogLevel.WARNING, macAddress, "当前系统版本低于 Android 8.0，不支持读取 PHY")
            return
        }
        val gatt = activeGatts[macAddress] ?: return
        try {
            gatt.readPhy()
            appendLog(BleLogLevel.DEBUG, macAddress, "读取当前链路 TX/RX PHY...")
        } catch (e: Exception) {
            appendLog(BleLogLevel.ERROR, macAddress, "读取 PHY 异常: ${e.localizedMessage}")
        }
    }

    @SuppressLint("MissingPermission")
    fun setPreferredPhy(macAddress: String, txPhy: BlePhyChoice, rxPhy: BlePhyChoice) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            appendLog(BleLogLevel.WARNING, macAddress, "当前系统版本不支持设置首选 PHY")
            return
        }
        val gatt = activeGatts[macAddress] ?: return
        val codedOpt = when {
            txPhy == BlePhyChoice.LE_CODED_S8 || rxPhy == BlePhyChoice.LE_CODED_S8 -> BluetoothDevice.PHY_OPTION_S8
            txPhy == BlePhyChoice.LE_CODED_S2 || rxPhy == BlePhyChoice.LE_CODED_S2 -> BluetoothDevice.PHY_OPTION_S2
            else -> BluetoothDevice.PHY_OPTION_NO_PREFERRED
        }
        try {
            gatt.setPreferredPhy(txPhy.mask, rxPhy.mask, codedOpt)
            appendLog(BleLogLevel.INFO, macAddress, "请求切换首选 PHY: TX=${txPhy.label}, RX=${rxPhy.label}")
        } catch (e: Exception) {
            appendLog(BleLogLevel.ERROR, macAddress, "切换 PHY 异常: ${e.localizedMessage}")
        }
    }

    @SuppressLint("MissingPermission")
    fun requestConnectionPriority(macAddress: String, choice: BleConnectionPriorityChoice) {
        val gatt = activeGatts[macAddress] ?: return
        val ok = try {
            gatt.requestConnectionPriority(choice.androidValue)
        } catch (_: Exception) {
            false
        }
        if (ok) {
            updateSession(macAddress) { it.copy(connectionPriority = choice, statusMessage = "连接优先级已设为 ${choice.label}") }
            appendLog(BleLogLevel.INFO, macAddress, "已请求连接优先级: ${choice.label}")
        } else {
            appendLog(BleLogLevel.WARNING, macAddress, "设置连接优先级失败: ${choice.label}")
        }
    }

    @SuppressLint("MissingPermission")
    fun readRemoteRssiOnce(macAddress: String) {
        val gatt = activeGatts[macAddress] ?: return
        try {
            gatt.readRemoteRssi()
            appendLog(BleLogLevel.VERBOSE, macAddress, "手动读取实时 RSSI...")
        } catch (_: Exception) {
        }
    }

    fun toggleRssiAutoPolling(macAddress: String) {
        val current = _uiState.value.sessions[macAddress] ?: return
        val next = !current.isRssiAutoPolling
        updateSession(macAddress) { it.copy(isRssiAutoPolling = next) }
        if (next) {
            activeGatts[macAddress]?.let { startRssiPolling(macAddress, it) }
        } else {
            rssiPollJobs.remove(macAddress)?.cancel()
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshGattCache(macAddress: String) {
        val gatt = activeGatts[macAddress] ?: return
        val refreshed = try {
            val method = gatt.javaClass.getMethod("refresh")
            (method.invoke(gatt) as? Boolean) == true
        } catch (_: Exception) {
            false
        }
        appendLog(
            if (refreshed) BleLogLevel.INFO else BleLogLevel.WARNING,
            macAddress,
            if (refreshed) "已清空本地 GATT 缓存，正在重新发现服务..." else "系统限制隐藏 refresh() 调用，直接重新发现服务..."
        )
        viewModelScope.launch {
            delay(350L)
            discoverServices(macAddress)
        }
    }

    @SuppressLint("MissingPermission")
    fun discoverServices(macAddress: String) {
        val gatt = activeGatts[macAddress] ?: return
        updateSession(macAddress) {
            it.copy(status = BleConnectionStatus.DISCOVERING, statusMessage = "正在重新枚举 GATT 服务...")
        }
        try {
            gatt.discoverServices()
        } catch (e: Exception) {
            appendLog(BleLogLevel.ERROR, macAddress, "discoverServices 异常: ${e.localizedMessage}")
        }
    }

    // --- GATT Characteristic & Descriptor Operations ---

    private fun resolveCharacteristic(
        gatt: BluetoothGatt,
        serviceUuid: UUID,
        serviceInstanceId: Int,
        charUuid: UUID,
        charInstanceId: Int
    ): BluetoothGattCharacteristic? {
        val exactService = gatt.services.firstOrNull {
            it.uuid == serviceUuid && it.instanceId == serviceInstanceId
        } ?: gatt.getService(serviceUuid) ?: return null
        return exactService.characteristics.firstOrNull {
            it.uuid == charUuid && it.instanceId == charInstanceId
        } ?: exactService.getCharacteristic(charUuid)
    }

    @SuppressLint("MissingPermission")
    fun readCharacteristic(macAddress: String, item: BleGattCharacteristicItem) {
        val gatt = activeGatts[macAddress] ?: return
        val characteristic = resolveCharacteristic(
            gatt, item.serviceUuid, item.serviceInstanceId, item.uuid, item.instanceId
        ) ?: return
        try {
            gatt.readCharacteristic(characteristic)
            appendLog(BleLogLevel.DEBUG, macAddress, "READ ${item.shortUuid} (${item.displayName})")
        } catch (e: Exception) {
            appendLog(BleLogLevel.ERROR, macAddress, "读取失败: ${e.localizedMessage}")
        }
    }

    @SuppressLint("MissingPermission")
    fun readDescriptor(macAddress: String, item: BleGattDescriptorItem) {
        val gatt = activeGatts[macAddress] ?: return
        val ch = resolveCharacteristic(
            gatt, item.serviceUuid, item.serviceInstanceId, item.characteristicUuid, item.characteristicInstanceId
        ) ?: return
        val desc = ch.getDescriptor(item.uuid) ?: return
        try {
            gatt.readDescriptor(desc)
            appendLog(BleLogLevel.DEBUG, macAddress, "READ Descriptor ${item.shortUuid}")
        } catch (e: Exception) {
            appendLog(BleLogLevel.ERROR, macAddress, "读取 Descriptor 失败: ${e.localizedMessage}")
        }
    }

    @SuppressLint("MissingPermission")
    fun toggleNotification(macAddress: String, item: BleGattCharacteristicItem) {
        val gatt = activeGatts[macAddress] ?: return
        val characteristic = resolveCharacteristic(
            gatt, item.serviceUuid, item.serviceInstanceId, item.uuid, item.instanceId
        ) ?: return
        val enable = !item.isNotifying

        try {
            gatt.setCharacteristicNotification(characteristic, enable)
            val descriptor = characteristic.getDescriptor(BleMetadataLookup.CCCD_UUID)
            if (descriptor != null) {
                val payload = when {
                    !enable -> BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                    item.isNotifiable -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    else -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(descriptor, payload)
                } else {
                    @Suppress("DEPRECATION")
                    descriptor.value = payload
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(descriptor)
                }
            }
            updateCharacteristicInSession(macAddress, item.serviceUuid, item.serviceInstanceId, item.uuid, item.instanceId) {
                it.copy(isNotifying = enable)
            }
            appendLog(
                BleLogLevel.INFO,
                macAddress,
                "${if (enable) "开启" else "关闭"} ${if (item.isNotifiable) "Notify" else "Indicate"}: ${item.shortUuid}"
            )
        } catch (e: Exception) {
            appendLog(BleLogLevel.ERROR, macAddress, "Notify 切换异常: ${e.localizedMessage}")
        }
    }

    @SuppressLint("MissingPermission")
    fun writeCharacteristic(
        macAddress: String,
        item: BleGattCharacteristicItem,
        payload: ByteArray,
        writeNoResponse: Boolean = false
    ) {
        val gatt = activeGatts[macAddress] ?: return
        val characteristic = resolveCharacteristic(
            gatt, item.serviceUuid, item.serviceInstanceId, item.uuid, item.instanceId
        ) ?: return
        val writeType = if (writeNoResponse || (item.isWriteNoResponse && !item.isWritable)) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(characteristic, payload, writeType)
            } else {
                @Suppress("DEPRECATION")
                characteristic.writeType = writeType
                @Suppress("DEPRECATION")
                characteristic.value = payload
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(characteristic)
            }
            val hex = BleMetadataLookup.bytesToHex(payload)
            val decoded = BleMetadataLookup.decodeCharacteristicValue(item.uuid, payload)
            updateCharacteristicInSession(macAddress, item.serviceUuid, item.serviceInstanceId, item.uuid, item.instanceId) {
                it.copy(
                    lastHexValue = "TX: $hex",
                    lastDecodedValue = decoded,
                    lastUpdatedMs = System.currentTimeMillis()
                )
            }
            val modeTag = if (writeType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) "CMD" else "REQ"
            appendLog(BleLogLevel.APPLICATION, macAddress, "TX Write($modeTag) ${item.shortUuid}: $decoded [$hex]")
        } catch (e: Exception) {
            appendLog(BleLogLevel.ERROR, macAddress, "写入失败: ${e.localizedMessage}")
        }
    }

    // --- Logs & Local Device Info ---

    fun setMinLogLevel(level: BleLogLevel) {
        _uiState.update { it.copy(minLogLevel = level) }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    fun formatLogsForExport(deviceFilterMac: String? = null): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val filtered = _uiState.value.logs.filter { entry ->
            entry.level.priority >= _uiState.value.minLogLevel.priority &&
                (deviceFilterMac == null || entry.deviceTag == deviceFilterMac || entry.deviceTag == "SYSTEM")
        }
        return filtered.joinToString("\n") { e ->
            "${fmt.format(Date(e.timestampMs))} [${e.level.shortTag}] [${e.deviceTag}] ${e.message}"
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshLocalDeviceInfo() {
        val adapter = bluetoothAdapter
        val isBle = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) && adapter != null
        val name = try {
            if (hasBlePermissions()) adapter?.name else null
        } catch (_: Exception) {
            null
        } ?: Build.MODEL
        val bonded = try {
            if (hasBlePermissions()) adapter?.bondedDevices?.size ?: 0 else 0
        } catch (_: Exception) {
            0
        }
        val info = BleLocalDeviceInfo(
            adapterName = name,
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            isBluetoothEnabled = adapter?.isEnabled == true,
            isBleSupported = isBle,
            isPeripheralModeSupported = adapter?.bluetoothLeAdvertiser != null,
            isMultipleAdvSupported = adapter?.isMultipleAdvertisementSupported == true,
            isOffloadedFilteringSupported = adapter?.isOffloadedFilteringSupported == true,
            isOffloadedBatchingSupported = adapter?.isOffloadedScanBatchingSupported == true,
            isLe2MPhySupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adapter?.isLe2MPhySupported == true,
            isLeCodedPhySupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adapter?.isLeCodedPhySupported == true,
            isLeExtendedAdvSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adapter?.isLeExtendedAdvertisingSupported == true,
            isLePeriodicAdvSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adapter?.isLePeriodicAdvertisingSupported == true,
            leMaximumAdvDataLength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                adapter?.leMaximumAdvertisingDataLength ?: 31
            } else 31,
            bondedDevicesCount = bonded
        )
        _uiState.update { it.copy(localDeviceInfo = info) }
    }

    private fun appendLog(level: BleLogLevel, deviceTag: String, message: String) {
        val entry = BleLogEntry(
            id = logIdGen.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            deviceTag = deviceTag,
            message = message
        )
        _uiState.update { state ->
            val next = (state.logs + entry).takeLast(MAX_LOG_ENTRIES)
            state.copy(logs = next)
        }
    }

    // --- Per-Device GATT Callback ---

    private fun createGattCallback(macAddress: String) = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (activeGatts[macAddress] != gatt) {
                try { gatt.close() } catch (_: Exception) {}
                return
            }
            if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                rssiPollJobs.remove(macAddress)?.cancel()
                mtuFallbackJobs.remove(macAddress)?.cancel()
                try { gatt.close() } catch (_: Exception) {}
                activeGatts.remove(macAddress)
                updateSession(macAddress) {
                    it.copy(status = BleConnectionStatus.ERROR, statusMessage = "链路中断 (GATT status=$status)")
                }
                appendLog(BleLogLevel.ERROR, macAddress, "GATT 连接中断 (status=$status)")
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    updateSession(macAddress) {
                        it.copy(
                            status = BleConnectionStatus.DISCOVERING,
                            statusMessage = "已连接，正在协商 MTU 并发现服务...",
                            connectedAtMs = System.currentTimeMillis()
                        )
                    }
                    appendLog(BleLogLevel.INFO, macAddress, "链路建立成功 (STATE_CONNECTED)")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        try { gatt.readPhy() } catch (_: Exception) {}
                    }
                    val mtuRequested = try { gatt.requestMtu(247) } catch (_: Exception) { false }
                    if (!mtuRequested) {
                        try { gatt.discoverServices() } catch (_: Exception) {}
                    } else {
                        mtuFallbackJobs.remove(macAddress)?.cancel()
                        mtuFallbackJobs[macAddress] = viewModelScope.launch {
                            delay(MTU_FALLBACK_TIMEOUT_MS)
                            if (activeGatts[macAddress] == gatt &&
                                _uiState.value.sessions[macAddress]?.status == BleConnectionStatus.DISCOVERING
                            ) {
                                try { gatt.discoverServices() } catch (_: Exception) {}
                            }
                        }
                    }
                    if (_uiState.value.sessions[macAddress]?.isRssiAutoPolling != false) {
                        startRssiPolling(macAddress, gatt)
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    rssiPollJobs.remove(macAddress)?.cancel()
                    mtuFallbackJobs.remove(macAddress)?.cancel()
                    try { gatt.close() } catch (_: Exception) {}
                    activeGatts.remove(macAddress)
                    updateSession(macAddress) {
                        it.copy(status = BleConnectionStatus.DISCONNECTED, statusMessage = "设备已断开")
                    }
                    appendLog(BleLogLevel.INFO, macAddress, "连接已断开 (STATE_DISCONNECTED)")
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (activeGatts[macAddress] != gatt) return
            mtuFallbackJobs.remove(macAddress)?.cancel()
            if (status == BluetoothGatt.GATT_SUCCESS) {
                updateSession(macAddress) { it.copy(mtu = mtu, statusMessage = "MTU 已更新为 $mtu 字节") }
                appendLog(BleLogLevel.INFO, macAddress, "MTU 协商成功: $mtu bytes")
            } else {
                appendLog(BleLogLevel.WARNING, macAddress, "MTU 协商失败 (status=$status, mtu=$mtu)")
            }
            if (_uiState.value.sessions[macAddress]?.services.isNullOrEmpty()) {
                try { gatt.discoverServices() } catch (_: Exception) {}
            }
        }

        override fun onPhyRead(gatt: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            if (activeGatts[macAddress] != gatt) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val tx = BleMetadataLookup.phyIntToLabel(txPhy)
                val rx = BleMetadataLookup.phyIntToLabel(rxPhy)
                updateSession(macAddress) { it.copy(txPhyLabel = tx, rxPhyLabel = rx) }
                appendLog(BleLogLevel.INFO, macAddress, "当前链路 PHY: TX=$tx, RX=$rx")
            }
        }

        override fun onPhyUpdate(gatt: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            if (activeGatts[macAddress] != gatt) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val tx = BleMetadataLookup.phyIntToLabel(txPhy)
                val rx = BleMetadataLookup.phyIntToLabel(rxPhy)
                updateSession(macAddress) {
                    it.copy(txPhyLabel = tx, rxPhyLabel = rx, statusMessage = "PHY 已切换: $tx / $rx")
                }
                appendLog(BleLogLevel.INFO, macAddress, "PHY 切换完成: TX=$tx, RX=$rx")
            } else {
                appendLog(BleLogLevel.WARNING, macAddress, "PHY 切换被对端拒绝或不支持 (status=$status)")
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (activeGatts[macAddress] != gatt) return
            mtuFallbackJobs.remove(macAddress)?.cancel()
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val mappedServices = gatt.services.map { svc ->
                    BleGattServiceItem(
                        uuid = svc.uuid,
                        instanceId = svc.instanceId,
                        shortUuid = BleMetadataLookup.formatUuidShort(svc.uuid),
                        displayName = BleMetadataLookup.serviceName(svc.uuid),
                        isPrimary = svc.type == android.bluetooth.BluetoothGattService.SERVICE_TYPE_PRIMARY,
                        characteristics = svc.characteristics.map { ch ->
                            BleMetadataLookup.buildCharacteristicItem(svc.uuid, svc.instanceId, ch)
                        }
                    )
                }
                updateSession(macAddress) {
                    it.copy(
                        status = BleConnectionStatus.CONNECTED,
                        statusMessage = "已发现 ${mappedServices.size} 项服务",
                        services = mappedServices
                    )
                }
                appendLog(BleLogLevel.INFO, macAddress, "GATT 服务发现完成: 共 ${mappedServices.size} 项服务")
            } else {
                updateSession(macAddress) {
                    it.copy(status = BleConnectionStatus.ERROR, statusMessage = "服务发现失败 ($status)")
                }
                appendLog(BleLogLevel.ERROR, macAddress, "服务发现失败 (status=$status)")
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (activeGatts[macAddress] != gatt) return
            val shortId = BleMetadataLookup.formatUuidShort(characteristic.uuid)
            val ok = status == BluetoothGatt.GATT_SUCCESS
            updateSession(macAddress) {
                it.copy(statusMessage = if (ok) "已写入 $shortId" else "写入 $shortId 失败 ($status)")
            }
            appendLog(
                if (ok) BleLogLevel.DEBUG else BleLogLevel.ERROR,
                macAddress,
                if (ok) "onCharacteristicWrite 成功: $shortId" else "onCharacteristicWrite 失败: $shortId (status=$status)"
            )
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (activeGatts[macAddress] != gatt) return
            val ch = descriptor.characteristic ?: return
            val svc = ch.service ?: return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                updateCharacteristicInSession(macAddress, svc.uuid, svc.instanceId, ch.uuid, ch.instanceId) {
                    it.copy(isNotifying = false)
                }
                appendLog(BleLogLevel.ERROR, macAddress, "Descriptor 写入失败 (status=$status)")
            } else {
                appendLog(BleLogLevel.DEBUG, macAddress, "Descriptor ${BleMetadataLookup.formatUuidShort(descriptor.uuid)} 写入成功")
            }
        }

        override fun onDescriptorRead(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
            value: ByteArray
        ) {
            if (activeGatts[macAddress] != gatt || status != BluetoothGatt.GATT_SUCCESS) return
            handleDescriptorPayload(macAddress, descriptor, value)
        }

        @Deprecated("Deprecated in API 33")
        override fun onDescriptorRead(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            if (activeGatts[macAddress] != gatt || status != BluetoothGatt.GATT_SUCCESS) return
            @Suppress("DEPRECATION")
            val bytes = descriptor.value ?: return
            handleDescriptorPayload(macAddress, descriptor, bytes)
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            if (activeGatts[macAddress] != gatt || status != BluetoothGatt.GATT_SUCCESS) return
            handleCharacteristicPayload(macAddress, characteristic, value, isNotify = false)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            if (activeGatts[macAddress] != gatt || status != BluetoothGatt.GATT_SUCCESS) return
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleCharacteristicPayload(macAddress, characteristic, bytes, isNotify = false)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (activeGatts[macAddress] != gatt) return
            handleCharacteristicPayload(macAddress, characteristic, value, isNotify = true)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            if (activeGatts[macAddress] != gatt) return
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleCharacteristicPayload(macAddress, characteristic, bytes, isNotify = true)
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (activeGatts[macAddress] != gatt || status != BluetoothGatt.GATT_SUCCESS) return
            updateSession(macAddress) { sess ->
                val nextHistory = (sess.rssiHistory + rssi.toFloat()).takeLast(MAX_RSSI_SAMPLES)
                sess.copy(currentRssiDbm = rssi, rssiHistory = nextHistory)
            }
        }
    }

    private fun handleDescriptorPayload(macAddress: String, descriptor: BluetoothGattDescriptor, value: ByteArray) {
        val ch = descriptor.characteristic ?: return
        val svc = ch.service ?: return
        val hex = BleMetadataLookup.bytesToHex(value)
        val decoded = BleMetadataLookup.decodeCharacteristicValue(descriptor.uuid, value)
        updateCharacteristicInSession(macAddress, svc.uuid, svc.instanceId, ch.uuid, ch.instanceId) { c ->
            c.copy(
                descriptors = c.descriptors.map { d ->
                    if (d.uuid == descriptor.uuid) d.copy(lastHexValue = hex, lastDecodedValue = decoded) else d
                }
            )
        }
        appendLog(BleLogLevel.APPLICATION, macAddress, "RX Descriptor ${BleMetadataLookup.formatUuidShort(descriptor.uuid)}: $decoded [$hex]")
    }

    private fun handleCharacteristicPayload(
        macAddress: String,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        isNotify: Boolean
    ) {
        val service = characteristic.service ?: return
        val hex = BleMetadataLookup.bytesToHex(value)
        val decoded = BleMetadataLookup.decodeCharacteristicValue(characteristic.uuid, value)
        val now = System.currentTimeMillis()
        updateCharacteristicInSession(macAddress, service.uuid, service.instanceId, characteristic.uuid, characteristic.instanceId) {
            it.copy(lastHexValue = hex, lastDecodedValue = decoded, lastUpdatedMs = now)
        }
        val tag = if (isNotify) "NOTIFY" else "READ"
        appendLog(
            BleLogLevel.APPLICATION,
            macAddress,
            "RX $tag ${BleMetadataLookup.formatUuidShort(characteristic.uuid)}: $decoded [$hex]"
        )

        val session = _uiState.value.sessions[macAddress]
        BleHygrometerParser.parseGattCharacteristic(
            macAddress = macAddress,
            deviceName = session?.deviceName ?: "BLE",
            rssi = session?.currentRssiDbm ?: -65,
            characteristicUuid = characteristic.uuid,
            value = value
        )?.let { reading ->
            BleHygrometerRepository.publishReading(reading)
        }
    }

    private fun updateSession(macAddress: String, transform: (BleDeviceSession) -> BleDeviceSession) {
        _uiState.update { state ->
            val current = state.sessions[macAddress] ?: return@update state
            state.copy(sessions = state.sessions + (macAddress to transform(current)))
        }
    }

    private fun updateCharacteristicInSession(
        macAddress: String,
        serviceUuid: UUID,
        serviceInstanceId: Int,
        charUuid: UUID,
        charInstanceId: Int,
        transform: (BleGattCharacteristicItem) -> BleGattCharacteristicItem
    ) {
        updateSession(macAddress) { sess ->
            sess.copy(
                services = sess.services.map { svc ->
                    if (svc.uuid != serviceUuid || svc.instanceId != serviceInstanceId) svc
                    else svc.copy(
                        characteristics = svc.characteristics.map { ch ->
                            if (ch.uuid == charUuid && ch.instanceId == charInstanceId) transform(ch) else ch
                        }
                    )
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun startRssiPolling(macAddress: String, gatt: BluetoothGatt) {
        rssiPollJobs.remove(macAddress)?.cancel()
        rssiPollJobs[macAddress] = viewModelScope.launch {
            while (isActive && activeGatts[macAddress] == gatt) {
                try { gatt.readRemoteRssi() } catch (_: Exception) {}
                delay(RSSI_POLL_MS)
            }
        }
    }

    // --- Scan Result Processing ---

    @SuppressLint("MissingPermission")
    private fun processScanResult(result: ScanResult) {
        val device = result.device ?: return
        val mac = device.address ?: return
        rawDeviceCache[mac] = device

        val record = result.scanRecord
        val recordName = record?.deviceName?.takeIf { it.isNotBlank() }
        val deviceName = try {
            device.name?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        }
        val existing = scannedMap[mac]
        val resolvedName = recordName ?: deviceName ?: existing?.name

        val nowNanos = result.timestampNanos.takeIf { it > 0L } ?: SystemClock.elapsedRealtimeNanos()
        val prevNanos = lastAdvNanosMap.put(mac, nowNanos)
        val intervalMs: Int? = if (prevNanos != null && nowNanos > prevNanos) {
            val deltaMs = (nowNanos - prevNanos) / 1_000_000.0
            if (deltaMs in 15.0..15_000.0) {
                val prevAvg = avgIntervalMsMap[mac]
                val nextAvg = if (prevAvg == null) deltaMs else (prevAvg * 0.7 + deltaMs * 0.3)
                avgIntervalMsMap[mac] = nextAvg
                nextAvg.toInt()
            } else {
                avgIntervalMsMap[mac]?.toInt()
            }
        } else {
            avgIntervalMsMap[mac]?.toInt()
        }

        val manufEntries = mutableListOf<BleManufacturerEntry>()
        val companyIds = mutableListOf<Int>()
        record?.manufacturerSpecificData?.let { sparse ->
            for (i in 0 until sparse.size()) {
                val companyId = sparse.keyAt(i)
                val payload = sparse.valueAt(i)
                companyIds.add(companyId)
                manufEntries.add(
                    BleManufacturerEntry(
                        companyId = companyId,
                        companyName = BleMetadataLookup.companyName(companyId) ?: "Unknown",
                        hexPayload = BleMetadataLookup.bytesToHex(payload)
                    )
                )
            }
        }

        val serviceUuids = record?.serviceUuids?.map { parcelUuid ->
            val short = BleMetadataLookup.formatUuidShort(parcelUuid.uuid)
            val svcName = BleMetadataLookup.serviceName(parcelUuid.uuid)
            if (svcName != "Custom Service") "$short ($svcName)" else short
        }.orEmpty()

        val serviceDataEntries = record?.serviceData?.entries?.map { (parcelUuid, bytes) ->
            BleServiceDataEntry(
                uuidShort = BleMetadataLookup.formatUuidShort(parcelUuid.uuid),
                hexPayload = BleMetadataLookup.bytesToHex(bytes)
            )
        }.orEmpty()

        val txPower = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && result.txPower != ScanResult.TX_POWER_NOT_PRESENT ->
                result.txPower
            record != null && record.txPowerLevel != Int.MIN_VALUE -> record.txPowerLevel
            else -> null
        }

        val isConnectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.isConnectable else true
        val isLegacy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.isLegacy else true
        val primaryPhy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            BleMetadataLookup.phyIntToLabel(result.primaryPhy)
        } else "LE 1M"
        val secondaryPhy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            result.secondaryPhy != ScanResult.PHY_UNUSED
        ) {
            BleMetadataLookup.phyIntToLabel(result.secondaryPhy)
        } else null

        val bondLabel = try {
            BleMetadataLookup.bondStateToLabel(device.bondState)
        } catch (_: Exception) {
            "未配对"
        }

        val trimmedRaw = trimTrailingZeros(record?.bytes)
        val rawHex = BleMetadataLookup.bytesToHex(trimmedRaw)
        val adStructures = BleMetadataLookup.parseAdStructures(trimmedRaw)

        val parsedHygro = BleHygrometerParser.parseScanRecord(
            macAddress = mac,
            deviceName = resolvedName,
            rssi = result.rssi,
            scanRecord = record
        )
        if (parsedHygro != null) {
            BleHygrometerRepository.publishReading(parsedHygro)
        }
        val mergedHygro = BleHygrometerRepository.readingsByMac.value[mac] ?: parsedHygro ?: existing?.hygrometerReading

        val vendor = manufEntries.firstOrNull()?.companyName?.takeIf { it != "Unknown" }
            ?: if (mergedHygro?.protocol?.contains("MiBeacon") == true) "Xiaomi" else existing?.vendorName

        val category = BleMetadataLookup.inferCategory(
            name = resolvedName,
            companyIdsPresent = companyIds,
            serviceUuids = serviceUuids,
            hasHygrometer = mergedHygro != null
        )

        scannedMap[mac] = BleScannedDevice(
            macAddress = mac,
            name = resolvedName,
            rssiDbm = result.rssi.coerceIn(-120, 0),
            advIntervalMs = intervalMs,
            txPowerDbm = txPower,
            isConnectable = isConnectable,
            isLegacy = isLegacy,
            primaryPhyLabel = primaryPhy,
            secondaryPhyLabel = secondaryPhy,
            bondStateLabel = bondLabel,
            vendorName = vendor,
            category = category,
            rawAdvHex = rawHex,
            adStructures = adStructures,
            manufacturerData = manufEntries,
            serviceUuids = serviceUuids,
            serviceData = serviceDataEntries,
            hygrometerReading = mergedHygro,
            lastSeenMs = System.currentTimeMillis()
        )
    }

    private fun trimTrailingZeros(bytes: ByteArray?): ByteArray {
        if (bytes == null || bytes.isEmpty()) return ByteArray(0)
        var lastNonZero = bytes.size - 1
        while (lastNonZero >= 0 && bytes[lastNonZero].toInt() == 0) {
            lastNonZero--
        }
        return if (lastNonZero < 0) ByteArray(0) else bytes.copyOf(lastNonZero + 1)
    }

    private fun startFlushLoop() {
        scanFlushJob?.cancel()
        scanFlushJob = viewModelScope.launch {
            while (isActive) {
                delay(UI_FLUSH_MS)
                flushDevicesToState()
            }
        }
    }

    private fun flushDevicesToState() {
        val sorted = scannedMap.values.sortedWith(
            compareByDescending<BleScannedDevice> { it.hygrometerReading != null }
                .thenByDescending { it.rssiDbm }
        )
        _uiState.update { state ->
            state.copy(
                devices = sorted,
                statusNotice = if (state.isScanning) {
                    "低功耗蓝牙扫描中 · 已发现 ${sorted.size} 台设备"
                } else {
                    state.statusNotice
                }
            )
        }
    }

    override fun onCleared() {
        releaseAllResources()
        super.onCleared()
    }
}
