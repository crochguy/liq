package com.liq.camera

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Haptic vocabulary for LIQ.
 *  tick    -> focus, zoom steps, chip changes (lightest)
 *  click   -> toggles, buttons, countdown beats
 *  heavy   -> shutter press
 *  double  -> camera flip, cancel, errors
 *  ramp    -> rising buzz when the self-timer fires
 *  confirm -> photo saved
 */
class Haptics(context: Context, private val view: View) {

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private fun play(effect: Int, fallback: Int) {
        val v = vibrator
        if (v != null && v.hasVibrator()) {
            v.vibrate(VibrationEffect.createPredefined(effect))
        } else {
            view.performHapticFeedback(fallback)
        }
    }

    fun tick() = play(VibrationEffect.EFFECT_TICK, HapticFeedbackConstants.CLOCK_TICK)

    fun click() = play(VibrationEffect.EFFECT_CLICK, HapticFeedbackConstants.VIRTUAL_KEY)

    fun heavy() = play(VibrationEffect.EFFECT_HEAVY_CLICK, HapticFeedbackConstants.LONG_PRESS)

    fun double() = play(VibrationEffect.EFFECT_DOUBLE_CLICK, HapticFeedbackConstants.CONTEXT_CLICK)

    fun ramp() {
        val v = vibrator
        if (v != null && v.hasAmplitudeControl()) {
            v.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0, 18, 28, 22, 28, 28, 28, 40),
                    intArrayOf(0, 50, 0, 100, 0, 180, 0, 255),
                    -1,
                )
            )
        } else {
            heavy()
        }
    }

    fun confirm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            double()
        }
    }
}
