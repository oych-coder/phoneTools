package com.example.ui.tools.level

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
import kotlinx.coroutines.flow.updateAndGet
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.math.tan

enum class LevelDisplayMode {
    FLAT_BULLSEYE,
    LINEAR_VIAL
}

enum class LevelSensorSource {
    ROTATION_VECTOR,
    GRAVITY,
    ACCELEROMETER_FALLBACK,
    UNAVAILABLE
}

enum class SlopeUnit(val shortLabel: String, val displaySymbol: String) {
    DEGREE("度 °", "°"),
    PERCENT("坡度 %", "%"),
    MM_PER_M("mm/m", "mm/m");

    fun next(): SlopeUnit = when (this) {
        DEGREE -> PERCENT
        PERCENT -> MM_PER_M
        MM_PER_M -> DEGREE
    }
}

enum class LevelLockTarget {
    NONE,
    HORIZONTAL_0,
    VERTICAL_90,
    RELATIVE_ZERO
}

data class SpiritLevelUiState(
    val sensorSource: LevelSensorSource = LevelSensorSource.ROTATION_VECTOR,
    val displayMode: LevelDisplayMode = LevelDisplayMode.FLAT_BULLSEYE,
    val slopeUnit: SlopeUnit = SlopeUnit.DEGREE,
    /** Primary magnitude angle in degrees (0.0°..90.0° in linear mode, 0.0°..90.0° radial tilt in flat mode) */
    val primaryAngleDeg: Float = 0f,
    /** Effective signed tilt error from nearest target (0° or 90° or zero ref) for bubble & directional arrows */
    val linearSignedErrorDeg: Float = 0f,
    /** Dual-axis tilt in degrees for 360° flat bullseye mode */
    val flatTiltXDeg: Float = 0f,
    val flatTiltYDeg: Float = 0f,
    /** True when within ±0.2° of 0.0° or 90.0° (or relative 0.0°) */
    val isPrecisionLocked: Boolean = false,
    val lockTarget: LevelLockTarget = LevelLockTarget.NONE,
    /** HOLD freezes live displayed telemetry */
    val isHeld: Boolean = false,
    /** ZERO relative calibration active */
    val isZeroCalibrated: Boolean = false,
    /** Milwaukee-style acoustic guidance enabled toggle */
    val isSoundEnabled: Boolean = false,
    /** Live evaluated Milwaukee acoustic guidance cue for visual status capsule */
    val audioCue: LevelAudioCue = LevelAudioCue(),
    /** True when linear mode is currently near 90° plumb orientation */
    val isNearVertical90: Boolean = false,
    val isListening: Boolean = false
)

class SpiritLevelViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelerometerSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val resolvedSource: LevelSensorSource = when {
        rotationVectorSensor != null -> LevelSensorSource.ROTATION_VECTOR
        gravitySensor != null -> LevelSensorSource.GRAVITY
        accelerometerSensor != null -> LevelSensorSource.ACCELEROMETER_FALLBACK
        else -> LevelSensorSource.UNAVAILABLE
    }

    private val _uiState = MutableStateFlow(
        SpiritLevelUiState(sensorSource = resolvedSource)
    )
    val uiState: StateFlow<SpiritLevelUiState> = _uiState.asStateFlow()

    private val rotationMatrix = FloatArray(9)
    private var hasFilterInit = false
    // Low-pass filtered upward vertical vector in invariant device coordinates (immune to screen rotation glitches)
    private var filtRawUx = 0f
    private var filtRawUy = 0f
    private var filtRawUz = 1f

    // Invariant device-coordinate ZERO reference captured when user taps ZERO
    private var zeroRawUx: Float? = null
    private var zeroRawUy: Float? = null
    private var zeroRawUz: Float? = null

    private var currentMode = LevelDisplayMode.FLAT_BULLSEYE
    private var isRegistered = false
    @Volatile
    private var displayRotation: Int = android.view.Surface.ROTATION_0
    private val audioEngine = MilwaukeeLevelAudioEngine()

    fun updateDisplayRotation(rotation: Int) {
        if (displayRotation != rotation) {
            displayRotation = rotation
            // Project existing filtered device vector immediately into new screen orientation without resetting filter
            if (hasFilterInit && !_uiState.value.isHeld) {
                publishFilteredAttitude()
            }
        }
    }

    private fun remapToDisplay(rawX: Float, rawY: Float): Pair<Float, Float> = when (displayRotation) {
        android.view.Surface.ROTATION_90 -> -rawY to rawX
        android.view.Surface.ROTATION_180 -> -rawX to -rawY
        android.view.Surface.ROTATION_270 -> rawY to -rawX
        else -> rawX to rawY
    }

    private fun computeTiltMetrics(rawX: Float, rawY: Float, rawZ: Float): Triple<Float, Float, Float> {
        val (ux, uy) = remapToDisplay(rawX, rawY)
        val flatX = Math.toDegrees(atan2(ux.toDouble(), hypot(uy.toDouble(), rawZ.toDouble()))).toFloat()
        val flatY = Math.toDegrees(atan2(uy.toDouble(), hypot(ux.toDouble(), rawZ.toDouble()))).toFloat()
        val planeAngle = Math.toDegrees(atan2(ux.toDouble(), uy.toDouble())).toFloat()
        return Triple(flatX, flatY, planeAngle)
    }

    companion object {
        private const val LOW_PASS_ALPHA = 0.14f
        private const val ENTER_LINEAR_TILT_DEG = 38f
        private const val ENTER_FLAT_TILT_DEG = 28f
        const val PRECISION_LOCK_TOLERANCE_DEG = 0.2f
    }

    private fun evaluateAudioCue(state: SpiritLevelUiState): LevelAudioCue =
        MilwaukeeLevelAudioEngine.evaluateCue(
            displayMode = state.displayMode,
            primaryAngleDeg = state.primaryAngleDeg,
            linearSignedErrorDeg = state.linearSignedErrorDeg,
            isPrecisionLocked = state.isPrecisionLocked,
            isSoundEnabled = state.isSoundEnabled,
            isHeld = state.isHeld,
            isListening = state.isListening
        )

    private fun pushAudioTelemetry(
        state: SpiritLevelUiState,
        playReadyChimeOnStart: Boolean = false
    ) {
        audioEngine.updateTelemetry(
            displayMode = state.displayMode,
            primaryAngleDeg = state.primaryAngleDeg,
            linearSignedErrorDeg = state.linearSignedErrorDeg,
            isPrecisionLocked = state.isPrecisionLocked,
            isSoundEnabled = state.isSoundEnabled,
            isHeld = state.isHeld,
            isListening = state.isListening,
            playReadyChimeOnStart = playReadyChimeOnStart
        )
    }

    fun startListening() {
        val manager = sensorManager ?: return
        if (isRegistered || resolvedSource == LevelSensorSource.UNAVAILABLE) return

        val targetSensor = when (resolvedSource) {
            LevelSensorSource.ROTATION_VECTOR -> rotationVectorSensor
            LevelSensorSource.GRAVITY -> gravitySensor
            LevelSensorSource.ACCELEROMETER_FALLBACK -> accelerometerSensor
            LevelSensorSource.UNAVAILABLE -> null
        } ?: return

        manager.registerListener(this, targetSensor, SensorManager.SENSOR_DELAY_GAME)
        isRegistered = true
        val committed = _uiState.updateAndGet { current ->
            val next = current.copy(isListening = true)
            next.copy(audioCue = evaluateAudioCue(next))
        }
        pushAudioTelemetry(committed)
    }

    fun stopListening() {
        audioEngine.stop()
        if (!isRegistered) return
        sensorManager?.unregisterListener(this)
        isRegistered = false
        val committed = _uiState.updateAndGet { current ->
            val next = current.copy(isListening = false)
            next.copy(audioCue = evaluateAudioCue(next))
        }
        pushAudioTelemetry(committed)
    }

    fun toggleHold() {
        val committed = _uiState.updateAndGet { current ->
            val next = current.copy(isHeld = !current.isHeld)
            next.copy(audioCue = evaluateAudioCue(next))
        }
        pushAudioTelemetry(committed)
    }

    fun cycleUnit() {
        _uiState.update { it.copy(slopeUnit = it.slopeUnit.next()) }
    }

    fun toggleSound() {
        var enabling = false
        val committed = _uiState.updateAndGet { current ->
            enabling = !current.isSoundEnabled
            val next = current.copy(isSoundEnabled = enabling)
            next.copy(audioCue = evaluateAudioCue(next))
        }
        pushAudioTelemetry(committed, playReadyChimeOnStart = enabling)
    }

    fun toggleZeroCalibration() {
        val currentlyCalibrated = _uiState.value.isZeroCalibrated
        if (currentlyCalibrated) {
            zeroRawUx = null
            zeroRawUy = null
            zeroRawUz = null
            _uiState.update { it.copy(isZeroCalibrated = false) }
        } else {
            zeroRawUx = filtRawUx
            zeroRawUy = filtRawUy
            zeroRawUz = filtRawUz
            _uiState.update { it.copy(isZeroCalibrated = true) }
        }
        // Re-evaluate immediately using current filtered vector if not held
        if (hasFilterInit && !_uiState.value.isHeld) {
            publishFilteredAttitude()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rawUx: Float
        val rawUy: Float
        val rawUz: Float

        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                // Row 3 of R maps World +Z (upward vertical) into device coordinates (X, Y, Z)
                rawUx = rotationMatrix[6]
                rawUy = rotationMatrix[7]
                rawUz = rotationMatrix[8]
            }
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                val norm = sqrt(gx * gx + gy * gy + gz * gz)
                if (norm < 1e-3f) return
                rawUx = gx / norm
                rawUy = gy / norm
                rawUz = gz / norm
            }
            else -> return
        }

        if (!hasFilterInit) {
            filtRawUx = rawUx
            filtRawUy = rawUy
            filtRawUz = rawUz
            hasFilterInit = true
        } else {
            filtRawUx += LOW_PASS_ALPHA * (rawUx - filtRawUx)
            filtRawUy += LOW_PASS_ALPHA * (rawUy - filtRawUy)
            filtRawUz += LOW_PASS_ALPHA * (rawUz - filtRawUz)
            val norm = sqrt(filtRawUx * filtRawUx + filtRawUy * filtRawUy + filtRawUz * filtRawUz)
            if (norm > 1e-4f) {
                filtRawUx /= norm
                filtRawUy /= norm
                filtRawUz /= norm
            }
        }

        if (_uiState.value.isHeld) return
        publishFilteredAttitude()
    }

    private fun publishFilteredAttitude() {
        val (latestRawFlatX, latestRawFlatY, latestRawPlaneAngle) =
            computeTiltMetrics(filtRawUx, filtRawUy, filtRawUz)

        val zUx = zeroRawUx
        val zUy = zeroRawUy
        val zUz = zeroRawUz
        val zeroMetrics = if (_uiState.value.isZeroCalibrated && zUx != null && zUy != null && zUz != null) {
            computeTiltMetrics(zUx, zUy, zUz)
        } else {
            null
        }
        val zeroFlatX = zeroMetrics?.first ?: 0f
        val zeroFlatY = zeroMetrics?.second ?: 0f
        val zeroPlaneAngle = zeroMetrics?.third

        // Angle between device Z-axis and vertical world Z-axis (0° = perfectly flat, 90° = vertical)
        val tiltFromFlat = Math.toDegrees(acos(abs(filtRawUz).coerceIn(0f, 1f).toDouble())).toFloat()

        currentMode = when (currentMode) {
            LevelDisplayMode.FLAT_BULLSEYE -> {
                if (tiltFromFlat > ENTER_LINEAR_TILT_DEG) LevelDisplayMode.LINEAR_VIAL else LevelDisplayMode.FLAT_BULLSEYE
            }
            LevelDisplayMode.LINEAR_VIAL -> {
                if (tiltFromFlat < ENTER_FLAT_TILT_DEG) LevelDisplayMode.FLAT_BULLSEYE else LevelDisplayMode.LINEAR_VIAL
            }
        }

        val isZeroActive = _uiState.value.isZeroCalibrated

        if (currentMode == LevelDisplayMode.FLAT_BULLSEYE) {
            val calX = if (isZeroActive) latestRawFlatX - zeroFlatX else latestRawFlatX
            val calY = if (isZeroActive) latestRawFlatY - zeroFlatY else latestRawFlatY
            val totalTilt = hypot(calX, calY).coerceIn(0f, 90f)
            val locked = totalTilt <= PRECISION_LOCK_TOLERANCE_DEG
            val lockTarget = when {
                !locked -> LevelLockTarget.NONE
                isZeroActive -> LevelLockTarget.RELATIVE_ZERO
                else -> LevelLockTarget.HORIZONTAL_0
            }

            val committed = _uiState.updateAndGet { current ->
                val next = current.copy(
                    displayMode = LevelDisplayMode.FLAT_BULLSEYE,
                    primaryAngleDeg = totalTilt,
                    flatTiltXDeg = calX,
                    flatTiltYDeg = calY,
                    linearSignedErrorDeg = calX,
                    isPrecisionLocked = locked,
                    lockTarget = lockTarget,
                    isNearVertical90 = false
                )
                next.copy(audioCue = evaluateAudioCue(next))
            }
            pushAudioTelemetry(committed)
        } else {
            val zeroRef = if (isZeroActive) zeroPlaneAngle else null
            if (zeroRef != null) {
                val relDiff = wrapAngle180(latestRawPlaneAngle - zeroRef)
                val absRel = abs(relDiff)
                val displayDeg = if (absRel > 90f) 180f - absRel else absRel
                val near90 = absRel in 45f..135f
                val signedErr = if (!near90) {
                    // Error relative to 0° (or 180°)
                    if (absRel <= 45f) relDiff else wrapAngle180(relDiff - 180f)
                } else {
                    // Error relative to ±90°
                    if (relDiff >= 0f) relDiff - 90f else relDiff + 90f
                }
                val locked = abs(signedErr) <= PRECISION_LOCK_TOLERANCE_DEG
                val target = if (locked) {
                    if (near90) LevelLockTarget.VERTICAL_90 else LevelLockTarget.RELATIVE_ZERO
                } else {
                    LevelLockTarget.NONE
                }

                val committed = _uiState.updateAndGet { current ->
                    val next = current.copy(
                        displayMode = LevelDisplayMode.LINEAR_VIAL,
                        primaryAngleDeg = displayDeg,
                        linearSignedErrorDeg = signedErr,
                        flatTiltXDeg = latestRawFlatX - zeroFlatX,
                        flatTiltYDeg = latestRawFlatY - zeroFlatY,
                        isPrecisionLocked = locked,
                        lockTarget = target,
                        isNearVertical90 = near90
                    )
                    next.copy(audioCue = evaluateAudioCue(next))
                }
                pushAudioTelemetry(committed)
            } else {
                // Absolute vertical-plane inclination: 0.0° (portrait level) .. 90.0° (landscape level/plumb)
                val raw = latestRawPlaneAngle // -180..180
                val absRaw = abs(raw)
                val displayDeg = if (absRaw > 90f) 180f - absRaw else absRaw // 0..90
                val near90 = displayDeg > 45f

                // Signed deviation from nearest cardinal (0° or 90°) for vial bubble & arrows
                val signedErr = if (!near90) {
                    when {
                        absRaw <= 45f -> raw
                        raw > 0f -> raw - 180f
                        else -> raw + 180f
                    }
                } else {
                    if (raw >= 0f) raw - 90f else raw + 90f
                }

                val locked = abs(signedErr) <= PRECISION_LOCK_TOLERANCE_DEG
                val target = when {
                    !locked -> LevelLockTarget.NONE
                    near90 -> LevelLockTarget.VERTICAL_90
                    else -> LevelLockTarget.HORIZONTAL_0
                }

                val committed = _uiState.updateAndGet { current ->
                    val next = current.copy(
                        displayMode = LevelDisplayMode.LINEAR_VIAL,
                        primaryAngleDeg = displayDeg,
                        linearSignedErrorDeg = signedErr,
                        flatTiltXDeg = latestRawFlatX,
                        flatTiltYDeg = latestRawFlatY,
                        isPrecisionLocked = locked,
                        lockTarget = target,
                        isNearVertical90 = near90
                    )
                    next.copy(audioCue = evaluateAudioCue(next))
                }
                pushAudioTelemetry(committed)
            }
        }
    }

    private fun wrapAngle180(deg: Float): Float {
        var r = (deg + 180f) % 360f
        if (r < 0f) r += 360f
        return r - 180f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onCleared() {
        stopListening()
        audioEngine.release()
        super.onCleared()
    }
}

fun formatSlopeValue(uiState: SpiritLevelUiState): Pair<String, String> {
    val deg = uiState.primaryAngleDeg
    return when (uiState.slopeUnit) {
        SlopeUnit.DEGREE -> {
            String.format(java.util.Locale.US, "%.1f", deg) to "°"
        }
        SlopeUnit.PERCENT -> {
            // For slope grade near 90° plumb, compute grade deviation from vertical so readout stays meaningful
            val gradeAngle = if (uiState.displayMode == LevelDisplayMode.LINEAR_VIAL && uiState.isNearVertical90) {
                abs(90f - deg)
            } else {
                deg
            }
            val pct = (tan(Math.toRadians(gradeAngle.coerceIn(0f, 84f).toDouble())) * 100.0).toFloat()
            String.format(java.util.Locale.US, "%.1f", pct) to "%"
        }
        SlopeUnit.MM_PER_M -> {
            val gradeAngle = if (uiState.displayMode == LevelDisplayMode.LINEAR_VIAL && uiState.isNearVertical90) {
                abs(90f - deg)
            } else {
                deg
            }
            val mmPerM = (tan(Math.toRadians(gradeAngle.coerceIn(0f, 84f).toDouble())) * 1000.0).toFloat()
            String.format(java.util.Locale.US, "%.0f", mmPerM) to "mm/m"
        }
    }
}
