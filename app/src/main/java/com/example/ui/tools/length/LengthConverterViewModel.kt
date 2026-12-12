package com.example.ui.tools.length

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.ConversionPreferences
import com.example.ui.components.NumericInputEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class LengthRowState(
    val unit: LengthUnit,
    val formattedValue: String,
    val isActive: Boolean
)

data class LengthConverterUiState(
    val slotCodes: List<String> = ConversionPreferences.DEFAULT_LENGTH_SLOTS,
    val activeSlotIndex: Int = 0,
    val rawInput: String = "100",
    val isFreshFocus: Boolean = true
) {
    val rows: List<LengthRowState>
        get() {
            val activeUnit = LengthUnit.fromCode(slotCodes.getOrElse(activeSlotIndex) { "mm" })
            val inputDecimal = runCatching { BigDecimal(rawInput) }.getOrDefault(BigDecimal.ZERO)
            return slotCodes.mapIndexed { index, code ->
                val unit = LengthUnit.fromCode(code)
                val isActive = index == activeSlotIndex
                val displayText = if (isActive) {
                    NumericInputEngine.formatRawInputForDisplay(rawInput)
                } else {
                    val converted = LengthMath.convert(inputDecimal, activeUnit, unit)
                    LengthMath.formatLengthValue(converted)
                }
                LengthRowState(
                    unit = unit,
                    formattedValue = displayText,
                    isActive = isActive
                )
            }
        }

    val matchedPreset: LengthPresetGroup?
        get() = LengthPresetGroup.entries.firstOrNull { preset ->
            preset.unitCodes.toSet() == slotCodes.toSet()
        }
}

class LengthConverterViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = ConversionPreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(LengthConverterUiState())
    val uiState: StateFlow<LengthConverterUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val savedSlots = preferences.lengthSlotsFlow.first()
            _uiState.update { it.copy(slotCodes = savedSlots) }
        }
    }

    fun selectActiveRow(index: Int) {
        val current = _uiState.value
        if (index !in current.slotCodes.indices || index == current.activeSlotIndex) return

        val activeUnit = LengthUnit.fromCode(current.slotCodes[current.activeSlotIndex])
        val nextUnit = LengthUnit.fromCode(current.slotCodes[index])
        val currentDecimal = runCatching { BigDecimal(current.rawInput) }.getOrDefault(BigDecimal.ZERO)
        val converted = LengthMath.convert(currentDecimal, activeUnit, nextUnit)
        val nextRaw = formatForRawInput(converted)

        _uiState.update {
            it.copy(
                activeSlotIndex = index,
                rawInput = nextRaw,
                isFreshFocus = true
            )
        }
    }

    fun replaceSlotUnit(slotIndex: Int, newUnit: LengthUnit) {
        val current = _uiState.value
        if (slotIndex !in current.slotCodes.indices) return
        val updated = current.slotCodes.toMutableList()
        val existingIdx = updated.indexOfFirst { it.equals(newUnit.code, ignoreCase = true) }
        if (existingIdx == slotIndex) return

        if (existingIdx >= 0) {
            val prev = updated[slotIndex]
            updated[slotIndex] = newUnit.code
            updated[existingIdx] = prev
        } else {
            updated[slotIndex] = newUnit.code
        }

        _uiState.update { it.copy(slotCodes = updated) }
        viewModelScope.launch {
            preferences.saveLengthSlots(updated)
        }
    }

    fun applyPreset(preset: LengthPresetGroup) {
        _uiState.update {
            it.copy(
                slotCodes = preset.unitCodes,
                activeSlotIndex = 0,
                isFreshFocus = true
            )
        }
        viewModelScope.launch {
            preferences.saveLengthSlots(preset.unitCodes)
        }
    }

    fun onDigit(digit: Char) {
        _uiState.update { state ->
            state.copy(
                rawInput = NumericInputEngine.appendDigit(state.rawInput, digit, state.isFreshFocus),
                isFreshFocus = false
            )
        }
    }

    fun onDecimalPoint() {
        _uiState.update { state ->
            state.copy(
                rawInput = NumericInputEngine.appendDecimalPoint(state.rawInput, state.isFreshFocus),
                isFreshFocus = false
            )
        }
    }

    fun onBackspace() {
        _uiState.update { state ->
            state.copy(
                rawInput = NumericInputEngine.backspace(state.rawInput),
                isFreshFocus = false
            )
        }
    }

    fun onClear() {
        _uiState.update { state ->
            state.copy(
                rawInput = NumericInputEngine.clear(),
                isFreshFocus = false
            )
        }
    }

    fun onQuickSwap() {
        val current = _uiState.value
        val activeIdx = current.activeSlotIndex
        val targetIdx = if (activeIdx == 0) 1 else 0
        val swapped = current.slotCodes.toMutableList()
        val tmp = swapped[activeIdx]
        swapped[activeIdx] = swapped[targetIdx]
        swapped[targetIdx] = tmp

        _uiState.update { it.copy(slotCodes = swapped) }
        viewModelScope.launch {
            preferences.saveLengthSlots(swapped)
        }
    }

    private fun formatForRawInput(value: BigDecimal): String {
        if (value.compareTo(BigDecimal.ZERO) <= 0) return "0"
        val formatted = LengthMath.formatLengthValue(value).replace(",", "")
        if (formatted.contains('E', ignoreCase = true)) return "0"
        return if (formatted.length > 12) formatted.take(12).trimEnd('.') else formatted
    }
}
