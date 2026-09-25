package com.yuvaranjan.trackpad.input

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

object HapticHelper {
    private const val TAG = "HapticHelper"

    fun getVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get vibrator: ${e.message}")
            null
        }
    }

    /**
     * Reliable haptic vibration that bypasses manufacturer-specific 'createPredefined' silence issues
     * by using createOneShot with USAGE_GAME AudioAttributes.
     */
    fun vibrate(vibrator: Vibrator?, durationMs: Long, amplitude: Int = 220) {
        if (vibrator == null || !vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (vibrator.hasAmplitudeControl()) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                val effect = VibrationEffect.createOneShot(durationMs, amp)
                val attrs = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed: ${e.message}")
        }
    }

    /** Subtle click for button taps */
    fun click(vibrator: Vibrator?) = vibrate(vibrator, durationMs = 25, amplitude = 180)

    /** Solid tactile snap for steering wheel center (0°) crossing */
    fun centerSnap(vibrator: Vibrator?) = vibrate(vibrator, durationMs = 35, amplitude = 230)

    /** Heavy kick for paddle gear shifting */
    fun gearShift(vibrator: Vibrator?) = vibrate(vibrator, durationMs = 50, amplitude = 255)

    /** Longer pulse for Nitro boost or force feedback */
    fun rumble(vibrator: Vibrator?, durationMs: Long = 70) = vibrate(vibrator, durationMs = durationMs, amplitude = 255)
}
