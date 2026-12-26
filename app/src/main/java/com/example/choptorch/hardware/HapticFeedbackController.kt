package com.example.choptorch.hardware

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Provides vibration-only tactile confirmation for torch toggles and warnings.
 * Uses [VibrationAttributes.USAGE_ALARM] on API 33+ (and alarm [AudioAttributes] on API 26–32)
 * so Android does NOT silently drop gesture confirmation while running in a background
 * foreground service or with the screen off (unlike `USAGE_TOUCH`).
 *
 * Produces zero sound or audio output and degrades cleanly if vibrator hardware is absent.
 */
class HapticFeedbackController(context: Context) {

  private val vibrator: Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

  @Volatile
  var enabled: Boolean = true

  val hasVibrator: Boolean
    get() = vibrator?.hasVibrator() == true

  val hasAmplitudeControl: Boolean
    get() =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator?.hasAmplitudeControl() == true
      } else {
        false
      }

  /** Crisp Moto-style double-buzz confirming the flashlight turned ON. */
  fun playTorchOn(): Boolean =
    vibratePattern(
      label = "torch_on",
      timings = longArrayOf(0L, 65L, 65L, 85L),
      amplitudes = intArrayOf(0, 230, 0, 255),
    )

  /** Distinct firm single buzz confirming the flashlight turned OFF. */
  fun playTorchOff(): Boolean =
    vibratePattern(
      label = "torch_off",
      timings = longArrayOf(0L, 95L),
      amplitudes = intArrayOf(0, 230),
    )

  /** Subtle triple-tick indicating flash unavailable or blocked. */
  fun playError(): Boolean =
    vibratePattern(
      label = "error",
      timings = longArrayOf(0L, 35L, 45L, 35L, 45L, 35L),
      amplitudes = intArrayOf(0, 180, 0, 180, 0, 180),
    )

  private fun vibratePattern(label: String, timings: LongArray, amplitudes: IntArray): Boolean {
    if (!enabled) return false
    val v = vibrator ?: return false
    if (!v.hasVibrator()) return false

    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val effect =
          if (v.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(timings, amplitudes, -1)
          } else {
            VibrationEffect.createWaveform(timings, -1)
          }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
          v.vibrate(effect, attrs)
        } else {
          val audioAttrs =
            AudioAttributes.Builder()
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .setUsage(AudioAttributes.USAGE_ALARM)
              .build()
          @Suppress("DEPRECATION")
          v.vibrate(effect, audioAttrs)
        }
      } else {
        @Suppress("DEPRECATION")
        v.vibrate(timings, -1)
      }
      Log.i(TAG, "Played vibration: $label (amplitude=${hasAmplitudeControl})")
      true
    } catch (e: Exception) {
      Log.w(TAG, "Vibration failed for $label: ${e.message}")
      false
    }
  }

  companion object {
    private const val TAG = "ChopTorchHaptics"
  }
}
