package com.example.ui.tools.temperature

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import com.example.data.network.OpenMeteoRepository
import com.example.data.network.OutdoorWeatherSnapshot
import com.example.data.wireless.BleHygrometerParser
import com.example.data.wireless.BleHygrometerReading
import com.example.data.wireless.BleHygrometerRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class ThermalStateLevel {
    COLD,
    NORMAL,
    WARM,
    OVERHEAT
}

sealed interface OutdoorWeatherState {
    data object Idle : OutdoorWeatherState
    data object Loading : OutdoorWeatherState
    data class Success(val snapshot: OutdoorWeatherSnapshot) : OutdoorWeatherState
    data class Error(val message: String) : OutdoorWeatherState
}

sealed interface BleHygrometerScanState {
    data object Idle : BleHygrometerScanState
    data object Scanning : BleHygrometerScanState
    data class Notice(val message: String) : BleHygrometerScanState
}

data class TemperatureUiState(
    val hasAmbientSensor: Boolean = false,
    val ambientTempCelsius: Float? = null,
    val batteryTempCelsius: Float? = null,
    val batteryLevelPercent: Int? = null,
    val batteryVoltageMv: Int? = null,
    val thermalStatusLabel: String = "检测中",
    val thermalLevel: ThermalStateLevel = ThermalStateLevel.NORMAL,
    val batteryHistory: List<Float> = emptyList(),
    val outdoorWeatherState: OutdoorWeatherState = OutdoorWeatherState.Idle,
    val bleHygrometer: BleHygrometerReading? = BleHygrometerRepository.latestReading.value,
    val bleHygrometerScanState: BleHygrometerScanState = BleHygrometerScanState.Idle,
    val isListening: Boolean = false
)

class TemperatureViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val appContext = application.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val ambientSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE)

    private val _uiState = MutableStateFlow(
        TemperatureUiState(hasAmbientSensor = ambientSensor != null)
    )
    val uiState: StateFlow<TemperatureUiState> = _uiState.asStateFlow()

    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private var bleScanner: BluetoothLeScanner? = null
    private var isBleQuickScanning = false
    private var bleScanTimeoutJob: Job? = null

    private var isSensorRegistered = false
    private var isReceiverRegistered = false
    private var trendTickerJob: Job? = null
    private var weatherFetchJob: Job? = null

    init {
        viewModelScope.launch {
            BleHygrometerRepository.latestReading.collect { reading ->
                _uiState.update { it.copy(bleHygrometer = reading) }
            }
        }
    }

    companion object {
        private const val MAX_HISTORY_SAMPLES = 60
        private const val TREND_TICK_MS = 2000L
        private const val LOCATION_FETCH_TIMEOUT_MS = 6000L
        private const val BLE_HYGRO_QUICK_SCAN_MS = 10_000L
    }

    private val bleHygroScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val mac = device.address ?: return
            val name = result.scanRecord?.deviceName ?: try { device.name } catch (_: Exception) { null }
            val parsed = BleHygrometerParser.parseScanRecord(
                macAddress = mac,
                deviceName = name,
                rssi = result.rssi,
                scanRecord = result.scanRecord
            )
            if (parsed != null) {
                BleHygrometerRepository.publishReading(parsed)
                if (parsed.temperatureCelsius != null && parsed.humidityPercent != null) {
                    stopBleHygrometerScan(notice = "已同步 ${parsed.protocol} 广播")
                }
            }
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            parseBatteryIntent(intent, appendHistory = true)
        }
    }

    fun startListening() {
        if (!isSensorRegistered && ambientSensor != null) {
            sensorManager?.registerListener(this, ambientSensor, SensorManager.SENSOR_DELAY_UI)
            isSensorRegistered = true
        }

        if (!isReceiverRegistered) {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val stickyIntent = ContextCompat.registerReceiver(
                appContext,
                batteryReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isReceiverRegistered = true
            stickyIntent?.let { parseBatteryIntent(it, appendHistory = true) }
        }

        if (trendTickerJob == null || trendTickerJob?.isActive != true) {
            trendTickerJob = viewModelScope.launch {
                while (isActive) {
                    delay(TREND_TICK_MS)
                    val currentTemp = _uiState.value.batteryTempCelsius
                    if (currentTemp != null) {
                        _uiState.update { state ->
                            state.copy(
                                batteryHistory = (state.batteryHistory + currentTemp).takeLast(MAX_HISTORY_SAMPLES)
                            )
                        }
                    }
                }
            }
        }

        _uiState.update { it.copy(isListening = true) }
    }

    fun stopListening() {
        if (isSensorRegistered) {
            sensorManager?.unregisterListener(this)
            isSensorRegistered = false
        }
        if (isReceiverRegistered) {
            try {
                appContext.unregisterReceiver(batteryReceiver)
            } catch (_: IllegalArgumentException) {
                // Safe cleanup
            }
            isReceiverRegistered = false
        }
        trendTickerJob?.cancel()
        trendTickerJob = null
        weatherFetchJob?.cancel()
        weatherFetchJob = null
        stopBleHygrometerScan(notice = null)
        _uiState.update { it.copy(isListening = false) }
    }

    @SuppressLint("MissingPermission")
    fun triggerQuickBleHygrometerScan() {
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
        if (!hasPerm) {
            _uiState.update {
                it.copy(bleHygrometerScanState = BleHygrometerScanState.Notice("需蓝牙权限"))
            }
            return
        }

        val adapter = bluetoothManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _uiState.update {
                it.copy(bleHygrometerScanState = BleHygrometerScanState.Notice("蓝牙未开启"))
            }
            return
        }
        val scanner = adapter.bluetoothLeScanner ?: run {
            _uiState.update {
                it.copy(bleHygrometerScanState = BleHygrometerScanState.Notice("不支持 BLE"))
            }
            return
        }

        stopBleHygrometerScan(notice = null)
        try {
            bleScanner = scanner
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, bleHygroScanCallback)
            isBleQuickScanning = true
            _uiState.update { it.copy(bleHygrometerScanState = BleHygrometerScanState.Scanning) }

            bleScanTimeoutJob = viewModelScope.launch {
                delay(BLE_HYGRO_QUICK_SCAN_MS)
                val found = _uiState.value.bleHygrometer != null
                stopBleHygrometerScan(
                    notice = if (found) "已更新最新广播" else "未发现温湿度计"
                )
            }
        } catch (_: Exception) {
            isBleQuickScanning = false
            _uiState.update {
                it.copy(bleHygrometerScanState = BleHygrometerScanState.Notice("扫描启动失败"))
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopBleHygrometerScan(notice: String? = null) {
        bleScanTimeoutJob?.cancel()
        bleScanTimeoutJob = null
        if (isBleQuickScanning) {
            try {
                if (bluetoothManager?.adapter?.isEnabled == true) {
                    bleScanner?.stopScan(bleHygroScanCallback)
                }
            } catch (_: Exception) {
            }
            isBleQuickScanning = false
        }
        _uiState.update {
            it.copy(
                bleHygrometerScanState = if (notice != null) {
                    BleHygrometerScanState.Notice(notice)
                } else {
                    BleHygrometerScanState.Idle
                }
            )
        }
    }

    fun onOutdoorLocationPermissionDenied() {
        _uiState.update { it.copy(outdoorWeatherState = OutdoorWeatherState.Error("需定位权限")) }
    }

    fun refreshOutdoorWeather() {
        val hasFine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            _uiState.update { it.copy(outdoorWeatherState = OutdoorWeatherState.Error("需定位权限")) }
            return
        }

        weatherFetchJob?.cancel()
        weatherFetchJob = viewModelScope.launch {
            _uiState.update { it.copy(outdoorWeatherState = OutdoorWeatherState.Loading) }
            val location = resolveCurrentLocationSafely()
            if (location == null) {
                _uiState.update {
                    it.copy(outdoorWeatherState = OutdoorWeatherState.Error("未获取位置"))
                }
                return@launch
            }

            val result = OpenMeteoRepository.fetchOutdoorWeather(
                latitude = location.latitude,
                longitude = location.longitude
            )
            result.fold(
                onSuccess = { snapshot ->
                    _uiState.update {
                        it.copy(outdoorWeatherState = OutdoorWeatherState.Success(snapshot))
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(outdoorWeatherState = OutdoorWeatherState.Error("网络重试"))
                    }
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveCurrentLocationSafely(): Location? {
        val manager = locationManager ?: return null

        // Prefer freshest last known location across available providers first
        val candidateProviders = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        val bestLastKnown = candidateProviders
            .mapNotNull { provider ->
                try {
                    manager.getLastKnownLocation(provider)
                } catch (_: Exception) {
                    null
                }
            }
            .maxByOrNull { it.time }

        val isFreshEnough = bestLastKnown != null &&
            (System.currentTimeMillis() - bestLastKnown.time) < 15 * 60 * 1000L
        if (isFreshEnough) {
            return bestLastKnown
        }

        // Request a single-shot fix with strict timeout
        val activeProvider = when {
            safeIsProviderEnabled(manager, LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            safeIsProviderEnabled(manager, LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> return bestLastKnown
        }

        val fresh = withTimeoutOrNull(LOCATION_FETCH_TIMEOUT_MS) {
            suspendCancellableCoroutine<Location?> { cont ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    try {
                        manager.getCurrentLocation(
                            activeProvider,
                            signal,
                            ContextCompat.getMainExecutor(appContext)
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                } else {
                    val singleListener = object : LocationListener {
                        override fun onLocationChanged(loc: Location) {
                            try {
                                manager.removeUpdates(this)
                            } catch (_: Exception) {
                            }
                            if (cont.isActive) cont.resume(loc)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                    }
                    cont.invokeOnCancellation {
                        try {
                            manager.removeUpdates(singleListener)
                        } catch (_: Exception) {
                        }
                    }
                    try {
                        manager.requestLocationUpdates(
                            activeProvider,
                            0L,
                            0f,
                            singleListener,
                            Looper.getMainLooper()
                        )
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }

        return fresh ?: bestLastKnown
    }

    private fun safeIsProviderEnabled(manager: LocationManager, provider: String): Boolean {
        return try {
            manager.allProviders.contains(provider) && manager.isProviderEnabled(provider)
        } catch (_: Exception) {
            false
        }
    }

    private fun parseBatteryIntent(intent: Intent, appendHistory: Boolean) {
        val rawTempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempC = if (rawTempTenths != Int.MIN_VALUE) rawTempTenths / 10f else null

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else null

        val voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1).takeIf { it > 0 }
        val health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)

        val (statusText, thermalLevel) = evaluateThermalStatus(tempC, health)

        _uiState.update { state ->
            val nextHistory = if (appendHistory && tempC != null) {
                (state.batteryHistory + tempC).takeLast(MAX_HISTORY_SAMPLES)
            } else {
                state.batteryHistory
            }
            state.copy(
                batteryTempCelsius = tempC,
                batteryLevelPercent = percent,
                batteryVoltageMv = voltage,
                thermalStatusLabel = statusText,
                thermalLevel = thermalLevel,
                batteryHistory = nextHistory
            )
        }
    }

    private fun evaluateThermalStatus(tempC: Float?, health: Int): Pair<String, ThermalStateLevel> {
        if (health == BatteryManager.BATTERY_HEALTH_OVERHEAT) {
            return "电池过热警告" to ThermalStateLevel.OVERHEAT
        }
        if (health == BatteryManager.BATTERY_HEALTH_COLD) {
            return "电池温度偏低" to ThermalStateLevel.COLD
        }
        if (tempC == null) return "未读取到温度" to ThermalStateLevel.NORMAL
        return when {
            tempC >= 44.0f -> "高温预警（建议降温）" to ThermalStateLevel.OVERHEAT
            tempC >= 38.0f -> "机身轻微发热" to ThermalStateLevel.WARM
            tempC <= 10.0f -> "温度偏低" to ThermalStateLevel.COLD
            else -> "温度正常" to ThermalStateLevel.NORMAL
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_AMBIENT_TEMPERATURE) return
        val roomTemp = event.values.firstOrNull() ?: return
        _uiState.update { it.copy(ambientTempCelsius = roomTemp) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
