package com.example.ui.tools.radix

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.BarcodeFavoriteRecord
import com.example.data.preferences.ConversionPreferences
import com.google.mlkit.vision.barcode.common.Barcode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class BarcodeWorkspaceMode {
    SCAN,
    GENERATE
}

data class ScannedBarcodeResult(
    val rawValue: String,
    val formatLabel: String,
    val mlKitFormat: Int,
    val suggestedGenerateFormat: CodeFormatOption
)

data class BarcodeUiState(
    val activeMode: BarcodeWorkspaceMode = BarcodeWorkspaceMode.SCAN,
    val scannedResult: ScannedBarcodeResult? = null,
    val isScanningPaused: Boolean = false,
    val scanFeedbackMessage: String? = null,
    val content: String = BarcodeGenerator.SAMPLE_EAN13,
    val selectedFormat: CodeFormatOption = CodeFormatOption.QR_CODE,
    val renderResult: BarcodeRenderResult = BarcodeGenerator.generate(
        BarcodeGenerator.SAMPLE_EAN13,
        CodeFormatOption.QR_CODE
    ),
    val favorites: List<BarcodeFavoriteRecord> = emptyList(),
    val statusNotice: String? = null
) {
    val isCurrentFavorited: Boolean
        get() = favorites.any {
            it.content == content.trim() && it.formatName == selectedFormat.name
        }
}

class BarcodeViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = ConversionPreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(BarcodeUiState())
    val uiState: StateFlow<BarcodeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.barcodeFavoritesFlow.collect { saved ->
                _uiState.update { it.copy(favorites = saved) }
            }
        }
    }

    fun selectWorkspaceMode(mode: BarcodeWorkspaceMode) {
        _uiState.update { state ->
            if (state.activeMode == mode) {
                state
            } else {
                state.copy(
                    activeMode = mode,
                    scannedResult = if (mode == BarcodeWorkspaceMode.GENERATE) null else state.scannedResult,
                    isScanningPaused = if (mode == BarcodeWorkspaceMode.SCAN) false else state.isScanningPaused,
                    scanFeedbackMessage = null
                )
            }
        }
    }

    fun onBarcodeDetected(rawValue: String, mlKitFormat: Int) {
        val cleaned = rawValue.ifBlank { return }
        _uiState.update { state ->
            if (state.isScanningPaused && state.scannedResult != null) {
                state
            } else {
                state.copy(
                    scannedResult = ScannedBarcodeResult(
                        rawValue = cleaned,
                        formatLabel = mlKitFormatDisplayName(mlKitFormat),
                        mlKitFormat = mlKitFormat,
                        suggestedGenerateFormat = mapMlKitFormatToGenerateFormat(mlKitFormat, cleaned)
                    ),
                    isScanningPaused = true,
                    scanFeedbackMessage = null
                )
            }
        }
    }

    fun resumeScanning() {
        _uiState.update {
            it.copy(
                scannedResult = null,
                isScanningPaused = false
            )
        }
    }

    fun showScanFeedback(message: String) {
        _uiState.update { it.copy(scanFeedbackMessage = message) }
    }

    fun clearScanFeedback() {
        _uiState.update { it.copy(scanFeedbackMessage = null) }
    }

    fun transferScannedToGenerate(result: ScannedBarcodeResult) {
        val targetFormat = result.suggestedGenerateFormat
        val targetContent = result.rawValue
        _uiState.update {
            it.copy(
                activeMode = BarcodeWorkspaceMode.GENERATE,
                scannedResult = null,
                isScanningPaused = false,
                scanFeedbackMessage = null,
                content = targetContent,
                selectedFormat = targetFormat,
                statusNotice = null
            )
        }
        regenerateAsync(targetContent, targetFormat)
    }

    fun selectFormat(format: CodeFormatOption) {
        val currentContent = _uiState.value.content
        _uiState.update { it.copy(selectedFormat = format, statusNotice = null) }
        regenerateAsync(currentContent, format)
    }

    fun updateContent(newContent: String) {
        val currentFormat = _uiState.value.selectedFormat
        _uiState.update { it.copy(content = newContent, statusNotice = null) }
        regenerateAsync(newContent, currentFormat)
    }

    fun applyFavorite(record: BarcodeFavoriteRecord) {
        val format = CodeFormatOption.fromNameOrDefault(record.formatName)
        _uiState.update {
            it.copy(
                content = record.content,
                selectedFormat = format,
                statusNotice = null
            )
        }
        regenerateAsync(record.content, format)
    }

    fun saveCurrentToFavorites() {
        val current = _uiState.value
        val trimmed = current.content.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(statusNotice = "内容为空，无法收藏") }
            return
        }
        val existing = current.favorites
        if (existing.any { it.content == trimmed && it.formatName == current.selectedFormat.name }) {
            _uiState.update { it.copy(statusNotice = "该条常用码已在收藏夹中") }
            return
        }
        if (existing.size >= ConversionPreferences.MAX_BARCODE_FAVORITES) {
            _uiState.update {
                it.copy(statusNotice = "最多收藏 ${ConversionPreferences.MAX_BARCODE_FAVORITES} 条常用码，请先删除旧记录")
            }
            return
        }
        val newRecord = BarcodeFavoriteRecord(
            id = UUID.randomUUID().toString(),
            content = trimmed,
            formatName = current.selectedFormat.name,
            savedAtMillis = System.currentTimeMillis()
        )
        viewModelScope.launch {
            preferences.saveBarcodeFavorites(listOf(newRecord) + existing)
            _uiState.update { it.copy(statusNotice = "已加入常用码收藏") }
        }
    }

    fun deleteFavorite(id: String) {
        val updated = _uiState.value.favorites.filterNot { it.id == id }
        viewModelScope.launch {
            preferences.saveBarcodeFavorites(updated)
            _uiState.update { it.copy(statusNotice = null) }
        }
    }

    fun clearStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    private fun regenerateAsync(content: String, format: CodeFormatOption) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                BarcodeGenerator.generate(content, format)
            }
            _uiState.update { state ->
                if (state.content == content && state.selectedFormat == format) {
                    state.copy(renderResult = result)
                } else {
                    state
                }
            }
        }
    }

    companion object {
        fun mlKitFormatDisplayName(format: Int): String = when (format) {
            Barcode.FORMAT_QR_CODE -> "QR Code"
            Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
            Barcode.FORMAT_CODE_128 -> "Code 128"
            Barcode.FORMAT_CODE_39 -> "Code 39"
            Barcode.FORMAT_CODE_93 -> "Code 93"
            Barcode.FORMAT_CODABAR -> "Codabar"
            Barcode.FORMAT_EAN_13 -> "EAN-13"
            Barcode.FORMAT_EAN_8 -> "EAN-8"
            Barcode.FORMAT_UPC_A -> "UPC-A"
            Barcode.FORMAT_UPC_E -> "UPC-E"
            Barcode.FORMAT_ITF -> "ITF"
            Barcode.FORMAT_PDF417 -> "PDF417"
            Barcode.FORMAT_AZTEC -> "Aztec"
            else -> "通用条码"
        }

        fun mapMlKitFormatToGenerateFormat(format: Int, content: String): CodeFormatOption {
            val trimmed = content.trim()
            val isAscii1D = trimmed.isNotEmpty() && trimmed.length <= 80 && trimmed.all { it.code in 32..126 }
            return when (format) {
                Barcode.FORMAT_DATA_MATRIX -> {
                    if (trimmed.all { it.code <= 255 } && trimmed.length <= 500) {
                        CodeFormatOption.DATA_MATRIX
                    } else {
                        CodeFormatOption.QR_CODE
                    }
                }
                Barcode.FORMAT_EAN_13 -> {
                    if (trimmed.length in 12..13 && trimmed.all { it in '0'..'9' }) {
                        CodeFormatOption.EAN_13
                    } else if (isAscii1D) {
                        CodeFormatOption.CODE_128
                    } else {
                        CodeFormatOption.QR_CODE
                    }
                }
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_CODE_93,
                Barcode.FORMAT_CODABAR,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_ITF -> {
                    if (isAscii1D) CodeFormatOption.CODE_128 else CodeFormatOption.QR_CODE
                }
                else -> CodeFormatOption.QR_CODE
            }
        }
    }
}
