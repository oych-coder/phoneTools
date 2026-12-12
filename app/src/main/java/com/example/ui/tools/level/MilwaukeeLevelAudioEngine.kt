package com.example.ui.tools.level

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Acoustic guidance zones faithfully reproducing Milwaukee REDSTICK™ Digital Levels:
 * - Silent outside ±10° of target (0°, 90°, or ZERO/PIN custom reference)
 * - Gentle approach pips in 5°..10°, with a distinct cadence jump upon entering ±5° accelerating
 *   into high-frequency rapid-fire single pips ("di-di-di-di...") immediately outside lock tolerance
 * - Single-axis directional dual pitch (lower pitch on negative side, higher on positive side)
 * - Instant stop of rapid pips upon entering ±0.2° tolerance, switching to a crisp ascending
 *   two-tone piezo chime ("di-deng": C7 2093 Hz -> F7 2794 Hz), identical to the sound-on ready chime
 * - Sustained hold in tolerance repeats the ascending "di-deng" chime every ~2.0 seconds instead of
 *   a harsh continuous whine, with tight exit hysteresis synced to visual lock state
 */
enum class LevelAudioZone {
    SILENT,
    APPROACH_LOW_PITCH,
    APPROACH_HIGH_PITCH,
    APPROACH_RADIAL,
    ON_TARGET_DOUBLE_BEEP
}

data class LevelAudioCue(
    val zone: LevelAudioZone = LevelAudioZone.SILENT,
    val frequencyHz: Int = 0,
    val cadenceMs: Int = 0
)

/**
 * Real-time, click-free 44.1 kHz PCM AudioTrack synthesizer for Milwaukee-style level guidance.
 * Uses generation-isolated daemon threads strictly while sound is enabled, unheld, and active.
 */
class MilwaukeeLevelAudioEngine {

    private data class TelemetrySnapshot(
        val displayMode: LevelDisplayMode = LevelDisplayMode.FLAT_BULLSEYE,
        val primaryAngleDeg: Float = 90f,
        val linearSignedErrorDeg: Float = 90f,
        val isPrecisionLocked: Boolean = false,
        val isActive: Boolean = false
    )

    @Volatile
    private var snapshot = TelemetrySnapshot()

    private val generationCounter = AtomicLong(0L)
    private val audioHardwareLock = Any()

    @Volatile
    private var activeGeneration = 0L
    private var audioThread: Thread? = null

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val CHUNK_SAMPLES = 512 // ~11.6 ms frame for crisp low-latency cadence tracking

        const val AUDIO_CAPTURE_RANGE_DEG = 10.0f
        const val AUDIO_RAPID_ZONE_DEG = 5.0f
        // Tight exit hysteresis prevents micro-chatter at 0.20° while staying synced with visual lock
        private const val LOCK_EXIT_HYSTERESIS_DEG = 0.25f

        // Crisp high-frequency industrial piezo approach tones
        const val FREQ_LOW_SIDE_HZ = 1661.2      // G#6 — negative / left side low
        const val FREQ_RADIAL_HZ = 1864.7        // A#6 — 360° flat bullseye radial approach
        const val FREQ_HIGH_SIDE_HZ = 2093.0     // C7  — positive / right side low (distinct shift across 0°/90°)

        // Crisp ascending two-tone confirmation chime ("di-deng"): rising perfect 4th (C7 -> F7)
        const val FREQ_CHIME_LOW_HZ = 2093.0     // C7 — first note ("滴")
        const val FREQ_CHIME_HIGH_HZ = 2793.8    // F7 — second note ("噔")

        // Crisp buzzer timing for ascending "di-deng" & ~2.0 s repeat cycle while held on target
        const val CHIME_NOTE1_MS = 68.0
        const val CHIME_GAP_MS = 45.0
        const val CHIME_NOTE2_MS = 92.0
        private const val CHIME_NOTE2_START_MS = CHIME_NOTE1_MS + CHIME_GAP_MS
        private const val CHIME_TOTAL_MS = CHIME_NOTE2_START_MS + CHIME_NOTE2_MS
        private const val LOCK_ENTRY_MUTE_MS = 14.0
        private const val READY_TO_LOCK_GAP_MS = 55.0
        const val LOCK_REPEAT_INTERVAL_MS = 2000.0

        private const val PULSE_AMPLITUDE = 0.46
        private const val CHIME_AMPLITUDE = 0.48

        /**
         * Analytical pitch-locked buzzer envelope for the ascending "di-deng" chime (C7 -> F7).
         * Both notes hold full crisp piezo presence with clean 2.5 ms attack and 7–8 ms raised-cosine
         * release tails (zero clicks, zero pitch-bend chirp, zero soft bell fade).
         */
        private fun evaluateChimeEnvelope(tMs: Double): Pair<Double, Double> {
            return when {
                tMs < 0.0 -> 0.0 to FREQ_CHIME_LOW_HZ
                tMs < CHIME_NOTE1_MS -> {
                    val releaseMs = 7.0
                    val env = when {
                        tMs < 2.5 -> tMs / 2.5
                        tMs <= CHIME_NOTE1_MS - releaseMs -> 1.0
                        else -> {
                            val d = ((tMs - (CHIME_NOTE1_MS - releaseMs)) / releaseMs).coerceIn(0.0, 1.0)
                            0.5 * (1.0 + cos(PI * d))
                        }
                    }
                    (CHIME_AMPLITUDE * env) to FREQ_CHIME_LOW_HZ
                }
                tMs < CHIME_NOTE2_START_MS -> 0.0 to FREQ_CHIME_HIGH_HZ
                tMs < CHIME_TOTAL_MS -> {
                    val u = tMs - CHIME_NOTE2_START_MS
                    val releaseMs = 8.0
                    val env = when {
                        u < 2.5 -> u / 2.5
                        u <= CHIME_NOTE2_MS - releaseMs -> 1.0
                        else -> {
                            val d = ((u - (CHIME_NOTE2_MS - releaseMs)) / releaseMs).coerceIn(0.0, 1.0)
                            0.5 * (1.0 + cos(PI * d))
                        }
                    }
                    (CHIME_AMPLITUDE * env) to FREQ_CHIME_HIGH_HZ
                }
                else -> 0.0 to FREQ_CHIME_LOW_HZ
            }
        }

        /**
         * Pure evaluation function shared between the DSP loop and UI state so visual telemetry
         * and audio output remain 100% synchronized.
         */
        fun evaluateCue(
            displayMode: LevelDisplayMode,
            primaryAngleDeg: Float,
            linearSignedErrorDeg: Float,
            isPrecisionLocked: Boolean,
            isSoundEnabled: Boolean,
            isHeld: Boolean,
            isListening: Boolean
        ): LevelAudioCue {
            if (!isSoundEnabled || isHeld || !isListening) {
                return LevelAudioCue(LevelAudioZone.SILENT, 0, 0)
            }

            if (isPrecisionLocked) {
                return LevelAudioCue(
                    zone = LevelAudioZone.ON_TARGET_DOUBLE_BEEP,
                    frequencyHz = FREQ_CHIME_HIGH_HZ.toInt(),
                    cadenceMs = LOCK_REPEAT_INTERVAL_MS.toInt()
                )
            }

            val absErr = if (displayMode == LevelDisplayMode.FLAT_BULLSEYE) {
                abs(primaryAngleDeg)
            } else {
                abs(linearSignedErrorDeg)
            }

            if (absErr > AUDIO_CAPTURE_RANGE_DEG) {
                return LevelAudioCue(LevelAudioZone.SILENT, 0, 0)
            }

            val cadenceMs = computeCadenceMs(absErr).toInt()
            return when {
                displayMode == LevelDisplayMode.FLAT_BULLSEYE -> LevelAudioCue(
                    zone = LevelAudioZone.APPROACH_RADIAL,
                    frequencyHz = FREQ_RADIAL_HZ.toInt(),
                    cadenceMs = cadenceMs
                )
                linearSignedErrorDeg < 0f -> LevelAudioCue(
                    zone = LevelAudioZone.APPROACH_LOW_PITCH,
                    frequencyHz = FREQ_LOW_SIDE_HZ.toInt(),
                    cadenceMs = cadenceMs
                )
                else -> LevelAudioCue(
                    zone = LevelAudioZone.APPROACH_HIGH_PITCH,
                    frequencyHz = FREQ_HIGH_SIDE_HZ.toInt(),
                    cadenceMs = cadenceMs
                )
            }
        }

        internal fun computeCadenceMs(absErrDeg: Float): Double {
            val clamped = absErrDeg.coerceIn(
                SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG,
                AUDIO_CAPTURE_RANGE_DEG
            )
            return if (clamped > AUDIO_RAPID_ZONE_DEG) {
                // Outer approach zone (5°..10°): slow heads-up cadence (440 ms .. 560 ms)
                val t = (clamped - AUDIO_RAPID_ZONE_DEG) / (AUDIO_CAPTURE_RANGE_DEG - AUDIO_RAPID_ZONE_DEG)
                440.0 + t * 120.0
            } else {
                // Inner ±5° Milwaukee zone: distinct speed-up at 5° (300 ms) ramping steeply to
                // rapid-fire single pips (65 ms, ~15 Hz "di-di-di-di...") right outside tolerance
                val span = (AUDIO_RAPID_ZONE_DEG - SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG)
                    .coerceAtLeast(0.1f)
                val t = ((clamped - SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG) / span)
                    .coerceIn(0f, 1f)
                65.0 + t.toDouble().pow(0.68) * 235.0
            }
        }
    }

    fun updateTelemetry(
        displayMode: LevelDisplayMode,
        primaryAngleDeg: Float,
        linearSignedErrorDeg: Float,
        isPrecisionLocked: Boolean,
        isSoundEnabled: Boolean,
        isHeld: Boolean,
        isListening: Boolean,
        playReadyChimeOnStart: Boolean = false
    ) {
        val shouldRun = isSoundEnabled && !isHeld && isListening
        snapshot = TelemetrySnapshot(
            displayMode = displayMode,
            primaryAngleDeg = primaryAngleDeg,
            linearSignedErrorDeg = linearSignedErrorDeg,
            isPrecisionLocked = isPrecisionLocked,
            isActive = shouldRun
        )
        if (shouldRun) {
            startIfNeeded(playReadyChime = playReadyChimeOnStart)
        } else {
            stop()
        }
    }

    @Synchronized
    private fun startIfNeeded(playReadyChime: Boolean) {
        if (activeGeneration != 0L && audioThread?.isAlive == true) return
        val myGeneration = generationCounter.incrementAndGet()
        activeGeneration = myGeneration
        val thread = Thread(
            { renderLoop(myGeneration, playReadyChime) },
            "MilwaukeeLevelAudio-$myGeneration"
        ).apply {
            isDaemon = true
        }
        audioThread = thread
        thread.start()
    }

    @Synchronized
    fun stop() {
        activeGeneration = 0L
        audioThread?.interrupt()
        audioThread = null
    }

    fun release() {
        stop()
    }

    private fun createAudioTrack(bufferSizeBytes: Int): AudioTrack? {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        // Prefer low-latency FastMixer track; gracefully fall back to standard track if slots are busy
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val lowLatency = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferSizeBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build()
                if (lowLatency.state == AudioTrack.STATE_INITIALIZED) {
                    return lowLatency
                }
                lowLatency.release()
            } catch (_: Exception) {
                // Fall through to standard-mode AudioTrack
            }
        }

        return try {
            val standard = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSizeBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (standard.state == AudioTrack.STATE_INITIALIZED) {
                standard
            } else {
                standard.release()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun renderLoop(myGeneration: Long, playReadyChime: Boolean) {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        } catch (_: Exception) {
            // Ignore priority elevation restrictions
        }

        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufBytes <= 0) {
            clearGenerationIfCurrent(myGeneration)
            return
        }

        val bufferSizeBytes = maxOf(minBufBytes, CHUNK_SAMPLES * 2 * 2)

        // Serialize hardware AudioTrack lifecycle so a restarted thread never races an exiting thread's release()
        synchronized(audioHardwareLock) {
            if (activeGeneration != myGeneration || Thread.currentThread().isInterrupted) {
                return
            }

            val track = createAudioTrack(bufferSizeBytes)
            if (track == null) {
                clearGenerationIfCurrent(myGeneration)
                return
            }

            val pcmBuffer = ShortArray(CHUNK_SAMPLES)
            var phase = 0.0
            var approachGain = 0.0
            var activeApproachFreq = FREQ_RADIAL_HZ
            var approachCycleMs = 0.0
            var isLockedLatched = false
            var lockCycleElapsedMs = 0.0
            var lockEntryMuteRemainingMs = 0.0
            var wasInCaptureZone = false

            // Capture whether device was already locked at the moment sound was toggled ON
            val initialSnap = snapshot
            val initialAbsErr = if (initialSnap.displayMode == LevelDisplayMode.FLAT_BULLSEYE) {
                abs(initialSnap.primaryAngleDeg)
            } else {
                abs(initialSnap.linearSignedErrorDeg)
            }
            val wasLockedAtReadyStart = initialSnap.isPrecisionLocked ||
                initialAbsErr <= SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG

            // When user toggles audio ON, emit the identical ascending "di-deng" ready chime once atomically
            var playingReadyChime = playReadyChime
            var readyChimeElapsedMs = 0.0

            val twoPiOverSr = (2.0 * PI) / SAMPLE_RATE
            val sampleDurationMs = 1000.0 / SAMPLE_RATE
            // Crisp 2.5 ms attack / 5.5 ms release envelope for rapid single pips
            val approachAttackStep = 1.0 / (0.0025 * SAMPLE_RATE)
            val approachReleaseStep = 1.0 / (0.0055 * SAMPLE_RATE)

            try {
                track.play()

                while (activeGeneration == myGeneration && !Thread.currentThread().isInterrupted) {
                    val snap = snapshot
                    if (!snap.isActive) break

                    val absErr = if (snap.displayMode == LevelDisplayMode.FLAT_BULLSEYE) {
                        abs(snap.primaryAngleDeg)
                    } else {
                        abs(snap.linearSignedErrorDeg)
                    }

                    val inLockTolerance = snap.isPrecisionLocked ||
                        absErr <= SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG

                    if (!playingReadyChime) {
                        val lockChimeInFlight = isLockedLatched &&
                            (lockEntryMuteRemainingMs > 0.0 || lockCycleElapsedMs < CHIME_TOTAL_MS)

                        if (!isLockedLatched && inLockTolerance) {
                            // Instant transition from rapid single pips into ascending "di-deng" chime
                            isLockedLatched = true
                            lockCycleElapsedMs = 0.0
                            approachCycleMs = 0.0
                            lockEntryMuteRemainingMs = if (approachGain > 0.002) LOCK_ENTRY_MUTE_MS else 0.0
                            if (lockEntryMuteRemainingMs == 0.0) {
                                phase = 0.0
                            }
                        } else if (isLockedLatched && !lockChimeInFlight &&
                            !snap.isPrecisionLocked && absErr >= LOCK_EXIT_HYSTERESIS_DEG
                        ) {
                            // Exit locked 2.0 s loop once outside tight hysteresis so audio matches visual state
                            isLockedLatched = false
                            approachCycleMs = 0.0
                            approachGain = 0.0
                            phase = 0.0
                        }
                    }

                    val inCaptureZone = absErr <= AUDIO_CAPTURE_RANGE_DEG
                    if (!isLockedLatched && !playingReadyChime) {
                        if (inCaptureZone && !wasInCaptureZone) {
                            approachCycleMs = 0.0
                        }
                        wasInCaptureZone = inCaptureZone
                    } else {
                        wasInCaptureZone = true
                    }

                    val desiredApproachFreq = when {
                        snap.displayMode == LevelDisplayMode.FLAT_BULLSEYE -> FREQ_RADIAL_HZ
                        snap.linearSignedErrorDeg < 0f -> FREQ_LOW_SIDE_HZ
                        else -> FREQ_HIGH_SIDE_HZ
                    }

                    val cadenceMs = if (!isLockedLatched && !playingReadyChime && inCaptureZone) {
                        computeCadenceMs(absErr)
                    } else {
                        500.0
                    }

                    // Keep single pips crisp and distinct even at maximum 65 ms rapid-fire cadence
                    val pulseWidthMs = if (!isLockedLatched && !playingReadyChime && inCaptureZone) {
                        if (absErr > AUDIO_RAPID_ZONE_DEG) {
                            48.0
                        } else {
                            val norm = ((absErr - SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG) /
                                (AUDIO_RAPID_ZONE_DEG - SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG))
                                .coerceIn(0f, 1f)
                            26.0 + norm * 18.0
                        }
                    } else {
                        44.0
                    }

                    for (i in 0 until CHUNK_SAMPLES) {
                        var sampleGain = 0.0
                        var sampleFreq = FREQ_CHIME_LOW_HZ

                        if (playingReadyChime) {
                            val (chimeGain, chimeFreq) = evaluateChimeEnvelope(readyChimeElapsedMs)
                            sampleGain = chimeGain
                            sampleFreq = chimeFreq
                            readyChimeElapsedMs += sampleDurationMs
                            if (readyChimeElapsedMs >= CHIME_TOTAL_MS) {
                                playingReadyChime = false
                                phase = 0.0
                                approachGain = 0.0
                                approachCycleMs = 0.0
                                if (inLockTolerance) {
                                    isLockedLatched = true
                                    if (wasLockedAtReadyStart) {
                                        // Ready chime doubles as initial lock chime -> next repeat at 2.0 s
                                        lockCycleElapsedMs = CHIME_TOTAL_MS
                                        lockEntryMuteRemainingMs = 0.0
                                    } else {
                                        // Entered lock mid-ready-chime -> brief gap then play distinct lock "di-deng"
                                        lockCycleElapsedMs = 0.0
                                        lockEntryMuteRemainingMs = READY_TO_LOCK_GAP_MS
                                    }
                                }
                            }
                        } else if (isLockedLatched) {
                            if (lockEntryMuteRemainingMs > 0.0) {
                                // Smoothly cut any trailing approach pip at its original pitch, then hold brief gap
                                if (approachGain > 0.0) {
                                    approachGain = (approachGain - approachReleaseStep).coerceAtLeast(0.0)
                                }
                                sampleGain = approachGain
                                sampleFreq = activeApproachFreq
                                lockEntryMuteRemainingMs -= sampleDurationMs
                                if (lockEntryMuteRemainingMs <= 0.0) {
                                    lockEntryMuteRemainingMs = 0.0
                                    approachGain = 0.0
                                    phase = 0.0
                                }
                            } else {
                                val (chimeGain, chimeFreq) = evaluateChimeEnvelope(lockCycleElapsedMs)
                                sampleGain = chimeGain
                                sampleFreq = chimeFreq
                                lockCycleElapsedMs += sampleDurationMs
                                if (lockCycleElapsedMs >= LOCK_REPEAT_INTERVAL_MS) {
                                    if (inLockTolerance) {
                                        // Still stably within tolerance -> repeat ascending "di-deng" every ~2.0 s
                                        lockCycleElapsedMs -= LOCK_REPEAT_INTERVAL_MS
                                        phase = 0.0
                                    } else {
                                        // No longer within tolerance at repeat boundary -> exit lock cleanly
                                        isLockedLatched = false
                                        lockCycleElapsedMs = 0.0
                                        approachCycleMs = 0.0
                                        phase = 0.0
                                    }
                                }
                            }
                        } else {
                            val targetApproachGain = if (inCaptureZone) {
                                val on = approachCycleMs < pulseWidthMs
                                approachCycleMs += sampleDurationMs
                                if (approachCycleMs >= cadenceMs) {
                                    approachCycleMs = 0.0
                                }
                                if (on) PULSE_AMPLITUDE else 0.0
                            } else {
                                0.0
                            }

                            // Lock pitch during pip decay tail; update frequency cleanly in silent gaps
                            if (approachGain < 0.002) {
                                activeApproachFreq = desiredApproachFreq
                            }
                            approachGain = if (targetApproachGain > approachGain) {
                                (approachGain + approachAttackStep).coerceAtMost(targetApproachGain)
                            } else {
                                (approachGain - approachReleaseStep).coerceAtLeast(targetApproachGain)
                            }
                            sampleGain = approachGain
                            sampleFreq = activeApproachFreq
                        }

                        if (sampleGain > 0.0005) {
                            // Crisp piezo-transducer harmonic signature (fundamental + subtle 2nd/3rd harmonics)
                            val wave = 0.84 * sin(phase) +
                                0.11 * sin(2.0 * phase) +
                                0.05 * sin(3.0 * phase)
                            val sampleInt = (wave * sampleGain * Short.MAX_VALUE)
                                .toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            pcmBuffer[i] = sampleInt.toShort()
                            phase += sampleFreq * twoPiOverSr
                            if (phase >= 2.0 * PI) {
                                phase -= 2.0 * PI
                            }
                        } else {
                            pcmBuffer[i] = 0
                            // Reset phase during complete silence so every note starts cleanly at zero crossing
                            phase = 0.0
                        }
                    }

                    val written = track.write(pcmBuffer, 0, CHUNK_SAMPLES)
                    if (written < 0) {
                        break
                    }
                }
            } catch (_: InterruptedException) {
                // Normal stop
            } catch (_: Exception) {
                // Gracefully absorb audio subsystem errors
            } finally {
                try {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                    }
                    track.stop()
                } catch (_: Exception) {
                    // Ignore stop failures
                }
                try {
                    track.release()
                } catch (_: Exception) {
                    // Ignore release failures
                }
                clearGenerationIfCurrent(myGeneration)
            }
        }
    }

    @Synchronized
    private fun clearGenerationIfCurrent(myGeneration: Long) {
        if (activeGeneration == myGeneration) {
            activeGeneration = 0L
            audioThread = null
        }
    }
}
