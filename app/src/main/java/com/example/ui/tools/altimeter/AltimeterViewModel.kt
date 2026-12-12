package com.example.ui.tools.altimeter

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.altitude.AltitudeConverter
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.CalibrationPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class AltimeterUiState(
    val hasBarometer: Boolean = false,
    val pressureHpa: Float? = null,
    val seaLevelPressureHpa: Float = CalibrationPreferences.DEFAULT_SEA_LEVEL_PRESSURE_HPA,
    val seaLevelInputText: String = "1013.25",
    val seaLevelInputError: String? = null,
    val altitudeMeters: Float? = null,
    val relativeZeroMeters: Float? = null,
    val altitudeHistory: List<Float> = emptyList(),
    val pressureHistory: List<Float> = emptyList(),
    val hasLocationPermission: Boolean = false,
    val isGpsProviderEnabled: Boolean = true,
    val gpsAltitudeMeters: Double? = null,
    val hasGpsMslCorrection: Boolean = false,
    val isListening: Boolean = false
) {
    val relativeDeltaMeters: Float?
        get() = if (altitudeMeters != null && relativeZeroMeters != null) {
            altitudeMeters - relativeZeroMeters
        } else {
            null
        }
}

class AltimeterViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val appContext = application.applicationContext
    private val preferences = CalibrationPreferences(appContext)
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val pressureSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PRESSURE)

    private val _uiState = MutableStateFlow(
        AltimeterUiState(
            hasBarometer = pressureSensor != null,
            hasLocationPermission = checkLocationPermission(),
            isGpsProviderEnabled = safeIsGpsEnabled()
        )
    )
    val uiState: StateFlow<AltimeterUiState> = _uiState.asStateFlow()

    private var smoothedPressure: Float? = null
    private var isBaroRegistered = false
    private var isGpsRegistered = false
    private var lastSampleTimestampMs = 0L

    companion object {
        private const val PRESSURE_LOW_PASS_ALPHA = 0.25f
        private const val MAX_HISTORY_SAMPLES = 60
        private const val HISTORY_SAMPLE_INTERVAL_MS = 500L
    }

    private val gpsLocationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            processGpsLocation(location)
        }

        override fun onProviderEnabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                _uiState.update { it.copy(isGpsProviderEnabled = true) }
            }
        }

        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                _uiState.update { it.copy(isGpsProviderEnabled = false) }
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    init {
        viewModelScope.launch {
            preferences.seaLevelPressureFlow.collect { savedSeaLevel ->
                _uiState.update { state ->
                    val recalculatedAltitude = state.pressureHpa?.let { p ->
                        SensorManager.getAltitude(savedSeaLevel, p)
                    }
                    state.copy(
                        seaLevelPressureHpa = savedSeaLevel,
                        seaLevelInputText = String.format(Locale.US, "%.2f", savedSeaLevel),
                        seaLevelInputError = null,
                        altitudeMeters = recalculatedAltitude
                    )
                }
            }
        }
    }

    fun startListening() {
        val manager = sensorManager
        if (manager != null && pressureSensor != null && !isBaroRegistered) {
            manager.registerListener(this, pressureSensor, SensorManager.SENSOR_DELAY_UI)
            isBaroRegistered = true
        }
        startGpsReferenceIfPermitted()
        _uiState.update { it.copy(isListening = isBaroRegistered || isGpsRegistered) }
    }

    @SuppressLint("MissingPermission")
    fun startGpsReferenceIfPermitted() {
        val granted = checkLocationPermission()
        val gpsEnabled = safeIsGpsEnabled()
        _uiState.update {
            it.copy(
                hasLocationPermission = granted,
                isGpsProviderEnabled = gpsEnabled
            )
        }
        if (!granted || isGpsRegistered) return
        val locMgr = locationManager ?: return

        try {
            locMgr.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { last ->
                processGpsLocation(last)
            }
            if (locMgr.allProviders.contains(LocationManager.GPS_PROVIDER)) {
                locMgr.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    2000L,
                    0f,
                    gpsLocationListener,
                    Looper.getMainLooper()
                )
                isGpsRegistered = true
            }
        } catch (_: SecurityException) {
            isGpsRegistered = false
        } catch (_: Exception) {
            isGpsRegistered = false
        }
    }

    fun stopListening() {
        if (isBaroRegistered) {
            sensorManager?.unregisterListener(this)
            isBaroRegistered = false
        }
        if (isGpsRegistered) {
            try {
                locationManager?.removeUpdates(gpsLocationListener)
            } catch (_: Exception) {
                // Safe cleanup
            }
            isGpsRegistered = false
        }
        _uiState.update { it.copy(isListening = false) }
    }

    private fun checkLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun safeIsGpsEnabled(): Boolean {
        return try {
            locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        } catch (_: Exception) {
            false
        }
    }

    private fun processGpsLocation(location: Location) {
        if (!location.hasAltitude()) return
        _uiState.update { it.copy(gpsAltitudeMeters = location.altitude) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val copy = Location(location)
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val converter = AltitudeConverter()
                    converter.addMslAltitudeToLocation(appContext, copy)
                    if (copy.hasMslAltitude()) {
                        _uiState.update {
                            it.copy(
                                gpsAltitudeMeters = copy.mslAltitudeMeters,
                                hasGpsMslCorrection = true
                            )
                        }
                    }
                } catch (_: Exception) {
                    // Keep WGS84 altitude fallback
                }
            }
        }
    }

    fun onSeaLevelInputChanged(input: String) {
        val filtered = input.filter { it.isDigit() || it == '.' }
        _uiState.update { it.copy(seaLevelInputText = filtered, seaLevelInputError = null) }
    }

    fun applySeaLevelPressure() {
        val parsed = _uiState.value.seaLevelInputText.toFloatOrNull()
        if (parsed == null ||
            parsed < CalibrationPreferences.MIN_SEA_LEVEL_PRESSURE_HPA ||
            parsed > CalibrationPreferences.MAX_SEA_LEVEL_PRESSURE_HPA
        ) {
            _uiState.update {
                it.copy(seaLevelInputError = "请输入 800.00 至 1150.00 之间的有效气压值")
            }
            return
        }
        _uiState.update { state ->
            val updatedAlt = state.pressureHpa?.let { SensorManager.getAltitude(parsed, it) }
            state.copy(
                seaLevelPressureHpa = parsed,
                seaLevelInputText = String.format(Locale.US, "%.2f", parsed),
                seaLevelInputError = null,
                altitudeMeters = updatedAlt
            )
        }
        viewModelScope.launch {
            preferences.saveSeaLevelPressure(parsed)
        }
    }

    fun resetSeaLevelPressure() {
        val defaultVal = CalibrationPreferences.DEFAULT_SEA_LEVEL_PRESSURE_HPA
        _uiState.update { state ->
            val updatedAlt = state.pressureHpa?.let { SensorManager.getAltitude(defaultVal, it) }
            state.copy(
                seaLevelPressureHpa = defaultVal,
                seaLevelInputText = String.format(Locale.US, "%.2f", defaultVal),
                seaLevelInputError = null,
                altitudeMeters = updatedAlt
            )
        }
        viewModelScope.launch {
            preferences.saveSeaLevelPressure(defaultVal)
        }
    }

    fun setRelativeZero() {
        val currentAlt = _uiState.value.altitudeMeters ?: return
        _uiState.update { it.copy(relativeZeroMeters = currentAlt) }
    }

    fun clearRelativeZero() {
        _uiState.update { it.copy(relativeZeroMeters = null) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_PRESSURE) return
        val rawPressure = event.values.firstOrNull() ?: return
        if (rawPressure <= 0f) return

        val filteredPressure = smoothedPressure?.let { prev ->
            prev + PRESSURE_LOW_PASS_ALPHA * (rawPressure - prev)
        } ?: rawPressure
        smoothedPressure = filteredPressure

        val seaLevel = _uiState.value.seaLevelPressureHpa
        val altitude = SensorManager.getAltitude(seaLevel, filteredPressure)
        val now = System.currentTimeMillis()
        val shouldRecordHistory = now - lastSampleTimestampMs >= HISTORY_SAMPLE_INTERVAL_MS ||
            _uiState.value.altitudeHistory.isEmpty()

        if (shouldRecordHistory) {
            lastSampleTimestampMs = now
        }

        _uiState.update { state ->
            val nextAltitudeHistory = if (shouldRecordHistory) {
                (state.altitudeHistory + altitude).takeLast(MAX_HISTORY_SAMPLES)
            } else {
                state.altitudeHistory
            }
            val nextPressureHistory = if (shouldRecordHistory) {
                (state.pressureHistory + filteredPressure).takeLast(MAX_HISTORY_SAMPLES)
            } else {
                state.pressureHistory
            }
            state.copy(
                pressureHpa = filteredPressure,
                altitudeMeters = altitude,
                altitudeHistory = nextAltitudeHistory,
                pressureHistory = nextPressureHistory
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
