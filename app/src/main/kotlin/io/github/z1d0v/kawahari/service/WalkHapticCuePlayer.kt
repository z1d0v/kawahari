package io.github.z1d0v.kawahari.service

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.z1d0v.kawahari.nav.engine.WalkHapticCue

/**
 * Distinct "Eyes-Up Walking" pocket haptic patterns so you can navigate a town on foot
 * without staring down at your phone or wearing earbuds:
 * - LEFT: 2 crisp short taps
 * - RIGHT: 1 smooth long pulse
 * - ARRIVED: 3 celebratory pulses
 */
class WalkHapticCuePlayer(context: Context) {

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun play(cue: WalkHapticCue) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val timings = when (cue) {
            WalkHapticCue.LEFT -> longArrayOf(0L, 75L, 95L, 75L)
            WalkHapticCue.RIGHT -> longArrayOf(0L, 260L)
            WalkHapticCue.ARRIVED -> longArrayOf(0L, 80L, 75L, 80L, 75L, 180L)
        }
        val amplitudes = when (cue) {
            WalkHapticCue.LEFT -> intArrayOf(0, 220, 0, 220)
            WalkHapticCue.RIGHT -> intArrayOf(0, 235)
            WalkHapticCue.ARRIVED -> intArrayOf(0, 200, 0, 220, 0, 255)
        }
        runCatching {
            val effect = if (v.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            v.vibrate(effect)
        }
    }
}
