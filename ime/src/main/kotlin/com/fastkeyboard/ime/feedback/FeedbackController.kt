package com.fastkeyboard.ime.feedback

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.roundToInt

/**
 * Haptic and keypress sound feedback helper supporting adjustable intensity
 * (amplitude scaling with duration fallback) and volume across API 26–35.
 */
class FeedbackController(context: Context) {

    private val appContext = context.applicationContext

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val audioManager: AudioManager? by lazy {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    fun performHaptic(
        enabled: Boolean,
        intensity: Float = 0.6f,
        baseDurationMs: Long = 14L
    ) {
        if (!enabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val clamped = intensity.coerceIn(0.05f, 1.0f)
        runCatching {
            val effect = if (vib.hasAmplitudeControl()) {
                val amplitude = (clamped * 255f).roundToInt().coerceIn(1, 255)
                VibrationEffect.createOneShot(baseDurationMs, amplitude)
            } else {
                val scaledDuration = (6L + (clamped * 20f).roundToInt()).coerceIn(6L, 28L)
                VibrationEffect.createOneShot(scaledDuration, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vib.vibrate(effect)
        }
    }

    fun performKeySound(
        enabled: Boolean,
        volume: Float = 0.5f,
        isFunctional: Boolean = false
    ) {
        if (!enabled) return
        val am = audioManager ?: return
        val clampedVolume = volume.coerceIn(0.0f, 1.0f)
        if (clampedVolume <= 0f) return
        val effectType = if (isFunctional) {
            AudioManager.FX_KEYPRESS_DELETE
        } else {
            AudioManager.FX_KEYPRESS_STANDARD
        }
        runCatching {
            am.playSoundEffect(effectType, clampedVolume)
        }
    }
}
