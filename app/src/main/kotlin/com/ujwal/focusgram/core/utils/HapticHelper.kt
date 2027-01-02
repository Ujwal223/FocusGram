package com.ujwal.focusgram.core.utils

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Haptic and vibration feedback utility.
 *
 * Uses [VibrationAttributes.USAGE_TOUCH] on Android 13+ (required on Pixel/AOSP LRA
 * devices so touch vibrations are not suppressed as USAGE_UNKNOWN) with predefined
 * hardware effects when supported and timed one-shot fallback for ERM motors.
 */
object HapticHelper {

    private const val TAG = "HapticHelper"
    private var lastWheelTickTime = 0L

    /**
     * Retrieves the system Vibrator service using modern, non-deprecated APIs.
     */
    fun getVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(VibratorManager::class.java)
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    }

    private fun vibrateEffect(
        context: Context,
        effect: VibrationEffect,
        usage: Int
    ) {
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(usage)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                vibrator.vibrate(effect)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Hardware vibration failed: ${e.message}")
        }
    }

    private fun touchUsage(): Int {
        // Use USAGE_MEDIA on API 33+ because USAGE_TOUCH is suppressed (ignored_for_settings)
        // on Pixel devices when system Touch Feedback is toggled off.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            VibrationAttributes.USAGE_MEDIA
        } else {
            0
        }
    }

    private fun createTouchEffect(
        vibrator: Vibrator,
        fallbackEffect: VibrationEffect,
        predefinedEffectId: Int
    ): VibrationEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val support = try {
                vibrator.areEffectsSupported(predefinedEffectId)
            } catch (_: Exception) {
                intArrayOf(Vibrator.VIBRATION_EFFECT_SUPPORT_NO)
            }
            if (support.isNotEmpty() && support[0] == Vibrator.VIBRATION_EFFECT_SUPPORT_YES) {
                return VibrationEffect.createPredefined(predefinedEffectId)
            }
        }
        return fallbackEffect
    }

    /**
     * Drum-wheel scroll tick pulse.
     * Debounced at 35ms to prevent pulse queueing during rapid flings.
     */
    fun performWheelTick(context: Context, view: View? = null) {
        val now = SystemClock.uptimeMillis()
        if (now - lastWheelTickTime < 35L) return
        lastWheelTickTime = now

        val vibrator = getVibrator(context)
        if (vibrator != null && vibrator.hasVibrator()) {
            val fallback = VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE)
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                createTouchEffect(vibrator, fallback, VibrationEffect.EFFECT_TICK)
            } else {
                fallback
            }
            vibrateEffect(context, effect, touchUsage())
        }

        // Companion View haptic for devices that integrate with platform accessibility
        try {
            view?.performHapticFeedback(
                HapticFeedbackConstants.CLOCK_TICK,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        } catch (_: Exception) {}
    }

    /**
     * Performs an alert vibration pattern when a focus session timer expires,
     * daily limit is exhausted, or the lock screen activates.
     * Pattern: Buzz 280ms -> Pause 140ms -> Buzz 280ms.
     */
    fun performSessionCompletionAlert(context: Context) {
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        val pattern = longArrayOf(0, 280, 140, 280)
        val effect = VibrationEffect.createWaveform(pattern, -1)
        val usage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            VibrationAttributes.USAGE_ALARM
        } else {
            0
        }
        vibrateEffect(context, effect, usage)
    }

    /**
     * Performs a tactile click pulse when a tab or button is tapped.
     */
    fun performClick(context: Context, view: View? = null) {
        val vibrator = getVibrator(context)
        if (vibrator != null && vibrator.hasVibrator()) {
            val fallback = VibrationEffect.createOneShot(25L, VibrationEffect.DEFAULT_AMPLITUDE)
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                createTouchEffect(vibrator, fallback, VibrationEffect.EFFECT_CLICK)
            } else {
                fallback
            }
            vibrateEffect(context, effect, touchUsage())
        }
        try {
            view?.performHapticFeedback(
                HapticFeedbackConstants.VIRTUAL_KEY,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        } catch (_: Exception) {}
    }

    /**
     * Performs a tactile long-press pulse when long-pressing an element.
     */
    fun performLongPress(context: Context, view: View? = null) {
        val vibrator = getVibrator(context)
        if (vibrator != null && vibrator.hasVibrator()) {
            val fallback = VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE)
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                createTouchEffect(vibrator, fallback, VibrationEffect.EFFECT_HEAVY_CLICK)
            } else {
                fallback
            }
            vibrateEffect(context, effect, touchUsage())
        }
        try {
            view?.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        } catch (_: Exception) {}
    }

    /**
     * Performs a single medium confirmation pulse when completing
     * a mindful breath gate or cooldown waiting period.
     */
    fun performSuccessPulse(context: Context) {
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        val fallback = VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE)
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            createTouchEffect(vibrator, fallback, VibrationEffect.EFFECT_HEAVY_CLICK)
        } else {
            fallback
        }
        val usage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            VibrationAttributes.USAGE_TOUCH
        } else {
            0
        }
        vibrateEffect(context, effect, usage)
    }

    /**
     * Safe platform confirmation haptic feedback with backward compatibility for API < 30.
     */
    fun performConfirm(view: View?) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                view?.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            } else {
                view?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
        } catch (_: Exception) {}
    }

    /**
     * Safe platform rejection haptic feedback with backward compatibility for API < 30.
     */
    fun performReject(view: View?) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                view?.performHapticFeedback(HapticFeedbackConstants.REJECT)
            } else {
                view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        } catch (_: Exception) {}
    }
}
