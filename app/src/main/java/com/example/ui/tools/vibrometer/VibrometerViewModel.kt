package com.example.ui.tools.vibrometer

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
import kotlin.math.abs
import kotlin.math.sqrt

enum class VibrometerSensorSource {
    LINEAR_ACCELERATION,
    ACCELEROMETER_HPF_FALLBACK,
    UNAVAILABLE
}

data class VibrometerSample(
    val totalMs2: Float,
    val xMs2: Float,
    val yMs2: Float,
    val zMs2: Float
)

data class VibrometerUiState(
    val sensorSource: VibrometerSensorSource = VibrometerSensorSource.LINEAR_ACCELERATION,
    val currentMs2: Float = 0f,
    val currentG: Float = 0f,
    val currentX: Float = 0f,
    val currentY: Float = 0f,
    val currentZ: Float = 0f,
    val peakMs2: Float = 0f,
    val peakG: Float = 0f,
    val isStrongVibration: Boolean = false,
    val isPaused: Boolean = false,
    val showThreeAxisOverlay: Boolean = false,
    val samples: List<VibrometerSample> = emptyList(),
    val isListening: Boolean = false
)

class VibrometerViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val linearAccelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val accelerometerSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val resolvedSource: VibrometerSensorSource = when {
        linearAccelSensor != null -> VibrometerSensorSource.LINEAR_ACCELERATION
        accelerometerSensor != null -> VibrometerSensorSource.ACCELEROMETER_HPF_FALLBACK
        else -> VibrometerSensorSource.UNAVAILABLE
    }

    private val _uiState = MutableStateFlow(
        VibrometerUiState(sensorSource = resolvedSource)
    )
    val uiState: StateFlow<VibrometerUiState> = _uiState.asStateFlow()

    // High-pass filter gravity estimator for fallback accelerometer mode
    private val estimatedGravity = FloatArray(3)
    private var hasGravityInit = false

    private val sampleBuffer = ArrayDeque<VibrometerSample>(MAX_SAMPLES)
    private var lastUiEmitNanos = 0L
    private var isRegistered = false

    companion object {
        const val GRAVITY_STANDARD = 9.80665f
        const val STRONG_VIBRATION_THRESHOLD_MS2 = 3.5f
        private const val HPF_GRAVITY_ALPHA = 0.85f
        private const val MAX_SAMPLES = 140
        // ~45Hz UI emit cadence keeps waveform silky smooth while avoiding excessive recomposition
        private const val UI_EMIT_INTERVAL_NANOS = 22_000_000L
    }

    fun startListening() {
        val manager = sensorManager ?: return
        if (isRegistered || resolvedSource == VibrometerSensorSource.UNAVAILABLE) return

        val targetSensor = when (resolvedSource) {
            VibrometerSensorSource.LINEAR_ACCELERATION -> linearAccelSensor
            VibrometerSensorSource.ACCELEROMETER_HPF_FALLBACK -> accelerometerSensor
            VibrometerSensorSource.UNAVAILABLE -> null
        } ?: return

        hasGravityInit = false
        manager.registerListener(this, targetSensor, SensorManager.SENSOR_DELAY_GAME)
        isRegistered = true
        _uiState.update { it.copy(isListening = true) }
    }

    fun stopListening() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(this)
        isRegistered = false
        _uiState.update { it.copy(isListening = false) }
    }

    fun togglePause() {
        _uiState.update { it.copy(isPaused = !it.isPaused) }
    }

    fun toggleThreeAxisOverlay() {
        _uiState.update { it.copy(showThreeAxisOverlay = !it.showThreeAxisOverlay) }
    }

    fun resetPeak() {
        _uiState.update {
            it.copy(
                peakMs2 = if (it.isPaused) 0f else it.currentMs2,
                peakG = if (it.isPaused) 0f else it.currentG
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (_uiState.value.isPaused) return

        val lx: Float
        val ly: Float
        val lz: Float

        when (event.sensor.type) {
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                lx = event.values[0]
                ly = event.values[1]
                lz = event.values[2]
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (!hasGravityInit) {
                    estimatedGravity[0] = event.values[0]
                    estimatedGravity[1] = event.values[1]
                    estimatedGravity[2] = event.values[2]
                    hasGravityInit = true
                    return
                }
                estimatedGravity[0] = HPF_GRAVITY_ALPHA * estimatedGravity[0] + (1f - HPF_GRAVITY_ALPHA) * event.values[0]
                estimatedGravity[1] = HPF_GRAVITY_ALPHA * estimatedGravity[1] + (1f - HPF_GRAVITY_ALPHA) * event.values[1]
                estimatedGravity[2] = HPF_GRAVITY_ALPHA * estimatedGravity[2] + (1f - HPF_GRAVITY_ALPHA) * event.values[2]
                lx = event.values[0] - estimatedGravity[0]
                ly = event.values[1] - estimatedGravity[1]
                lz = event.values[2] - estimatedGravity[2]
            }
            else -> return
        }

        // Tiny dead-band removes sub-0.02 m/s² MEMS thermal noise floor when resting on a desk
        val cleanX = if (abs(lx) < 0.02f) 0f else lx
        val cleanY = if (abs(ly) < 0.02f) 0f else ly
        val cleanZ = if (abs(lz) < 0.02f) 0f else lz
        val totalMs2 = sqrt(cleanX * cleanX + cleanY * cleanY + cleanZ * cleanZ)
        val totalG = totalMs2 / GRAVITY_STANDARD

        if (sampleBuffer.size >= MAX_SAMPLES) {
            sampleBuffer.removeFirst()
        }
        sampleBuffer.addLast(
            VibrometerSample(
                totalMs2 = totalMs2,
                xMs2 = cleanX,
                yMs2 = cleanY,
                zMs2 = cleanZ
            )
        )

        val now = event.timestamp
        if (now - lastUiEmitNanos < UI_EMIT_INTERVAL_NANOS) {
            // Still capture instantaneous peak even between UI frames
            if (totalMs2 > _uiState.value.peakMs2) {
                _uiState.update { it.copy(peakMs2 = totalMs2, peakG = totalG) }
            }
            return
        }
        lastUiEmitNanos = now

        val snapshot = sampleBuffer.toList()
        _uiState.update { state ->
            val newPeakMs2 = maxOf(state.peakMs2, totalMs2)
            state.copy(
                currentMs2 = totalMs2,
                currentG = totalG,
                currentX = cleanX,
                currentY = cleanY,
                currentZ = cleanZ,
                peakMs2 = newPeakMs2,
                peakG = newPeakMs2 / GRAVITY_STANDARD,
                isStrongVibration = totalMs2 >= STRONG_VIBRATION_THRESHOLD_MS2,
                samples = snapshot
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
