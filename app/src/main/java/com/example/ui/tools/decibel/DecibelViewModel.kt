package com.example.ui.tools.decibel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.CalibrationPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.sqrt

data class DecibelUiState(
    val currentDb: Float? = null,
    val minDb: Float? = null,
    val avgDb: Float? = null,
    val maxDb: Float? = null,
    val calibrationOffsetDb: Float = CalibrationPreferences.DEFAULT_DECIBEL_OFFSET_DB,
    val waveformSamples: List<Float> = emptyList(),
    val isListening: Boolean = false,
    val audioError: String? = null
) {
    val isOverThreshold: Boolean
        get() = (currentDb ?: 0f) >= 85f

    val acousticHint: String
        get() {
            val db = currentDb ?: return "等待麦克风采样"
            return when {
                db >= 85f -> "高分贝警示 · 建议佩戴听力防护"
                db >= 70f -> "环境嘈杂 · 交通/机械噪声水平"
                db >= 50f -> "正常交谈 · 室内办公或对话水平"
                db >= 35f -> "较为安静 · 图书馆/卧室环境"
                else -> "极度安静 · 接近静音本底"
            }
        }
}

class DecibelViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = CalibrationPreferences(appContext)

    private val _uiState = MutableStateFlow(DecibelUiState())
    val uiState: StateFlow<DecibelUiState> = _uiState.asStateFlow()

    @Volatile
    private var currentOffsetDb: Float = CalibrationPreferences.DEFAULT_DECIBEL_OFFSET_DB

    private val audioLock = Any()
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var sampleSum: Double = 0.0
    private var sampleCount: Long = 0L
    private var smoothedDb: Float? = null

    companion object {
        const val WARNING_THRESHOLD_DB = 85f
        private const val REFERENCE_SPL_DB = 94.0
        private const val SMOOTHING_ALPHA = 0.28f
        private const val MAX_WAVEFORM_POINTS = 72
    }

    init {
        viewModelScope.launch {
            preferences.decibelOffsetDbFlow.collect { savedOffset ->
                currentOffsetDb = savedOffset
                _uiState.update { it.copy(calibrationOffsetDb = savedOffset) }
            }
        }
    }

    fun startListening() {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        if (captureJob?.isActive == true) return

        captureJob = viewModelScope.launch(Dispatchers.IO) {
            val record = createAudioRecordSafely()
            if (record == null) {
                _uiState.update {
                    it.copy(
                        isListening = false,
                        audioError = "麦克风初始化失败，可能正被其他应用占用"
                    )
                }
                return@launch
            }

            synchronized(audioLock) {
                if (!isActive) {
                    releaseAudioRecord(record)
                    return@launch
                }
                audioRecord = record
            }

            val bufferSize = 2048
            val pcmBuffer = ShortArray(bufferSize)

            try {
                record.startRecording()
                _uiState.update { it.copy(isListening = true, audioError = null) }

                while (isActive) {
                    val readCount = record.read(pcmBuffer, 0, pcmBuffer.size)
                    if (readCount > 0) {
                        var sumSquares = 0.0
                        for (i in 0 until readCount) {
                            val sample = pcmBuffer[i].toDouble()
                            sumSquares += sample * sample
                        }
                        val rms = sqrt(sumSquares / readCount).coerceAtLeast(1.0)
                        val dbfs = 20.0 * log10(rms / 32767.0)
                        val rawSpl = (dbfs + REFERENCE_SPL_DB + currentOffsetDb).toFloat().coerceIn(18f, 125f)

                        val filtered = smoothedDb?.let { prev ->
                            prev + SMOOTHING_ALPHA * (rawSpl - prev)
                        } ?: rawSpl
                        smoothedDb = filtered

                        sampleSum += filtered
                        sampleCount++
                        val avg = (sampleSum / sampleCount).toFloat()

                        _uiState.update { state ->
                            val nextMin = state.minDb?.let { minOf(it, filtered) } ?: filtered
                            val nextMax = state.maxDb?.let { maxOf(it, filtered) } ?: filtered
                            state.copy(
                                currentDb = filtered,
                                minDb = nextMin,
                                avgDb = avg,
                                maxDb = nextMax,
                                waveformSamples = (state.waveformSamples + filtered).takeLast(MAX_WAVEFORM_POINTS),
                                isListening = true
                            )
                        }
                    } else if (readCount < 0) {
                        break
                    }
                }
            } catch (_: SecurityException) {
                _uiState.update { it.copy(isListening = false, audioError = "缺少麦克风录制权限") }
            } catch (_: IllegalStateException) {
                if (isActive) {
                    _uiState.update { it.copy(isListening = false, audioError = "音频采集已中断") }
                }
            } finally {
                val toRelease = synchronized(audioLock) {
                    if (audioRecord === record) {
                        audioRecord = null
                        record
                    } else {
                        null
                    }
                }
                toRelease?.let { releaseAudioRecord(it) }
            }
        }
    }

    fun stopListening() {
        captureJob?.cancel()
        captureJob = null
        val toRelease = synchronized(audioLock) {
            val current = audioRecord
            audioRecord = null
            current
        }
        toRelease?.let { releaseAudioRecord(it) }
        _uiState.update { it.copy(isListening = false) }
    }

    fun resetStats() {
        sampleSum = 0.0
        sampleCount = 0L
        val current = smoothedDb
        _uiState.update {
            it.copy(
                minDb = current,
                avgDb = current,
                maxDb = current,
                waveformSamples = current?.let { c -> listOf(c) } ?: emptyList()
            )
        }
    }

    fun updateCalibrationOffset(offsetDb: Float) {
        val clamped = offsetDb.coerceIn(
            CalibrationPreferences.MIN_DECIBEL_OFFSET_DB,
            CalibrationPreferences.MAX_DECIBEL_OFFSET_DB
        )
        currentOffsetDb = clamped
        _uiState.update { it.copy(calibrationOffsetDb = clamped) }
        viewModelScope.launch {
            preferences.saveDecibelOffsetDb(clamped)
        }
    }

    fun stepCalibrationOffset(delta: Float) {
        updateCalibrationOffset(currentOffsetDb + delta)
    }

    fun resetCalibrationOffset() {
        updateCalibrationOffset(CalibrationPreferences.DEFAULT_DECIBEL_OFFSET_DB)
    }

    private fun createAudioRecordSafely(): AudioRecord? {
        val candidateRates = intArrayOf(44100, 16000, 8000)
        for (rate in candidateRates) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf == AudioRecord.ERROR || minBuf == AudioRecord.ERROR_BAD_VALUE) continue
            try {
                val record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf * 2, 4096)
                )
                if (record.state == AudioRecord.STATE_INITIALIZED) {
                    return record
                }
                record.release()
            } catch (_: SecurityException) {
                return null
            } catch (_: IllegalArgumentException) {
                continue
            }
        }
        return null
    }

    private fun releaseAudioRecord(record: AudioRecord) {
        try {
            if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                record.stop()
            }
        } catch (_: IllegalStateException) {
            // Ignore already-stopped state
        } finally {
            try {
                record.release()
            } catch (_: Exception) {
                // Safe release
            }
        }
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
