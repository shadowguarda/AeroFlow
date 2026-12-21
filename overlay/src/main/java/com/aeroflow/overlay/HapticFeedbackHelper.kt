package com.aeroflow.overlay

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Lightweight, toggleable haptic feedback helper for crisp gesture trigger,
 * pinch click, and custom-gesture recording capture ticks.
 *
 * Honors `AppSettings.hapticsEnabled` via [setEnabled].
 */
class HapticFeedbackHelper(
    context: Context,
    initialEnabled: Boolean = true
) {
    @Volatile
    private var enabled: Boolean = initialEnabled

    private val vibrator: Vibrator? = resolveVibrator(context.applicationContext)

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
    }

    fun isEnabled(): Boolean = enabled

    fun tickGestureTrigger() {
        performTick(durationMs = 18L, amplitude = 150, predefinedEffect = PREDEFINED_CLICK)
    }

    fun tickPinchClick() {
        performTick(durationMs = 14L, amplitude = 180, predefinedEffect = PREDEFINED_TICK)
    }

    fun tickDoubleClick() {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return
        try {
            val timings = longArrayOf(0L, 14L, 45L, 18L)
            val amplitudes = intArrayOf(0, 160, 0, 200)
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        } catch (_: Throwable) {
            // Ignore missing permission or hardware quirks on budget devices.
        }
    }

    fun tickRecordingCapture() {
        performTick(durationMs = 26L, amplitude = 210, predefinedEffect = PREDEFINED_HEAVY_CLICK)
    }

    fun tickError() {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return
        try {
            val timings = longArrayOf(0L, 30L, 50L, 30L)
            val amplitudes = intArrayOf(0, 140, 0, 140)
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        } catch (_: Throwable) {
            // Ignore.
        }
    }

    private fun performTick(durationMs: Long, amplitude: Int, predefinedEffect: Int) {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return
        try {
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(predefinedEffect)
            } else {
                VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255))
            }
            vibrator.vibrate(effect)
        } catch (_: Throwable) {
            // Fallback silently if VIBRATE permission is absent or device ignores effect.
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private val PREDEFINED_CLICK: Int
            get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.EFFECT_CLICK
            } else {
                0
            }

        private val PREDEFINED_TICK: Int
            get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.EFFECT_TICK
            } else {
                2
            }

        private val PREDEFINED_HEAVY_CLICK: Int
            get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.EFFECT_HEAVY_CLICK
            } else {
                5
            }
    }
}
