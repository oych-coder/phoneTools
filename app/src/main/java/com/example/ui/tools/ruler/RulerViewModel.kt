package com.example.ui.tools.ruler

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.CalibrationPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

data class RulerUiState(
    val calibrationFactor: Float = CalibrationPreferences.DEFAULT_RULER_SCALE_FACTOR,
    val baseYdpi: Float = 400f,
    val baseXdpi: Float = 400f,
    val isCalibrationMode: Boolean = false,
    val cursorTopFraction: Float = 0.22f,
    val cursorBottomFraction: Float = 0.62f
) {
    val effectiveYdpi: Float
        get() = baseYdpi * calibrationFactor

    val effectiveXdpi: Float
        get() = baseXdpi * calibrationFactor

    val pixelsPerMm: Float
        get() = effectiveYdpi / 25.4f

    val pixelsPerInch: Float
        get() = effectiveYdpi

    val pixelsPerMmX: Float
        get() = effectiveXdpi / 25.4f

    val pixelsPerInchX: Float
        get() = effectiveXdpi

    fun distanceMm(canvasHeightPx: Float): Float {
        if (canvasHeightPx <= 0f || pixelsPerMm <= 0f) return 0f
        val deltaPx = abs(cursorBottomFraction - cursorTopFraction) * canvasHeightPx
        return deltaPx / pixelsPerMm
    }

    fun distanceMmHorizontal(canvasWidthPx: Float): Float {
        if (canvasWidthPx <= 0f || pixelsPerMmX <= 0f) return 0f
        val deltaPx = abs(cursorBottomFraction - cursorTopFraction) * canvasWidthPx
        return deltaPx / pixelsPerMmX
    }
}

class RulerViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = CalibrationPreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(
        RulerUiState(
            baseYdpi = application.resources.displayMetrics.ydpi.takeIf { it > 0f } ?: 400f,
            baseXdpi = application.resources.displayMetrics.xdpi.takeIf { it > 0f } ?: 400f
        )
    )
    val uiState: StateFlow<RulerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.rulerScaleFactorFlow.collect { savedFactor ->
                _uiState.update { it.copy(calibrationFactor = savedFactor) }
            }
        }
    }

    fun toggleCalibrationMode(open: Boolean) {
        _uiState.update { it.copy(isCalibrationMode = open) }
    }

    fun updateCalibrationFactor(newFactor: Float) {
        val clamped = newFactor.coerceIn(
            CalibrationPreferences.MIN_RULER_SCALE_FACTOR,
            CalibrationPreferences.MAX_RULER_SCALE_FACTOR
        )
        _uiState.update { it.copy(calibrationFactor = clamped) }
        viewModelScope.launch {
            preferences.saveRulerScaleFactor(clamped)
        }
    }

    fun stepCalibrationFactor(delta: Float) {
        updateCalibrationFactor(_uiState.value.calibrationFactor + delta)
    }

    fun resetCalibration() {
        updateCalibrationFactor(CalibrationPreferences.DEFAULT_RULER_SCALE_FACTOR)
    }

    fun updateCursorTop(fraction: Float) {
        _uiState.update { it.copy(cursorTopFraction = fraction.coerceIn(0.02f, 0.98f)) }
    }

    fun updateCursorBottom(fraction: Float) {
        _uiState.update { it.copy(cursorBottomFraction = fraction.coerceIn(0.02f, 0.98f)) }
    }

    fun resetCursors() {
        _uiState.update {
            it.copy(
                cursorTopFraction = 0.22f,
                cursorBottomFraction = 0.62f
            )
        }
    }
}
