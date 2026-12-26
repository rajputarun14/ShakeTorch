package com.example.choptorch.domain

import kotlin.math.abs

/**
 * Pure-Kotlin, accelerometer-only Moto-matched bipolar side-to-side (X-axis) gesture engine.
 *
 * Calibrated directly against real Motorola Edge 50 Pro `icm4x6xx` captures (`101 Hz`), where
 * every ON and OFF chop produced 3 crisp alternating-sign X-axis half-waves:
 *   Peak 1 (`-X`: -21 to -52 m/s²) -> ~115ms -> Peak 2 (`+X`: +38 to +46 m/s²) -> ~115ms -> Peak 3 (`-X`: -53 to -83 m/s²)
 * with `|X| / |a|` between 0.78 and 0.91 and tiny `Z` (`|X| >> |Z|`).
 *
 * Key improvements over simple threshold counting:
 * 1. **Alternating-polarity half-waves** (`- → + → -` or `+ → - → +`): ignores single-direction bumps.
 * 2. **Peak-evaluated axis dominance**: tracks each active half-wave's true peak instead of
 *    rejecting on a tilted rising edge (so natural wrist-arc `linY` coupling never kills valid chops).
 * 3. **Immediate trigger on the final alternating wave** as soon as it crosses threshold with
 *    dominant X motion — fires 70–100 ms faster than waiting for the final wave to return to zero.
 *
 * Zero gyroscope dependency.
 */
class ChopGestureEngine(
  initialConfig: ChopEngineConfig = ChopEngineConfig(),
  private val isPocketCovered: () -> Boolean = { false },
) {
  var config: ChopEngineConfig = initialConfig
    private set

  private var state: ChopEngineState = ChopEngineState.IDLE
  private var firstWaveTimestampNanos: Long = 0L
  private var lastCommittedWaveTimestampNanos: Long = 0L
  private var lastCommittedSign: Int = 0
  private var committedWaveCount: Int = 0
  private var maxPeakInSequence: Float = 0f
  private var cooldownUntilNanos: Long = 0L

  // Active half-wave tracker (signed X excursion above threshold / re-arm)
  private var activeWaveSign: Int = 0 // -1, 0, or +1
  private var activeWavePeakAbsX: Float = 0f
  private var activeWavePeakRatio: Float = 0f
  private var activeWavePeakAbsZ: Float = 0f
  private var activeWavePeakTimestampNanos: Long = 0L
  private var activeWaveStartTimestampNanos: Long = 0L

  // Rate-independent gravity low-pass filter state
  private var gravityInitialized: Boolean = false
  private var lastSampleTimestampNanos: Long = 0L
  private var gravityX: Float = 0f
  private var gravityY: Float = 0f
  private var gravityZ: Float = 0f

  // Diagnostics
  private var triggerCount: Int = 0
  private var rejectedCount: Int = 0
  private var lastRejectionReason: ChopRejectionReason = ChopRejectionReason.NONE
  private var lastTriggerTimestampNanos: Long? = null
  private var lastElapsedMs: Long? = null

  private var latestLinearX: Float = 0f
  private var latestLinearY: Float = 0f
  private var latestLinearZ: Float = 0f
  private var latestMagnitudeMps2: Float = 0f

  fun updateConfig(newConfig: ChopEngineConfig) {
    config = newConfig
    clearSequence()
    clearActiveWave()
    state = ChopEngineState.IDLE
    cooldownUntilNanos = 0L
  }

  fun onPocketStateChanged(covered: Boolean) {
    if (covered && state == ChopEngineState.COUNTING) {
      clearSequence()
      clearActiveWave()
      state = ChopEngineState.IDLE
      lastRejectionReason = ChopRejectionReason.POCKET_LOCKED
    }
  }

  fun reset() {
    clearSequence()
    clearActiveWave()
    state = ChopEngineState.IDLE
    cooldownUntilNanos = 0L
    gravityInitialized = false
    lastSampleTimestampNanos = 0L
    gravityX = 0f
    gravityY = 0f
    gravityZ = 0f
    latestLinearX = 0f
    latestLinearY = 0f
    latestLinearZ = 0f
    latestMagnitudeMps2 = 0f
  }

  fun onMotionSample(sample: MotionSample): ChopEvent {
    val nowNanos = sample.timestampNanos
    val (linX, linY, linZ) = isolateLinearAcceleration(sample)
    val magX = abs(linX)
    val magZ = abs(linZ)
    val totalMag = totalMagnitude(linX, linY, linZ)
    val sampleRatio = if (totalMag > 0.001f) magX / totalMag else 0f
    val sampleSign = if (linX > 0f) 1 else if (linX < 0f) -1 else 0

    latestLinearX = linX
    latestLinearY = linY
    latestLinearZ = linZ
    latestMagnitudeMps2 = magX

    val threshold = config.clampedThresholdMps2
    val rearmThreshold = threshold * config.rearmHysteresisRatio
    val required = config.clampedRequiredCrossings

    // Cooldown state blocks re-trigger while the hand settles back down
    if (state == ChopEngineState.COOLDOWN) {
      if (nowNanos >= cooldownUntilNanos) {
        state = ChopEngineState.IDLE
        clearActiveWave()
      } else {
        return ChopEvent.None
      }
    }

    // Expire stale sequence if too much time passed since first wave or previous wave
    if (state == ChopEngineState.COUNTING) {
      val totalElapsedMs = nanosToMillis(nowNanos - firstWaveTimestampNanos)
      val sinceLastMs = nanosToMillis(nowNanos - lastCommittedWaveTimestampNanos)
      if (totalElapsedMs > config.windowMs || sinceLastMs > config.maxHalfWaveGapMs) {
        clearSequence()
        state = ChopEngineState.IDLE
        if (magX < threshold && activeWaveSign == 0) {
          return recordRejection(nowNanos, ChopRejectionReason.WINDOW_EXPIRED, magX)
        }
      }
    }

    var emittedEvent: ChopEvent = ChopEvent.None

    // If an active wave is being tracked, check if it ended (dropped below rearm or flipped polarity)
    if (activeWaveSign != 0) {
      val sameDirection = sampleSign == activeWaveSign
      val endedByDrop = sameDirection && magX <= rearmThreshold
      val endedByFlip = !sameDirection

      if (endedByDrop || endedByFlip) {
        emittedEvent = commitActiveWave(nowNanos, threshold, required)
        clearActiveWave()
      } else if (sameDirection) {
        // Track the true peak of the current half-wave
        if (magX > activeWavePeakAbsX) {
          activeWavePeakAbsX = magX
          activeWavePeakRatio = sampleRatio
          activeWavePeakAbsZ = magZ
          activeWavePeakTimestampNanos = nowNanos
        }
        // Fast immediate trigger on the final alternating half-wave as soon as it's valid X motion
        val readyForFinalTrigger =
          state == ChopEngineState.COUNTING &&
            committedWaveCount == required - 1 &&
            activeWaveSign != lastCommittedSign &&
            activeWavePeakAbsX >= threshold &&
            activeWavePeakRatio >= config.minSideAxisRatio &&
            activeWavePeakAbsX >= activeWavePeakAbsZ * config.minXOverZRatio &&
            nanosToMillis(activeWavePeakTimestampNanos - lastCommittedWaveTimestampNanos) >= config.minCrossingGapMs

        if (readyForFinalTrigger) {
          if (isPocketCovered()) {
            clearSequence()
            clearActiveWave()
            state = ChopEngineState.IDLE
            return recordRejection(nowNanos, ChopRejectionReason.POCKET_LOCKED, magX)
          }
          return fireTrigger(nowNanos, activeWavePeakAbsX, required)
        }
        return emittedEvent
      }
    }

    // Start tracking a new half-wave whenever |linX| crosses above threshold
    if (activeWaveSign == 0 && magX >= threshold && sampleSign != 0) {
      activeWaveSign = sampleSign
      activeWavePeakAbsX = magX
      activeWavePeakRatio = sampleRatio
      activeWavePeakAbsZ = magZ
      activeWavePeakTimestampNanos = nowNanos
      activeWaveStartTimestampNanos = nowNanos

      // Fast immediate trigger if this is the final alternating half-wave and already clearly X-dominant
      val isFinalCandidate =
        state == ChopEngineState.COUNTING &&
          committedWaveCount == required - 1 &&
          sampleSign != lastCommittedSign &&
          sampleRatio >= config.minSideAxisRatio &&
          magX >= magZ * config.minXOverZRatio &&
          nanosToMillis(nowNanos - lastCommittedWaveTimestampNanos) >= config.minCrossingGapMs

      if (isFinalCandidate) {
        if (isPocketCovered()) {
          clearSequence()
          clearActiveWave()
          state = ChopEngineState.IDLE
          return recordRejection(nowNanos, ChopRejectionReason.POCKET_LOCKED, magX)
        }
        return fireTrigger(nowNanos, magX, required)
      }
    }

    return emittedEvent
  }

  private fun commitActiveWave(nowNanos: Long, threshold: Float, required: Int): ChopEvent {
    val peakX = activeWavePeakAbsX
    if (peakX < threshold) return ChopEvent.None

    // Evaluate X-axis dominance at the true peak (not on a tilted rising edge!)
    val isSideToSide =
      activeWavePeakRatio >= config.minSideAxisRatio &&
        peakX >= activeWavePeakAbsZ * config.minXOverZRatio
    if (!isSideToSide) {
      return recordRejection(nowNanos, ChopRejectionReason.NOT_SIDE_TO_SIDE, peakX)
    }

    if (isPocketCovered()) {
      clearSequence()
      state = ChopEngineState.IDLE
      return recordRejection(nowNanos, ChopRejectionReason.POCKET_LOCKED, peakX)
    }

    val peakTs = activeWavePeakTimestampNanos

    if (state == ChopEngineState.IDLE) {
      state = ChopEngineState.COUNTING
      firstWaveTimestampNanos = peakTs
      lastCommittedWaveTimestampNanos = peakTs
      lastCommittedSign = activeWaveSign
      committedWaveCount = 1
      maxPeakInSequence = peakX
      return ChopEvent.CrossingDetected(
        timestampNanos = peakTs,
        crossingIndex = 1,
        requiredCrossings = required,
        peakMps2 = peakX,
      )
    }

    // Check alternating polarity: real Moto chops always alternate (-X -> +X -> -X or +X -> -X -> +X)
    if (activeWaveSign == lastCommittedSign) {
      // Restart sequence from this stronger/fresh wave instead of stranding the user
      firstWaveTimestampNanos = peakTs
      lastCommittedWaveTimestampNanos = peakTs
      committedWaveCount = 1
      maxPeakInSequence = peakX
      return recordRejection(nowNanos, ChopRejectionReason.SAME_DIRECTION, peakX)
    }

    val gapMs = nanosToMillis(peakTs - lastCommittedWaveTimestampNanos)
    if (gapMs < config.minCrossingGapMs) {
      return recordRejection(nowNanos, ChopRejectionReason.TOO_SOON_REFRACTORY, peakX)
    }
    if (gapMs > config.maxHalfWaveGapMs) {
      firstWaveTimestampNanos = peakTs
      lastCommittedWaveTimestampNanos = peakTs
      lastCommittedSign = activeWaveSign
      committedWaveCount = 1
      maxPeakInSequence = peakX
      return ChopEvent.CrossingDetected(
        timestampNanos = peakTs,
        crossingIndex = 1,
        requiredCrossings = required,
        peakMps2 = peakX,
      )
    }

    lastCommittedWaveTimestampNanos = peakTs
    lastCommittedSign = activeWaveSign
    committedWaveCount += 1
    if (peakX > maxPeakInSequence) {
      maxPeakInSequence = peakX
    }

    return if (committedWaveCount >= required) {
      fireTrigger(nowNanos, peakX, required)
    } else {
      ChopEvent.CrossingDetected(
        timestampNanos = peakTs,
        crossingIndex = committedWaveCount,
        requiredCrossings = required,
        peakMps2 = peakX,
      )
    }
  }

  private fun fireTrigger(nowNanos: Long, latestPeakX: Float, required: Int): ChopEvent.DoubleChopTriggered {
    val totalElapsedMs = nanosToMillis(nowNanos - firstWaveTimestampNanos).coerceAtLeast(0L)
    val peak = maxOf(maxPeakInSequence, latestPeakX)
    triggerCount += 1
    lastTriggerTimestampNanos = nowNanos
    lastElapsedMs = totalElapsedMs
    clearSequence()
    clearActiveWave()
    state = ChopEngineState.COOLDOWN
    cooldownUntilNanos = nowNanos + millisToNanos(config.cooldownMs)
    return ChopEvent.DoubleChopTriggered(
      timestampNanos = nowNanos,
      crossings = required,
      peakMps2 = peak,
      elapsedMs = totalElapsedMs,
    )
  }

  fun diagnosticsSnapshot(): GestureDiagnosticsSnapshot =
    GestureDiagnosticsSnapshot(
      state = state,
      latestLinearX = latestLinearX,
      latestLinearY = latestLinearY,
      latestLinearZ = latestLinearZ,
      latestMagnitudeMps2 = latestMagnitudeMps2,
      activeCrossingCount = committedWaveCount,
      requiredCrossings = config.clampedRequiredCrossings,
      triggerCount = triggerCount,
      rejectedCount = rejectedCount,
      lastRejectionReason = lastRejectionReason,
      lastTriggerTimestampNanos = lastTriggerTimestampNanos,
      lastElapsedMs = lastElapsedMs,
    )

  private fun clearSequence() {
    firstWaveTimestampNanos = 0L
    lastCommittedWaveTimestampNanos = 0L
    lastCommittedSign = 0
    committedWaveCount = 0
    maxPeakInSequence = 0f
  }

  private fun clearActiveWave() {
    activeWaveSign = 0
    activeWavePeakAbsX = 0f
    activeWavePeakRatio = 0f
    activeWavePeakAbsZ = 0f
    activeWavePeakTimestampNanos = 0L
    activeWaveStartTimestampNanos = 0L
  }

  /**
   * Rate-independent (`dt`-normalized) low-pass gravity filter.
   * Verified directly against 101 Hz Motorola Edge 50 Pro captures.
   */
  private fun isolateLinearAcceleration(sample: MotionSample): Triple<Float, Float, Float> {
    if (sample.isLinearAcceleration) {
      return Triple(sample.x, sample.y, sample.z)
    }
    val nowNanos = sample.timestampNanos
    if (!gravityInitialized || lastSampleTimestampNanos == 0L) {
      gravityX = sample.x
      gravityY = sample.y
      gravityZ = sample.z
      gravityInitialized = true
      lastSampleTimestampNanos = nowNanos
      return Triple(0f, 0f, 0f)
    }

    val rawDtSec = (nowNanos - lastSampleTimestampNanos).coerceAtLeast(0L) / 1_000_000_000f
    val dtSec = rawDtSec.coerceIn(0.002f, 0.100f)
    lastSampleTimestampNanos = nowNanos

    val tau = config.gravityTimeConstantSec
    val alpha = tau / (tau + dtSec)

    gravityX = alpha * gravityX + (1f - alpha) * sample.x
    gravityY = alpha * gravityY + (1f - alpha) * sample.y
    gravityZ = alpha * gravityZ + (1f - alpha) * sample.z
    return Triple(sample.x - gravityX, sample.y - gravityY, sample.z - gravityZ)
  }

  private fun recordRejection(
    nowNanos: Long,
    reason: ChopRejectionReason,
    mag: Float,
  ): ChopEvent.Rejected {
    rejectedCount += 1
    lastRejectionReason = reason
    return ChopEvent.Rejected(
      timestampNanos = nowNanos,
      reason = reason,
      magnitudeMps2 = mag,
    )
  }

  companion object {
    private const val NANOS_PER_MILLI = 1_000_000L

    internal fun millisToNanos(ms: Long): Long = ms * NANOS_PER_MILLI

    internal fun nanosToMillis(ns: Long): Long = ns / NANOS_PER_MILLI
  }
}
