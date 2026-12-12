package com.example.ui.tools.wifi

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.net.Inet4Address
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class WifiUiState(
    val selectedBand: WifiBand = WifiBand.BAND_24,
    val allAccessPoints: List<WifiAccessPoint> = emptyList(),
    val connectedWifi: ConnectedWifiSummary? = null,
    val selectedBssid: String? = null,
    val isWifiHardwareAvailable: Boolean = true,
    val isWifiEnabled: Boolean = true,
    val isAutoScanActive: Boolean = true,
    val isScanning: Boolean = false,
    val isThrottled: Boolean = false,
    val statusNotice: String = "就绪",
    val lastUpdatedEpochMs: Long? = null
) {
    val visibleAccessPoints: List<WifiAccessPoint>
        get() = allAccessPoints
            .filter { it.band == selectedBand }
            .sortedByDescending { it.rssiDbm }

    val recommendation: ChannelRecommendation
        get() = WifiAnalyzerUtils.recommendBestChannels(selectedBand, visibleAccessPoints)

    val count24Ghz: Int get() = allAccessPoints.count { it.band == WifiBand.BAND_24 }
    val count5Ghz: Int get() = allAccessPoints.count { it.band == WifiBand.BAND_5 }
    val count6Ghz: Int get() = allAccessPoints.count { it.band == WifiBand.BAND_6 }
}

class WifiViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _uiState = MutableStateFlow(
        WifiUiState(
            isWifiHardwareAvailable = wifiManager != null &&
                appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI),
            isWifiEnabled = safeIsWifiEnabled()
        )
    )
    val uiState: StateFlow<WifiUiState> = _uiState.asStateFlow()

    private var isReceiverRegistered = false
    private var autoScanJob: Job? = null

    companion object {
        private const val AUTO_SCAN_INTERVAL_MS = 15_000L
        private const val THROTTLE_NOTICE =
            "触发系统扫描限频（每 2 分钟限 4 次），当前展示缓存热点；可在系统「开发者选项」中关闭「WLAN 扫描限制」"
    }

    private val scanResultsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
            val updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, true)
            loadScanResults(fromFreshScan = updated, fromBroadcast = true)
        }
    }

    private val wifiStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != WifiManager.WIFI_STATE_CHANGED_ACTION) return
            val enabled = safeIsWifiEnabled()
            _uiState.update {
                it.copy(
                    isWifiEnabled = enabled,
                    connectedWifi = if (enabled) readConnectedWifiSummary() else null
                )
            }
            if (enabled && _uiState.value.isAutoScanActive) {
                triggerManualScan()
            }
        }
    }

    fun startScanning() {
        if (!hasLocationPermission()) return
        val enabled = safeIsWifiEnabled()
        _uiState.update {
            it.copy(
                isWifiEnabled = enabled,
                connectedWifi = if (enabled) readConnectedWifiSummary() else null
            )
        }

        val wasRegistered = isReceiverRegistered
        if (!isReceiverRegistered) {
            val scanFilter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            val stateFilter = IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION)
            ContextCompat.registerReceiver(
                appContext,
                scanResultsReceiver,
                scanFilter,
                ContextCompat.RECEIVER_EXPORTED
            )
            ContextCompat.registerReceiver(
                appContext,
                wifiStateReceiver,
                stateFilter,
                ContextCompat.RECEIVER_EXPORTED
            )
            isReceiverRegistered = true
        }

        loadScanResults(fromFreshScan = false, fromBroadcast = false)

        if (_uiState.value.isAutoScanActive && (!wasRegistered || autoScanJob?.isActive != true)) {
            startAutoScanLoop()
        }
    }

    fun stopScanning() {
        autoScanJob?.cancel()
        autoScanJob = null
        if (isReceiverRegistered) {
            try {
                appContext.unregisterReceiver(scanResultsReceiver)
            } catch (_: IllegalArgumentException) {
            }
            try {
                appContext.unregisterReceiver(wifiStateReceiver)
            } catch (_: IllegalArgumentException) {
            }
            isReceiverRegistered = false
        }
        _uiState.update { it.copy(isScanning = false) }
    }

    fun toggleAutoScan() {
        val next = !_uiState.value.isAutoScanActive
        _uiState.update {
            it.copy(
                isAutoScanActive = next,
                statusNotice = if (next) "自动周期扫描已开启" else "已暂停自动扫描，可点击右上角手动刷新"
            )
        }
        if (next) {
            startAutoScanLoop()
        } else {
            autoScanJob?.cancel()
            autoScanJob = null
            _uiState.update { it.copy(isScanning = false) }
        }
    }

    fun selectBand(band: WifiBand) {
        _uiState.update { it.copy(selectedBand = band, selectedBssid = null) }
    }

    fun toggleSelectedAp(bssid: String) {
        _uiState.update { state ->
            state.copy(selectedBssid = if (state.selectedBssid == bssid) null else bssid)
        }
    }

    fun triggerManualScan() {
        if (!hasLocationPermission()) return
        val manager = wifiManager ?: return
        val enabled = safeIsWifiEnabled()
        _uiState.update {
            it.copy(
                isWifiEnabled = enabled,
                connectedWifi = if (enabled) readConnectedWifiSummary() else null
            )
        }
        if (!enabled) {
            _uiState.update { it.copy(isScanning = false, statusNotice = "WLAN 已关闭，请先开启无线网络") }
            return
        }

        _uiState.update { it.copy(isScanning = true) }
        val started = try {
            @Suppress("DEPRECATION")
            manager.startScan()
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }

        if (!started) {
            loadScanResults(fromFreshScan = false, fromBroadcast = false)
            _uiState.update {
                it.copy(
                    isScanning = false,
                    isThrottled = true,
                    statusNotice = THROTTLE_NOTICE
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isThrottled = false,
                    statusNotice = "正在扫描周边无线信道..."
                )
            }
        }
    }

    private fun startAutoScanLoop() {
        autoScanJob?.cancel()
        autoScanJob = viewModelScope.launch {
            while (isActive && _uiState.value.isAutoScanActive) {
                triggerManualScan()
                delay(AUTO_SCAN_INTERVAL_MS)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun loadScanResults(fromFreshScan: Boolean, fromBroadcast: Boolean = false) {
        if (!hasLocationPermission()) return
        val manager = wifiManager ?: return
        val rawList = try {
            manager.scanResults.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val mapped = rawList
            .mapNotNull { WifiAnalyzerUtils.mapScanResult(it) }
            .distinctBy { "${it.bssid}_${it.frequencyMhz}" }
            .sortedByDescending { it.rssiDbm }

        val connected = readConnectedWifiSummary()
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            val broadcastThrottled = fromBroadcast && !fromFreshScan
            val nextThrottled = when {
                fromFreshScan -> false
                broadcastThrottled -> true
                else -> state.isThrottled
            }
            val notice = when {
                nextThrottled -> THROTTLE_NOTICE
                fromFreshScan -> "扫描完成 · 共发现 ${mapped.size} 个热点"
                else -> "已读取 ${mapped.size} 个缓存热点"
            }
            state.copy(
                allAccessPoints = mapped,
                connectedWifi = connected,
                isScanning = false,
                isThrottled = nextThrottled,
                statusNotice = notice,
                lastUpdatedEpochMs = if (mapped.isNotEmpty() || fromFreshScan) now else state.lastUpdatedEpochMs
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun readConnectedWifiSummary(): ConnectedWifiSummary? {
        if (!hasLocationPermission()) return null
        val cm = connectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null
        if (caps != null && !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return null
        }

        val info: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (caps?.transportInfo as? WifiInfo) ?: try {
                @Suppress("DEPRECATION")
                wifiManager?.connectionInfo
            } catch (_: Exception) {
                null
            }
        } else {
            try {
                @Suppress("DEPRECATION")
                wifiManager?.connectionInfo
            } catch (_: Exception) {
                null
            }
        }

        if (info == null || info.networkId == -1 && info.rssi <= -127) return null
        val bssid = info.bssid?.uppercase(Locale.US)?.takeIf { it != "02:00:00:00:00:00" } ?: return null
        val rawSsid = info.ssid.orEmpty().trim('"').trim()
        val ssid = if (rawSsid.isBlank() || rawSsid == "<unknown ssid>") "<隐藏 SSID>" else rawSsid
        val freq = info.frequency
        val band = WifiAnalyzerUtils.classifyBand(freq)
        val ch = WifiAnalyzerUtils.frequencyToChannel(freq)
        val std = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WifiAnalyzerUtils.mapWifiStandardCode(info.wifiStandard, band)
        } else {
            WifiProtocolStandard.UNKNOWN
        }
        val vendor = WifiOuiLookup.resolve(bssid).manufacturer

        val ip = activeNetwork?.let { net ->
            cm.getLinkProperties(net)?.linkAddresses
                ?.mapNotNull { it.address as? Inet4Address }
                ?.firstOrNull()
                ?.hostAddress
        } ?: run {
            @Suppress("DEPRECATION")
            val ipInt = info.ipAddress
            if (ipInt != 0) {
                String.format(
                    Locale.US,
                    "%d.%d.%d.%d",
                    ipInt and 0xFF,
                    (ipInt shr 8) and 0xFF,
                    (ipInt shr 16) and 0xFF,
                    (ipInt shr 24) and 0xFF
                )
            } else {
                null
            }
        }

        return ConnectedWifiSummary(
            ssid = ssid,
            bssid = bssid,
            manufacturer = vendor,
            standard = std,
            band = band,
            frequencyMhz = freq,
            channel = ch,
            linkSpeedMbps = info.linkSpeed,
            rssiDbm = info.rssi.coerceIn(-100, -20),
            ipAddress = ip
        )
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun safeIsWifiEnabled(): Boolean {
        return try {
            wifiManager?.isWifiEnabled ?: false
        } catch (_: Exception) {
            false
        }
    }

    override fun onCleared() {
        stopScanning()
        super.onCleared()
    }
}
