package com.example.ui.tools.compass

import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.sqrt

enum class CompassSensorMode {
    ROTATION_VECTOR,
    ACCEL_MAGNETIC_FALLBACK,
    UNAVAILABLE
}

data class CompassUiState(
    val azimuthDegrees: Float = 0f,
    val directionLabel: String = "北",
    val magneticFieldMicroTesla: Float? = null,
    val accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val needsCalibration: Boolean = false,
    val sensorMode: CompassSensorMode = CompassSensorMode.ROTATION_VECTOR,
    val isListening: Boolean = false
)

class CompassViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometerSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magneticSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val resolvedMode: CompassSensorMode = when {
        rotationVectorSensor != null -> CompassSensorMode.ROTATION_VECTOR
        accelerometerSensor != null && magneticSensor != null -> CompassSensorMode.ACCEL_MAGNETIC_FALLBACK
        else -> CompassSensorMode.UNAVAILABLE
    }

    private val _uiState = MutableStateFlow(
        CompassUiState(sensorMode = resolvedMode)
    )
    val uiState: StateFlow<CompassUiState> = _uiState.asStateFlow()

    // Reusable scratch arrays to avoid per-event GC churn
    private val rotationMatrix = FloatArray(9)
    private val remappedRotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val gravityReading = FloatArray(3)
    private val magneticReading = FloatArray(3)
    private var hasGravity = false
    private var hasMagnetic = false

    @Volatile
    private var displayRotation: Int = Surface.ROTATION_0

    private var smoothedAzimuth: Float? = null
    private var smoothedMagneticUt: Float? = null
    private var isRegistered = false

    fun updateDisplayRotation(rotation: Int) {
        if (displayRotation != rotation) {
            displayRotation = rotation
            smoothedAzimuth = null
        }
    }

    companion object {
        private const val AZIMUTH_LOW_PASS_ALPHA = 0.16f
        private const val SENSOR_LOW_PASS_ALPHA = 0.22f
        private const val MAGNETIC_LOW_PASS_ALPHA = 0.18f
    }

    fun startListening() {
        val manager = sensorManager ?: return
        if (isRegistered || resolvedMode == CompassSensorMode.UNAVAILABLE) return

        when (resolvedMode) {
            CompassSensorMode.ROTATION_VECTOR -> {
                rotationVectorSensor?.let {
                    manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
                }
                // Also listen to magnetic field solely for live μT field magnitude & calibration accuracy
                magneticSensor?.let {
                    manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
                }
            }
            CompassSensorMode.ACCEL_MAGNETIC_FALLBACK -> {
                accelerometerSensor?.let {
                    manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
                }
                magneticSensor?.let {
                    manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
                }
            }
            CompassSensorMode.UNAVAILABLE -> return
        }
        isRegistered = true
        _uiState.update { it.copy(isListening = true) }
    }

    fun stopListening() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(this)
        isRegistered = false
        _uiState.update { it.copy(isListening = false) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                if (resolvedMode == CompassSensorMode.ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    val orientedMatrix = remapForDisplay(rotationMatrix)
                    SensorManager.getOrientation(orientedMatrix, orientationAngles)
                    val rawDegrees = normalizeDegrees(Math.toDegrees(orientationAngles[0].toDouble()).toFloat())
                    updateAzimuth(rawDegrees)
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (resolvedMode == CompassSensorMode.ACCEL_MAGNETIC_FALLBACK) {
                    lowPassVector(event.values, gravityReading, hasGravity)
                    hasGravity = true
                    computeFallbackAzimuth()
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val magnitude = sqrt(
                    event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2]
                )
                val filteredUt = smoothedMagneticUt?.let { prev ->
                    prev + MAGNETIC_LOW_PASS_ALPHA * (magnitude - prev)
                } ?: magnitude
                smoothedMagneticUt = filteredUt

                val lowAccuracy = event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                    event.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW

                _uiState.update {
                    it.copy(
                        magneticFieldMicroTesla = filteredUt,
                        accuracy = event.accuracy,
                        needsCalibration = lowAccuracy
                    )
                }

                if (resolvedMode == CompassSensorMode.ACCEL_MAGNETIC_FALLBACK) {
                    lowPassVector(event.values, magneticReading, hasMagnetic)
                    hasMagnetic = true
                    computeFallbackAzimuth()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor == null) return
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD || sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            val lowAccuracy = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
            _uiState.update {
                it.copy(
                    accuracy = accuracy,
                    needsCalibration = lowAccuracy
                )
            }
        }
    }

    private fun computeFallbackAzimuth() {
        if (!hasGravity || !hasMagnetic) return
        val success = SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, magneticReading)
        if (success) {
            val orientedMatrix = remapForDisplay(rotationMatrix)
            SensorManager.getOrientation(orientedMatrix, orientationAngles)
            val rawDegrees = normalizeDegrees(Math.toDegrees(orientationAngles[0].toDouble()).toFloat())
            updateAzimuth(rawDegrees)
        }
    }

    private fun remapForDisplay(source: FloatArray): FloatArray {
        val (axisX, axisY) = when (displayRotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> return source
        }
        return if (SensorManager.remapCoordinateSystem(source, axisX, axisY, remappedRotationMatrix)) {
            remappedRotationMatrix
        } else {
            source
        }
    }

    private fun updateAzimuth(rawDegrees: Float) {
        val current = smoothedAzimuth
        val filtered = if (current == null) {
            rawDegrees
        } else {
            // Circular shortest-arc delta prevents jumping across 359° -> 0°
            val delta = ((rawDegrees - current + 540f) % 360f) - 180f
            normalizeDegrees(current + AZIMUTH_LOW_PASS_ALPHA * delta)
        }
        smoothedAzimuth = filtered

        _uiState.update {
            it.copy(
                azimuthDegrees = filtered,
                directionLabel = toChineseDirection(filtered)
            )
        }
    }

    private fun lowPassVector(input: FloatArray, output: FloatArray, initialized: Boolean) {
        if (!initialized) {
            output[0] = input[0]
            output[1] = input[1]
            output[2] = input[2]
            return
        }
        for (i in 0..2) {
            output[i] = output[i] + SENSOR_LOW_PASS_ALPHA * (input[i] - output[i])
        }
    }

    private fun normalizeDegrees(degrees: Float): Float {
        return ((degrees % 360f) + 360f) % 360f
    }

    private fun toChineseDirection(degrees: Float): String {
        val index = (((degrees + 22.5f) % 360f) / 45f).toInt()
        return when (index) {
            0 -> "北"
            1 -> "东北"
            2 -> "东"
            3 -> "东南"
            4 -> "南"
            5 -> "西南"
            6 -> "西"
            7 -> "西北"
            else -> "北"
        }
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
