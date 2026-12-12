package com.example.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object HardwareHaptics {

    @Suppress("DEPRECATION")
    private fun getVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Single crisp tactile pulse for precision lock (e.g., 0.0° / 90.0° level lock).
     */
    fun triggerPrecisionTick(context: Context) {
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                    vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    vibrator.vibrate(VibrationEffect.createOneShot(24L, 140))
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(24L)
                }
            }
        } catch (_: SecurityException) {
            // Gracefully ignore if vibration permission is restricted on device
        }
    }

    /**
     * Gentle short pulse for periodic magnetic threshold alerts.
     */
    fun triggerSoftAlertPulse(context: Context, intensityRatio: Float = 0.5f) {
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        val clamped = intensityRatio.coerceIn(0f, 1f)
        val durationMs = (18L + (clamped * 16L).toLong())
        val amplitude = (75 + (clamped * 105f).toInt()).coerceIn(40, 200)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        } catch (_: SecurityException) {
            // Gracefully ignore if vibration permission is restricted on device
        }
    }
}
