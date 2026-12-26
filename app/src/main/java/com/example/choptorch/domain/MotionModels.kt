package com.example.choptorch.domain

import kotlin.math.sqrt

data class MotionSample(
  val timestampNanos: Long,
  val x: Float,
  val y: Float,
  val z: Float,
  val isLinearAcceleration: Boolean = false,
)

enum class ChopSensitivity(val label: String, val thresholdMps2: Float, val description: String) {
  LOW("Firm", 24.0f, "Stronger Moto chop (24.0 m/s² on X) · zero accidental triggers"),
  BALANCED("Balanced", 16.0f, "Moto-matched chop (16.0 m/s² on X) · crisp alternating flicks"),
  HIGH("Light", 9.5f, "Small side-to-side flicks (9.5 m/s² on X)"),
}

data class ChopEngineConfig(
  val sensitivity: ChopSensitivity = ChopSensitivity.BALANCED,
  /** Signed side-to-side linear X acceleration (m/s², gravity removed) to register a half-wave. */
  val thresholdMps2: Float = 16.0f,
  /** Number of alternating-sign X half-waves required (3 = exact Moto −X/+X/−X, 2 = quick flick). */
  val requiredCrossings: Int = 3,
  /** Minimum |peakX| / |peakVec| ratio (real Moto Edge 50 Pro captures: 0.78–0.91). */
  val minSideAxisRatio: Float = 0.62f,
  /** Minimum |peakX| / |peakZ| dominance so flat screen taps/chops (Z) are rejected. */
  val minXOverZRatio: Float = 1.4f,
  /** Hysteresis ratio: |linX| drops below threshold * ratio (or flips sign) to commit a half-wave. */
  val rearmHysteresisRatio: Float = 0.35f,
  /** Minimum gap (ms) between consecutive alternating X peaks (real Moto: 99–149 ms). */
  val minCrossingGapMs: Long = 60L,
  /** Maximum gap (ms) between consecutive alternating X peaks before sequence resets. */
  val maxHalfWaveGapMs: Long = 380L,
  /** Total time window (ms) from the first half-wave to complete all [requiredCrossings]. */
  val windowMs: Long = 1000L,
  /** Lockout duration (ms) after toggling the flashlight so hand settle doesn't re-toggle. */
  val cooldownMs: Long = 900L,
  /** Time constant (seconds) for dt-normalized gravity low-pass filter (verified on 101Hz Moto logs). */
  val gravityTimeConstantSec: Float = 0.18f,
) {
  val clampedRequiredCrossings: Int
    get() = requiredCrossings.coerceIn(MIN_CROSSINGS, MAX_CROSSINGS)

  val clampedThresholdMps2: Float
    get() = thresholdMps2.coerceIn(MIN_THRESHOLD_MPS2, MAX_THRESHOLD_MPS2)

  companion object {
    const val MIN_CROSSINGS = 2
    const val MAX_CROSSINGS = 3
    const val MIN_THRESHOLD_MPS2 = 5.0f
    const val MAX_THRESHOLD_MPS2 = 35.0f

    fun forSensitivity(
      sensitivity: ChopSensitivity,
      requiredCrossings: Int = 3,
    ): ChopEngineConfig =
      ChopEngineConfig(
        sensitivity = sensitivity,
        thresholdMps2 = sensitivity.thresholdMps2,
        requiredCrossings = requiredCrossings.coerceIn(MIN_CROSSINGS, MAX_CROSSINGS),
      )
  }
}

enum class ChopEngineState {
  IDLE,
  COUNTING,
  COOLDOWN,
}

enum class ChopRejectionReason(val displayLabel: String) {
  NONE("—"),
  NOT_SIDE_TO_SIDE("Not side-to-side"),
  SAME_DIRECTION("Same direction"),
  POCKET_LOCKED("Pocket guard"),
  TOO_SOON_REFRACTORY("Too close / rebound"),
  WINDOW_EXPIRED("Window expired"),
  COOLDOWN_ACTIVE("Cooldown"),
}

sealed class ChopEvent {
  data object None : ChopEvent()

  data class CrossingDetected(
    val timestampNanos: Long,
    val crossingIndex: Int,
    val requiredCrossings: Int,
    val peakMps2: Float,
  ) : ChopEvent()

  data class DoubleChopTriggered(
    val timestampNanos: Long,
    val crossings: Int,
    val peakMps2: Float,
    val elapsedMs: Long,
  ) : ChopEvent()

  data class Rejected(
    val timestampNanos: Long,
    val reason: ChopRejectionReason,
    val magnitudeMps2: Float,
  ) : ChopEvent()
}

data class GestureDiagnosticsSnapshot(
  val state: ChopEngineState = ChopEngineState.IDLE,
  val latestLinearX: Float = 0f,
  val latestLinearY: Float = 0f,
  val latestLinearZ: Float = 0f,
  /** 3D linear acceleration magnitude (m/s²) after gravity removal. */
  val latestMagnitudeMps2: Float = 0f,
  val activeCrossingCount: Int = 0,
  val requiredCrossings: Int = 2,
  val triggerCount: Int = 0,
  val rejectedCount: Int = 0,
  val lastRejectionReason: ChopRejectionReason = ChopRejectionReason.NONE,
  val lastTriggerTimestampNanos: Long? = null,
  val lastElapsedMs: Long? = null,
)

internal fun totalMagnitude(x: Float, y: Float, z: Float): Float = sqrt(x * x + y * y + z * z)
