package com.example.ui.tools.level

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MilwaukeeLevelAudioEngineTest {

    @Test
    fun ascendingChimeHasTwoDistinctNotesSeparatedByPureSilence() {
        // Midpoint of Note 1 ("滴"): 2093.0 Hz at full sustain
        val (gain1, freq1) = MilwaukeeLevelAudioEngine.evaluateChimeEnvelope(35.0)
        assertTrue("Note 1 should be audible", gain1 > 0.4)
        assertEquals(MilwaukeeLevelAudioEngine.FREQ_CHIME_LOW_HZ, freq1, 0.1)

        // Midpoint of silent gap between Note 1 and Note 2
        val gapMid = MilwaukeeLevelAudioEngine.CHIME_NOTE1_MS + MilwaukeeLevelAudioEngine.CHIME_GAP_MS / 2.0
        val (gainGap, _) = MilwaukeeLevelAudioEngine.evaluateChimeEnvelope(gapMid)
        assertEquals("Gap between Note 1 and Note 2 must be pure silence", 0.0, gainGap, 1e-6)

        // Midpoint of Note 2 ("噔"): 2793.8 Hz (higher ascending pitch) at full sustain
        val note2Mid = MilwaukeeLevelAudioEngine.CHIME_NOTE2_START_MS + MilwaukeeLevelAudioEngine.CHIME_NOTE2_MS / 2.0
        val (gain2, freq2) = MilwaukeeLevelAudioEngine.evaluateChimeEnvelope(note2Mid)
        assertTrue("Note 2 should be audible", gain2 > 0.4)
        assertEquals(MilwaukeeLevelAudioEngine.FREQ_CHIME_HIGH_HZ, freq2, 0.1)
        assertTrue("Note 2 pitch must be strictly higher than Note 1", freq2 > freq1)

        // Silence after chime ends until next 2.0 s repeat
        val (gainAfter, _) = MilwaukeeLevelAudioEngine.evaluateChimeEnvelope(MilwaukeeLevelAudioEngine.CHIME_TOTAL_MS + 10.0)
        assertEquals(0.0, gainAfter, 1e-6)
    }

    @Test
    fun cadenceAcceleratesNoticeablyInsideFiveDegreesAndStaysCountable() {
        val far8Deg = MilwaukeeLevelAudioEngine.computeCadenceMs(8.0f)
        val edge5_2Deg = MilwaukeeLevelAudioEngine.computeCadenceMs(5.2f)
        val inside4_8Deg = MilwaukeeLevelAudioEngine.computeCadenceMs(4.8f)
        val nearTarget = MilwaukeeLevelAudioEngine.computeCadenceMs(0.25f)

        assertTrue("8° should be slow heads-up cadence", far8Deg > 500.0)
        assertTrue("Crossing into ±5° must jump noticeably faster", edge5_2Deg - inside4_8Deg > 140.0)
        assertTrue("Near target should be rapid yet countable (100..125 ms)", nearTarget in 100.0..125.0)
    }

    @Test
    fun crossingTargetShiftsPitchAndLockSwitchesToTwoSecondChime() {
        val leftCue = MilwaukeeLevelAudioEngine.evaluateCue(
            displayMode = LevelDisplayMode.LINEAR_VIAL,
            primaryAngleDeg = 2.0f,
            linearSignedErrorDeg = -2.0f,
            isPrecisionLocked = false,
            isSoundEnabled = true,
            isHeld = false,
            isListening = true
        )
        val rightCue = MilwaukeeLevelAudioEngine.evaluateCue(
            displayMode = LevelDisplayMode.LINEAR_VIAL,
            primaryAngleDeg = 2.0f,
            linearSignedErrorDeg = 2.0f,
            isPrecisionLocked = false,
            isSoundEnabled = true,
            isHeld = false,
            isListening = true
        )
        val lockCue = MilwaukeeLevelAudioEngine.evaluateCue(
            displayMode = LevelDisplayMode.LINEAR_VIAL,
            primaryAngleDeg = 0.05f,
            linearSignedErrorDeg = 0.05f,
            isPrecisionLocked = true,
            isSoundEnabled = true,
            isHeld = false,
            isListening = true
        )

        assertEquals(LevelAudioZone.APPROACH_LOW_PITCH, leftCue.zone)
        assertEquals(LevelAudioZone.APPROACH_HIGH_PITCH, rightCue.zone)
        assertTrue("Crossing target must change pitch", rightCue.frequencyHz > leftCue.frequencyHz)
        assertEquals(LevelAudioZone.ON_TARGET_DOUBLE_BEEP, lockCue.zone)
        assertEquals(2000, lockCue.cadenceMs)
        assertTrue(
            "Both chime notes must sit cleanly above all approach pitches",
            MilwaukeeLevelAudioEngine.FREQ_CHIME_LOW_HZ > MilwaukeeLevelAudioEngine.FREQ_HIGH_SIDE_HZ
        )
    }
}
