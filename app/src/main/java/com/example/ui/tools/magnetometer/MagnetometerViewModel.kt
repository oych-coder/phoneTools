package com.example.ui.tools.magnetometer

import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class MagneticBackgroundStatus {
    BELOW_EARTH,
    NORMAL_EARTH,
    ELEVATED_OFFSET,
    ALERT_EXCEEDED
}

data class MagnetometerUiState(
    val hasMagnetometer: Boolean = true,
    val totalUt: Float = 0f,
    val xUt: Float = 0f,
    val yUt: Float = 0f,
    val zUt: Float = 0f,
    val peakUt: Float = 0f,
    /** Deviation relative to standard 50 μT Earth geomagnetic baseline */
    val earthDeltaUt: Float = 0f,
    val backgroundStatus: MagneticBackgroundStatus = MagneticBackgroundStatus.NORMAL_EARTH,
    val thresholdUt: Float = DEFAULT_THRESHOLD_UT,
    val isAboveThreshold: Boolean = false,
    val isVibrationEnabled: Boolean = true,
    val needsCalibration: Boolean = false,
    val historySamples: List<Float> = emptyList(),
    val isListening: Boolean = false
) {
    companion object {
        const val EARTH_BASELINE_LOW_UT = 45f
        const val EARTH_BASELINE_HIGH_UT = 55f
        const val EARTH_BASELINE_CENTER_UT = 50f
        const val DEFAULT_THRESHOLD_UT = 100f
        const val MIN_THRESHOLD_UT = 60f
        const val MAX_THRESHOLD_UT = 300f
    }
}

class MagnetometerViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val magneticSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val _uiState = MutableStateFlow(
        MagnetometerUiState(hasMagnetometer = magneticSensor != null)
    )
    val uiState: StateFlow<MagnetometerUiState> = _uiState.asStateFlow()

    private var hasFilterInit = false
    private var filtX = 0f
    private var filtY = 0f
    private var filtZ = 0f

    private val historyBuffer = ArrayDeque<Float>(MAX_HISTORY)
    private var lastUiEmitNanos = 0L
    private var isRegistered = false

    companion object {
        private const val LOW_PASS_ALPHA = 0.24f
        private const val MAX_HISTORY = 110
        private const val UI_EMIT_INTERVAL_NANOS = 32_000_000L // ~30Hz crisp updates
    }

    fun startListening() {
        val manager = sensorManager ?: return
        val sensor = magneticSensor ?: return
        if (isRegistered) return

        manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        isRegistered = true
        _uiState.update { it.copy(isListening = true) }
    }

    fun stopListening() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(this)
        isRegistered = false
        _uiState.update { it.copy(isListening = false) }
    }

    fun updateThreshold(newThresholdUt: Float) {
        val snapped = ((newThresholdUt / 5f).roundToInt() * 5f).coerceIn(
            MagnetometerUiState.MIN_THRESHOLD_UT,
            MagnetometerUiState.MAX_THRESHOLD_UT
        )
        _uiState.update { state ->
            val exceeded = state.totalUt >= snapped
            state.copy(
                thresholdUt = snapped,
                isAboveThreshold = exceeded,
                backgroundStatus = classifyStatus(state.totalUt, snapped)
            )
        }
    }

    fun toggleVibration() {
        _uiState.update { it.copy(isVibrationEnabled = !it.isVibrationEnabled) }
    }

    fun resetPeak() {
        _uiState.update { it.copy(peakUt = it.totalUt) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_MAGNETIC_FIELD) return

        val rx = event.values[0]
        val ry = event.values[1]
        val rz = event.values[2]

        if (!hasFilterInit) {
            filtX = rx
            filtY = ry
            filtZ = rz
            hasFilterInit = true
        } else {
            filtX += LOW_PASS_ALPHA * (rx - filtX)
            filtY += LOW_PASS_ALPHA * (ry - filtY)
            filtZ += LOW_PASS_ALPHA * (rz - filtZ)
        }

        val total = sqrt(filtX * filtX + filtY * filtY + filtZ * filtZ)

        val now = event.timestamp
        if (now - lastUiEmitNanos < UI_EMIT_INTERVAL_NANOS) {
            return
        }
        lastUiEmitNanos = now

        if (historyBuffer.size >= MAX_HISTORY) {
            historyBuffer.removeFirst()
        }
        historyBuffer.addLast(total)

        val lowAccuracy = event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            event.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW

        val snapshot = historyBuffer.toList()
        _uiState.update { state ->
            val threshold = state.thresholdUt
            val exceeded = total >= threshold
            state.copy(
                totalUt = total,
                xUt = filtX,
                yUt = filtY,
                zUt = filtZ,
                peakUt = maxOf(state.peakUt, total),
                earthDeltaUt = total - MagnetometerUiState.EARTH_BASELINE_CENTER_UT,
                backgroundStatus = classifyStatus(total, threshold),
                isAboveThreshold = exceeded,
                needsCalibration = lowAccuracy,
                historySamples = snapshot
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD) {
            val lowAccuracy = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
            _uiState.update { it.copy(needsCalibration = lowAccuracy) }
        }
    }

    private fun classifyStatus(totalUt: Float, thresholdUt: Float): MagneticBackgroundStatus {
        return when {
            totalUt >= thresholdUt -> MagneticBackgroundStatus.ALERT_EXCEEDED
            totalUt < 30f -> MagneticBackgroundStatus.BELOW_EARTH
            totalUt <= 65f -> MagneticBackgroundStatus.NORMAL_EARTH
            else -> MagneticBackgroundStatus.ELEVATED_OFFSET
        }
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
