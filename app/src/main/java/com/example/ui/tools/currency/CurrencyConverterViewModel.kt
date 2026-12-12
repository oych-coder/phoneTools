package com.example.ui.tools.currency

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.network.FrankfurterRepository
import com.example.data.preferences.ConversionPreferences
import com.example.ui.components.NumericInputEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RateSourceState {
    BUILTIN_OFFLINE,
    CACHED_OFFLINE,
    LIVE_SYNCED
}

data class CurrencyRowState(
    val info: CurrencyInfo,
    val formattedValue: String,
    val isActive: Boolean
)

data class CurrencyConverterUiState(
    val slotCodes: List<String> = ConversionPreferences.DEFAULT_CURRENCY_SLOTS,
    val activeSlotIndex: Int = 0,
    val rawInput: String = "1000",
    val isFreshFocus: Boolean = true,
    val ratesFromEur: Map<String, Double> = CurrencyCatalog.fallbackRatesFromEur,
    val rateSource: RateSourceState = RateSourceState.BUILTIN_OFFLINE,
    val apiDate: String = "",
    val updatedAtMillis: Long = 0L,
    val isRefreshing: Boolean = false,
    val errorHint: String? = null
) {
    val rows: List<CurrencyRowState>
        get() {
            val activeCode = slotCodes.getOrElse(activeSlotIndex) { "JPY" }
            val numericAmount = rawInput.toDoubleOrNull() ?: 0.0
            return slotCodes.mapIndexed { index, code ->
                val info = CurrencyCatalog.find(code)
                val isActive = index == activeSlotIndex
                val displayText = if (isActive) {
                    NumericInputEngine.formatRawInputForDisplay(rawInput)
                } else {
                    val converted = CurrencyCatalog.convertAmount(
                        amount = numericAmount,
                        fromCode = activeCode,
                        toCode = code,
                        ratesFromEur = ratesFromEur
                    )
                    CurrencyCatalog.formatConvertedCurrency(converted)
                }
                CurrencyRowState(
                    info = info,
                    formattedValue = displayText,
                    isActive = isActive
                )
            }
        }

    val rateStatusText: String
        get() {
            if (isRefreshing) return "正在同步最新汇率..."
            if (errorHint != null) return errorHint
            val timeStr = CurrencyCatalog.formatTimestamp(updatedAtMillis)
            return when (rateSource) {
                RateSourceState.LIVE_SYNCED -> {
                    val datePart = if (apiDate.isNotEmpty()) " ($apiDate)" else ""
                    "实时汇率$datePart · $timeStr"
                }
                RateSourceState.CACHED_OFFLINE -> {
                    if (timeStr.isNotEmpty()) "离线缓存汇率 · 更新于 $timeStr"
                    else "离线缓存汇率"
                }
                RateSourceState.BUILTIN_OFFLINE -> "内置基准汇率 · 点击右上角同步实时汇率"
            }
        }

    val activePairRateSummary: String
        get() {
            val primaryCode = slotCodes.getOrElse(activeSlotIndex) { "JPY" }
            val targetIndex = if (activeSlotIndex == 0) 1 else 0
            val targetCode = slotCodes.getOrElse(targetIndex) { "CNY" }
            val unitRate = CurrencyCatalog.convertAmount(1.0, primaryCode, targetCode, ratesFromEur)
            return "1 $primaryCode ≈ ${CurrencyCatalog.formatConvertedCurrency(unitRate)} $targetCode"
        }
}

class CurrencyConverterViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val AUTO_REFRESH_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }

    private val preferences = ConversionPreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(CurrencyConverterUiState())
    val uiState: StateFlow<CurrencyConverterUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val savedSlots = preferences.currencySlotsFlow.first()
            val cached = preferences.cachedExchangeRatesFlow.first()
            _uiState.update { state ->
                if (cached != null) {
                    state.copy(
                        slotCodes = savedSlots,
                        ratesFromEur = cached.ratesFromEur,
                        apiDate = cached.apiDate,
                        updatedAtMillis = cached.updatedAtMillis,
                        rateSource = RateSourceState.CACHED_OFFLINE
                    )
                } else {
                    state.copy(slotCodes = savedSlots)
                }
            }

            val now = System.currentTimeMillis()
            val shouldAutoRefresh = cached == null || (now - cached.updatedAtMillis) > AUTO_REFRESH_INTERVAL_MS
            if (shouldAutoRefresh) {
                refreshRates(isManual = false)
            }
        }
    }

    fun selectActiveRow(index: Int) {
        val current = _uiState.value
        if (index !in current.slotCodes.indices || index == current.activeSlotIndex) return

        val activeCode = current.slotCodes[current.activeSlotIndex]
        val newCode = current.slotCodes[index]
        val currentAmount = current.rawInput.toDoubleOrNull() ?: 0.0
        val converted = CurrencyCatalog.convertAmount(
            amount = currentAmount,
            fromCode = activeCode,
            toCode = newCode,
            ratesFromEur = current.ratesFromEur
        )
        val cleanNextRaw = formatForRawInput(converted)

        _uiState.update {
            it.copy(
                activeSlotIndex = index,
                rawInput = cleanNextRaw,
                isFreshFocus = true,
                errorHint = null
            )
        }
    }

    fun replaceSlotCurrency(slotIndex: Int, newCode: String) {
        val normalized = newCode.uppercase()
        val current = _uiState.value
        if (slotIndex !in current.slotCodes.indices) return
        val updatedSlots = current.slotCodes.toMutableList()
        val existingIdx = updatedSlots.indexOf(normalized)
        if (existingIdx == slotIndex) return

        if (existingIdx >= 0) {
            val previous = updatedSlots[slotIndex]
            updatedSlots[slotIndex] = normalized
            updatedSlots[existingIdx] = previous
        } else {
            updatedSlots[slotIndex] = normalized
        }

        _uiState.update { it.copy(slotCodes = updatedSlots) }
        viewModelScope.launch {
            preferences.saveCurrencySlots(updatedSlots)
        }
    }

    fun onDigit(digit: Char) {
        _uiState.update { state ->
            state.copy(
                rawInput = NumericInputEngine.appendDigit(state.rawInput, digit, state.isFreshFocus),
                isFreshFocus = false,
                errorHint = null
            )
        }
    }

    fun onDecimalPoint() {
        _uiState.update { state ->
            state.copy(
                rawInput = NumericInputEngine.appendDecimalPoint(state.rawInput, state.isFreshFocus),
                isFreshFocus = false,
                errorHint = null
            )
        }
    }

    fun onBackspace() {
        _uiState.update { state ->
            state.copy(
                rawInput = NumericInputEngine.backspace(state.rawInput),
                isFreshFocus = false,
                errorHint = null
            )
        }
    }

    fun onClear() {
        _uiState.update { state ->
            state.copy(
                rawInput = NumericInputEngine.clear(),
                isFreshFocus = false,
                errorHint = null
            )
        }
    }

    /**
     * Quick swap: swaps active slot currency with the companion slot (row 1 if active is 0, else row 0)
     * so the user immediately sees the reversed exchange pair.
     */
    fun onQuickSwap() {
        val current = _uiState.value
        val activeIdx = current.activeSlotIndex
        val targetIdx = if (activeIdx == 0) 1 else 0
        val swapped = current.slotCodes.toMutableList()
        val tmp = swapped[activeIdx]
        swapped[activeIdx] = swapped[targetIdx]
        swapped[targetIdx] = tmp

        _uiState.update { it.copy(slotCodes = swapped, errorHint = null) }
        viewModelScope.launch {
            preferences.saveCurrencySlots(swapped)
        }
    }

    fun refreshRates(isManual: Boolean = true) {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorHint = null) }
            val result = FrankfurterRepository.fetchLatestEurRates()
            result.onSuccess { snapshot ->
                preferences.saveCachedExchangeRates(
                    ratesFromEur = snapshot.ratesFromEur,
                    apiDate = snapshot.apiDate,
                    updatedAtMillis = snapshot.fetchedAtMillis
                )
                _uiState.update { state ->
                    state.copy(
                        ratesFromEur = snapshot.ratesFromEur,
                        apiDate = snapshot.apiDate,
                        updatedAtMillis = snapshot.fetchedAtMillis,
                        rateSource = RateSourceState.LIVE_SYNCED,
                        isRefreshing = false,
                        errorHint = null
                    )
                }
            }.onFailure {
                _uiState.update { state ->
                    state.copy(
                        isRefreshing = false,
                        errorHint = if (isManual) {
                            if (state.updatedAtMillis > 0L) {
                                "网络暂不可用，继续使用离线缓存汇率"
                            } else {
                                "网络暂不可用，当前使用内置基准汇率"
                            }
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    private fun formatForRawInput(value: Double): String {
        if (!value.isFinite() || value <= 0.0) return "0"
        val formatted = CurrencyCatalog.formatConvertedCurrency(value).replace(",", "")
        return if (formatted.length > 12) formatted.take(12).trimEnd('.') else formatted
    }
}
