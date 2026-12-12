package com.example.ui.tools.gnss

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.altitude.AltitudeConverter
import android.os.Build
import android.os.Bundle
import android.os.Handler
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

data class GnssUiState(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val rawAltitudeMeters: Double? = null,
    val mslAltitudeMeters: Double? = null,
    val hasMslOrthometricCorrection: Boolean = false,
    val manualAltitudeOffsetMeters: Float = CalibrationPreferences.DEFAULT_GNSS_ALTITUDE_OFFSET_M,
    val isDualFrequency: Boolean = false,
    val frequencyBandSummary: String = "等待载波信号",
    val satellites: List<SatelliteInfo> = emptyList(),
    val constellationCounts: List<ConstellationCount> = listOf(
        ConstellationCount(ConstellationGroup.BEIDOU, 0, 0),
        ConstellationCount(ConstellationGroup.GPS, 0, 0),
        ConstellationCount(ConstellationGroup.GLONASS, 0, 0),
        ConstellationCount(ConstellationGroup.GALILEO, 0, 0)
    ),
    val selectedChartTab: GnssChartTab = GnssChartTab.SKY_PLOT,
    val isGpsProviderEnabled: Boolean = true,
    val isListening: Boolean = false
) {
    val effectiveAltitudeMeters: Double?
        get() {
            val base = mslAltitudeMeters ?: rawAltitudeMeters ?: return null
            return base + manualAltitudeOffsetMeters
        }

    val totalUsedCount: Int
        get() = satellites.count { it.usedInFix }

    val totalVisibleCount: Int
        get() = satellites.size
}

class GnssViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = CalibrationPreferences(appContext)
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _uiState = MutableStateFlow(
        GnssUiState(
            isGpsProviderEnabled = locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) ?: false
        )
    )
    val uiState: StateFlow<GnssUiState> = _uiState.asStateFlow()

    private var isRegistered = false

    init {
        viewModelScope.launch {
            preferences.gnssAltitudeOffsetMetersFlow.collect { savedOffset ->
                _uiState.update { it.copy(manualAltitudeOffsetMeters = savedOffset) }
            }
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleNewLocation(location)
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

    private val gnssStatusCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            val count = status.satelliteCount
            val list = ArrayList<SatelliteInfo>(count)
            for (i in 0 until count) {
                val group = GnssSignalClassifier.toConstellationGroup(status.getConstellationType(i))
                val carrierFreq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && status.hasCarrierFrequencyHz(i)) {
                    status.getCarrierFrequencyHz(i)
                } else {
                    null
                }
                val (bandLabel, isSecondaryBand) = GnssSignalClassifier.classifyBand(group, carrierFreq)
                val svid = status.getSvid(i)
                list.add(
                    SatelliteInfo(
                        uniqueKey = "${i}_${group.name}_${svid}_${bandLabel}",
                        svid = svid,
                        constellation = group,
                        cn0DbHz = status.getCn0DbHz(i),
                        elevationDeg = status.getElevationDegrees(i),
                        azimuthDeg = status.getAzimuthDegrees(i),
                        usedInFix = status.usedInFix(i),
                        carrierFrequencyHz = carrierFreq,
                        bandLabel = bandLabel,
                        isSecondaryBand = isSecondaryBand
                    )
                )
            }

            // Sort used-in-fix first, then descending C/N0 signal strength
            val sorted = list.sortedWith(
                compareByDescending<SatelliteInfo> { it.usedInFix }
                    .thenByDescending { it.cn0DbHz }
                    .thenBy { it.constellation.ordinal }
                    .thenBy { it.svid }
            )

            val primaryGroups = listOf(
                ConstellationGroup.BEIDOU,
                ConstellationGroup.GPS,
                ConstellationGroup.GLONASS,
                ConstellationGroup.GALILEO
            )
            val counts = primaryGroups.map { g ->
                val members = sorted.filter { it.constellation == g }
                ConstellationCount(
                    group = g,
                    usedCount = members.count { it.usedInFix },
                    visibleCount = members.size
                )
            }

            val (isDual, bandSummary) = GnssSignalClassifier.summarizeFrequencyBands(sorted)

            _uiState.update {
                it.copy(
                    satellites = sorted,
                    constellationCounts = counts,
                    isDualFrequency = isDual,
                    frequencyBandSummary = bandSummary
                )
            }
        }

        override fun onStopped() {
            _uiState.update { it.copy(isListening = false) }
        }
    }

    @SuppressLint("MissingPermission")
    fun startListening() {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted || isRegistered) return

        val manager = locationManager ?: return
        val gpsEnabled = try {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        } catch (_: Exception) {
            false
        }
        _uiState.update { it.copy(isGpsProviderEnabled = gpsEnabled) }

        try {
            // Seed immediately with last known GPS location if available
            manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { lastLoc ->
                handleNewLocation(lastLoc)
            }

            if (manager.allProviders.contains(LocationManager.GPS_PROVIDER)) {
                manager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    locationListener,
                    Looper.getMainLooper()
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.registerGnssStatusCallback(
                    ContextCompat.getMainExecutor(appContext),
                    gnssStatusCallback
                )
            } else {
                @Suppress("DEPRECATION")
                manager.registerGnssStatusCallback(gnssStatusCallback, mainHandler)
            }

            isRegistered = true
            _uiState.update { it.copy(isListening = true) }
        } catch (_: SecurityException) {
            isRegistered = false
            _uiState.update { it.copy(isListening = false) }
        } catch (_: Exception) {
            isRegistered = false
            _uiState.update { it.copy(isListening = false) }
        }
    }

    fun stopListening() {
        if (!isRegistered) return
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Exception) {
            // Safe cleanup
        }
        try {
            locationManager?.unregisterGnssStatusCallback(gnssStatusCallback)
        } catch (_: Exception) {
            // Safe cleanup
        }
        isRegistered = false
        _uiState.update { it.copy(isListening = false) }
    }

    fun selectChartTab(tab: GnssChartTab) {
        _uiState.update { it.copy(selectedChartTab = tab) }
    }

    fun updateManualAltitudeOffset(offsetMeters: Float) {
        val clamped = offsetMeters.coerceIn(
            CalibrationPreferences.MIN_GNSS_ALTITUDE_OFFSET_M,
            CalibrationPreferences.MAX_GNSS_ALTITUDE_OFFSET_M
        )
        _uiState.update { it.copy(manualAltitudeOffsetMeters = clamped) }
        viewModelScope.launch {
            preferences.saveGnssAltitudeOffsetMeters(clamped)
        }
    }

    fun stepManualAltitudeOffset(delta: Float) {
        updateManualAltitudeOffset(_uiState.value.manualAltitudeOffsetMeters + delta)
    }

    fun resetManualAltitudeOffset() {
        updateManualAltitudeOffset(CalibrationPreferences.DEFAULT_GNSS_ALTITUDE_OFFSET_M)
    }

    private fun handleNewLocation(location: Location) {
        val rawAlt = if (location.hasAltitude()) location.altitude else null
        val acc = if (location.hasAccuracy()) location.accuracy else null

        _uiState.update {
            it.copy(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyMeters = acc,
                rawAltitudeMeters = rawAlt
            )
        }

        // Apply Android 14+ (API 34) AltitudeConverter MSL orthometric correction off main thread
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && location.hasAltitude()) {
            val copy = Location(location)
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val converter = AltitudeConverter()
                    converter.addMslAltitudeToLocation(appContext, copy)
                    if (copy.hasMslAltitude()) {
                        _uiState.update { state ->
                            state.copy(
                                mslAltitudeMeters = copy.mslAltitudeMeters,
                                hasMslOrthometricCorrection = true
                            )
                        }
                    }
                } catch (_: Exception) {
                    // Fallback gracefully to ellipsoidal WGS84 altitude
                }
            }
        }
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
