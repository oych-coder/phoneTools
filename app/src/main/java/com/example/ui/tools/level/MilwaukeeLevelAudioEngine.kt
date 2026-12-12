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
 * Acoustic guidance zones faithfully reproducing Milwaukee REDSTICK™ Digital Levels
 * (Operator's Manual 58-14-0575D1 + PINPOINT™ demo audio behavior):
 * - Silent outside ±10° of target (0°, 90°, or ZERO/PIN custom reference)
 * - Slow heads-up pips in 5°..10° (560 ms -> 440 ms), with a distinct tempo jump inside ±5°
 *   accelerating smoothly to crisp, countable rapid single pips ("di-di-di-di...", ~105 ms)
 * - Pitch shifts cleanly when crossing 0°/90° in single-axis vial mode (1480 Hz vs 1760 Hz)
 * - Instant stop of rapid pips on entering ±0.2° tolerance, switching immediately to a crisp
 *   ascending two-tone piezo chime ("di-deng": C7 2093 Hz -> F7 2794 Hz), identical to the
 *   sound-on ready chime
 * - Sustained hold within tolerance repeats the ascending "di-deng" chime every ~2.0 seconds
 *   (no harsh continuous whine), using 0.35° exit hysteresis to stay steady during handheld work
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
 * Uses odd-harmonic piezo-buzzer synthesis and generation-isolated daemon threads strictly while
 * sound is enabled, unheld, and active.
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
        // Balanced handheld exit hysteresis prevents chatter while releasing promptly when tilted away
        const val LOCK_EXIT_HYSTERESIS_DEG = 0.35f

        // Crisp piezo-buzzer approach frequencies (all cleanly below the confirmation chime)
        const val FREQ_LOW_SIDE_HZ = 1480.0      // F#6 — negative / left side low
        const val FREQ_RADIAL_HZ = 1661.2        // G#6 — 360° flat bullseye radial approach
        const val FREQ_HIGH_SIDE_HZ = 1760.0     // A6  — positive / right side low (clear shift across 0°/90°)

        // Crisp ascending two-tone confirmation chime ("di-deng"): pure perfect 4th (C7 -> F7)
        const val FREQ_CHIME_LOW_HZ = 2093.0     // C7 — first note ("滴"), clearly above all approach tones
        const val FREQ_CHIME_HIGH_HZ = 2793.8    // F7 — second note ("噔"), bright ascending confirmation

        // Snappy, unmistakable two-beat timing ("滴-噔") & ~2.0 s repeat cycle while held on target
        const val CHIME_NOTE1_MS = 70.0
        const val CHIME_GAP_MS = 50.0
        const val CHIME_NOTE2_MS = 105.0
        internal const val CHIME_NOTE2_START_MS = CHIME_NOTE1_MS + CHIME_GAP_MS
        internal const val CHIME_TOTAL_MS = CHIME_NOTE2_START_MS + CHIME_NOTE2_MS
        // Immediate clean cut if an approach pip was mid-flight (no sluggish delay)
        private const val LOCK_ENTRY_MUTE_MS = 16.0
        private const val READY_TO_LOCK_GAP_MS = 65.0
        // Cold-start silent lead-in lets Android speaker amplifier wake up so Note 1 is never clipped
        private const val TRACK_WARMUP_MS = 50.0
        const val LOCK_REPEAT_INTERVAL_MS = 2000.0

        private const val PULSE_AMPLITUDE = 0.44
        private const val CHIME_AMPLITUDE = 0.46

        /**
         * Analytical pitch-locked piezo envelope for the ascending "di-deng" chime (C7 -> F7).
         * Both notes hold crisp hardware-buzzer sustain with fast 2 ms attack and 5–6 ms cosine release.
         */
        internal fun evaluateChimeEnvelope(tMs: Double): Pair<Double, Double> {
            return when {
                tMs < 0.0 -> 0.0 to FREQ_CHIME_LOW_HZ
                tMs < CHIME_NOTE1_MS -> {
                    val releaseMs = 5.0
                    val env = when {
                        tMs < 2.0 -> tMs / 2.0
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
                    val releaseMs = 6.0
                    val env = when {
                        u < 2.0 -> u / 2.0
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
                // Outer 5°..10° zone: calm steady heads-up beats (440 ms .. 560 ms)
                val t = (clamped - AUDIO_RAPID_ZONE_DEG) / (AUDIO_CAPTURE_RANGE_DEG - AUDIO_RAPID_ZONE_DEG)
                440.0 + t * 120.0
            } else {
                // Inner ±5° Milwaukee zone: distinct jump faster (280 ms) accelerating to crisp,
                // countable rapid single pips (105 ms, ~9.5 Hz "di-di-di-di...") right outside tolerance
                val span = (AUDIO_RAPID_ZONE_DEG - SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG)
                    .coerceAtLeast(0.1f)
                val t = ((clamped - SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG) / span)
                    .coerceIn(0f, 1f)
                105.0 + t.toDouble().pow(0.75) * 175.0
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
            // Write brief silence right after track.play() so cold-start amp wake-up never swallows Note 1
            var trackWarmUpRemainingMs = TRACK_WARMUP_MS

            val twoPiOverSr = (2.0 * PI) / SAMPLE_RATE
            val sampleDurationMs = 1000.0 / SAMPLE_RATE
            // Crisp 2.0 ms attack / 5.0 ms release envelope for rapid hardware-buzzer single pips
            val approachAttackStep = 1.0 / (0.0020 * SAMPLE_RATE)
            val approachReleaseStep = 1.0 / (0.0050 * SAMPLE_RATE)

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

                    if (trackWarmUpRemainingMs <= 0.0 && !playingReadyChime) {
                        val lockChimeInFlight = isLockedLatched &&
                            (lockEntryMuteRemainingMs > 0.0 || lockCycleElapsedMs < CHIME_TOTAL_MS)

                        if (!isLockedLatched && inLockTolerance) {
                            // Immediately stop rapid pips and transition straight into ascending "di-deng"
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

                    // Crisp piezo pip width (55 ms far, 45 -> 36 ms inside ±5°) so rapid pips stay distinct
                    val pulseWidthMs = if (!isLockedLatched && !playingReadyChime && inCaptureZone) {
                        if (absErr > AUDIO_RAPID_ZONE_DEG) {
                            55.0
                        } else {
                            val norm = ((absErr - SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG) /
                                (AUDIO_RAPID_ZONE_DEG - SpiritLevelViewModel.PRECISION_LOCK_TOLERANCE_DEG))
                                .coerceIn(0f, 1f)
                            36.0 + norm * 9.0
                        }
                    } else {
                        48.0
                    }

                    for (i in 0 until CHUNK_SAMPLES) {
                        var sampleGain = 0.0
                        var sampleFreq = FREQ_CHIME_LOW_HZ

                        if (trackWarmUpRemainingMs > 0.0) {
                            trackWarmUpRemainingMs = (trackWarmUpRemainingMs - sampleDurationMs).coerceAtLeast(0.0)
                            sampleGain = 0.0
                        } else if (playingReadyChime) {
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
                                // Smoothly cut any trailing approach pip at its original pitch, then start chime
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
                                    if (inLockTolerance || absErr < LOCK_EXIT_HYSTERESIS_DEG) {
                                        // Still stably held within tolerance -> repeat ascending "di-deng" every ~2.0 s
                                        lockCycleElapsedMs -= LOCK_REPEAT_INTERVAL_MS
                                        phase = 0.0
                                    } else {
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
                            // Authentic dry piezo-buzzer odd-harmonic timbre (1st + 3rd + 5th harmonics)
                            val wave = 0.76 * sin(phase) +
                                0.20 * sin(3.0 * phase) +
                                0.06 * sin(5.0 * phase)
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
