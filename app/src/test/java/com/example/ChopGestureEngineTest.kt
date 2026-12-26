package com.example

import com.example.choptorch.domain.ChopEngineConfig
import com.example.choptorch.domain.ChopEngineState
import com.example.choptorch.domain.ChopEvent
import com.example.choptorch.domain.ChopGestureEngine
import com.example.choptorch.domain.ChopRejectionReason
import com.example.choptorch.domain.ChopSensitivity
import com.example.choptorch.domain.MotionSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChopGestureEngineTest {

  private fun ms(value: Long): Long = value * 1_000_000L

  private fun linearSample(tMs: Long, x: Float, y: Float = 0f, z: Float = 0f) =
    MotionSample(timestampNanos = ms(tMs), x = x, y = y, z = z, isLinearAcceleration = true)

  private fun rawAccelSample(tMs: Long, x: Float, y: Float = 0f, z: Float = 9.81f) =
    MotionSample(timestampNanos = ms(tMs), x = x, y = y, z = z, isLinearAcceleration = false)

  private fun replayCapture(
    rows: List<FloatArray>,
    useLinear: Boolean,
    config: ChopEngineConfig = ChopEngineConfig(),
  ): List<ChopEvent.DoubleChopTriggered> {
    val engine = ChopGestureEngine(config)
    val triggers = mutableListOf<ChopEvent.DoubleChopTriggered>()
    // Offset timestamps so all values are strictly non-negative
    val offsetMs = 2000L
    for (row in rows) {
      val tMs = offsetMs + row[0].toLong()
      val sample = if (useLinear) {
        MotionSample(ms(tMs), row[1], row[2], row[3], isLinearAcceleration = true)
      } else {
        MotionSample(ms(tMs), row[4], row[5], row[6], isLinearAcceleration = false)
      }
      val event = engine.onMotionSample(sample)
      if (event is ChopEvent.DoubleChopTriggered) {
        triggers += event
      }
    }
    return triggers
  }

  @Test
  fun all_seven_real_moto_edge_50_pro_captures_trigger_once_linear() {
    val balanced = ChopEngineConfig.forSensitivity(ChopSensitivity.BALANCED, requiredCrossings = 3)
    for ((name, rows) in MotoCaptureFixtures.allSeven) {
      val triggers = replayCapture(rows, useLinear = true, config = balanced)
      assertEquals("$name should trigger exactly once on Balanced linear accel", 1, triggers.size)
    }
  }

  @Test
  fun all_seven_real_moto_edge_50_pro_captures_trigger_once_raw_with_gravity_filter() {
    val balanced = ChopEngineConfig.forSensitivity(ChopSensitivity.BALANCED, requiredCrossings = 3)
    for ((name, rows) in MotoCaptureFixtures.allSeven) {
      val triggers = replayCapture(rows, useLinear = false, config = balanced)
      assertEquals("$name should trigger exactly once on Balanced raw accel", 1, triggers.size)
    }
  }

  @Test
  fun moto_resting_baseline_never_triggers() {
    val engine = ChopGestureEngine(ChopEngineConfig.forSensitivity(ChopSensitivity.BALANCED))
    val baseline = MotoCaptureFixtures.capture1On.filter { it[0] <= -426f }
    for (row in baseline) {
      val event = engine.onMotionSample(
        MotionSample(ms(2000L + row[0].toLong()), row[4], row[5], row[6], isLinearAcceleration = false),
      )
      assertTrue("Unexpected trigger during rest: $event", event !is ChopEvent.DoubleChopTriggered)
    }
    assertEquals(0, engine.diagnosticsSnapshot().triggerCount)
  }

  @Test
  fun alternating_three_half_waves_trigger_immediately_on_third_wave() {
    val engine = ChopGestureEngine(ChopEngineConfig.forSensitivity(ChopSensitivity.BALANCED, requiredCrossings = 3))

    // Wave 1 (-X): peak -28 m/s² at t=40ms, commits on flip to +X
    engine.onMotionSample(linearSample(20, -18f, -10f, 2f))
    engine.onMotionSample(linearSample(40, -28f, -14f, 3f))
    val commit1 = engine.onMotionSample(linearSample(80, 12f, 4f, 1f))
    assertTrue("Expected CrossingDetected #1, got $commit1", commit1 is ChopEvent.CrossingDetected)
    assertEquals(1, (commit1 as ChopEvent.CrossingDetected).crossingIndex)

    // Wave 2 (+X): peak +36 m/s² at t=155ms (gap = 115ms)
    engine.onMotionSample(linearSample(120, 26f, 12f, 2f))
    engine.onMotionSample(linearSample(155, 36f, 18f, 1f))
    val commit2 = engine.onMotionSample(linearSample(200, -10f, -8f, 1f))
    assertTrue("Expected CrossingDetected #2, got $commit2", commit2 is ChopEvent.CrossingDetected)
    assertEquals(2, (commit2 as ChopEvent.CrossingDetected).crossingIndex)

    // Wave 3 (-X): fast immediate trigger as soon as valid alternating X crosses threshold (gap = 115ms)
    val trigger = engine.onMotionSample(linearSample(270, -34f, -20f, 4f))
    assertTrue("Expected DoubleChopTriggered, got $trigger", trigger is ChopEvent.DoubleChopTriggered)
    assertEquals(3, (trigger as ChopEvent.DoubleChopTriggered).crossings)
    assertEquals(ChopEngineState.COOLDOWN, engine.diagnosticsSnapshot().state)
    assertEquals(1, engine.diagnosticsSnapshot().triggerCount)
  }

  @Test
  fun mirrored_left_handed_plus_minus_plus_sequence_also_triggers() {
    val engine = ChopGestureEngine(ChopEngineConfig.forSensitivity(ChopSensitivity.BALANCED, requiredCrossings = 3))

    engine.onMotionSample(linearSample(20, 30f, 14f, 2f))
    engine.onMotionSample(linearSample(60, 0f))
    engine.onMotionSample(linearSample(140, -35f, -16f, 3f))
    engine.onMotionSample(linearSample(180, 0f))
    val trigger = engine.onMotionSample(linearSample(260, 42f, 20f, 4f))

    assertTrue("Expected mirrored +X/-X/+X to trigger, got $trigger", trigger is ChopEvent.DoubleChopTriggered)
    assertEquals(1, engine.diagnosticsSnapshot().triggerCount)
  }

  @Test
  fun two_wave_quick_flick_mode_triggers_on_second_alternating_wave() {
    val engine = ChopGestureEngine(ChopEngineConfig(thresholdMps2 = 16f, requiredCrossings = 2))

    engine.onMotionSample(linearSample(0, -24f, -10f, 2f))
    val c1 = engine.onMotionSample(linearSample(50, 0f))
    assertTrue("Expected CrossingDetected #1, got $c1", c1 is ChopEvent.CrossingDetected)

    val trigger = engine.onMotionSample(linearSample(120, 26f, 12f, 2f))
    assertTrue("Expected trigger on 2nd alternating wave, got $trigger", trigger is ChopEvent.DoubleChopTriggered)
    assertEquals(2, (trigger as ChopEvent.DoubleChopTriggered).crossings)
  }

  @Test
  fun small_side_to_side_flicks_trigger_on_light_preset() {
    val engine = ChopGestureEngine(ChopEngineConfig.forSensitivity(ChopSensitivity.HIGH, requiredCrossings = 2))

    engine.onMotionSample(linearSample(0, x = -10.5f, y = -3.0f, z = 1.0f))
    engine.onMotionSample(linearSample(50, x = 0f))
    val trigger = engine.onMotionSample(linearSample(130, x = 11.0f, y = 3.5f, z = 1.0f))

    assertTrue("Expected Light preset flick to trigger, got $trigger", trigger is ChopEvent.DoubleChopTriggered)
  }

  @Test
  fun tilted_rising_edge_does_not_kill_valid_x_dominant_peak() {
    // Mirrors Capture #4 (-337ms rising edge has ratio 0.61 -> -297ms peak has ratio 0.86)
    val engine = ChopGestureEngine(ChopEngineConfig(thresholdMps2 = 10f, requiredCrossings = 2))

    val risingEdge = engine.onMotionSample(linearSample(0, x = -10.9f, y = -13.4f, z = -4.6f))
    assertEquals(ChopEvent.None, risingEdge)
    engine.onMotionSample(linearSample(20, x = -33.7f, y = -24.3f, z = 3.6f))
    engine.onMotionSample(linearSample(40, x = -51.9f, y = -29.0f, z = 11.1f))
    val commit1 = engine.onMotionSample(linearSample(80, x = 1.7f, y = -15.3f, z = -1.0f))
    assertTrue("Expected wave 1 committed at peak, got $commit1", commit1 is ChopEvent.CrossingDetected)

    val trigger = engine.onMotionSample(linearSample(160, x = 35.8f, y = 18.1f, z = 2.2f))
    assertTrue("Expected trigger on alternating wave 2, got $trigger", trigger is ChopEvent.DoubleChopTriggered)
  }

  @Test
  fun vertical_y_and_front_back_z_motions_never_trigger() {
    val engine = ChopGestureEngine(ChopEngineConfig(thresholdMps2 = 9.5f, requiredCrossings = 2))

    // Vertical Y shakes
    engine.onMotionSample(linearSample(0, x = 1f, y = 18f, z = 0.5f))
    engine.onMotionSample(linearSample(60, 0f))
    engine.onMotionSample(linearSample(180, x = -1f, y = -18f, z = 0.5f))
    engine.onMotionSample(linearSample(240, 0f))
    assertEquals(0, engine.diagnosticsSnapshot().triggerCount)

    // Flat screen taps / back slaps (Z)
    engine.onMotionSample(linearSample(300, x = 12f, y = 1f, z = 18f))
    engine.onMotionSample(linearSample(360, 0f))
    engine.onMotionSample(linearSample(480, x = -12f, y = -1f, z = -18f))
    engine.onMotionSample(linearSample(540, 0f))
    assertEquals(ChopEngineState.IDLE, engine.diagnosticsSnapshot().state)
    assertEquals(0, engine.diagnosticsSnapshot().triggerCount)
  }

  @Test
  fun same_direction_consecutive_waves_are_rejected_and_restart_sequence() {
    val engine = ChopGestureEngine(ChopEngineConfig(thresholdMps2 = 16f, requiredCrossings = 2))

    engine.onMotionSample(linearSample(0, -24f))
    assertTrue(engine.onMotionSample(linearSample(50, 0f)) is ChopEvent.CrossingDetected)

    // Second wave in the SAME negative direction
    engine.onMotionSample(linearSample(140, -28f))
    val sameDir = engine.onMotionSample(linearSample(190, 0f))
    assertTrue("Expected SAME_DIRECTION rejection, got $sameDir", sameDir is ChopEvent.Rejected)
    assertEquals(ChopRejectionReason.SAME_DIRECTION, (sameDir as ChopEvent.Rejected).reason)
    assertEquals(1, engine.diagnosticsSnapshot().activeCrossingCount)
    assertEquals(0, engine.diagnosticsSnapshot().triggerCount)

    // Follow with opposite (+X) wave -> completes cleanly without stranding the user
    val trigger = engine.onMotionSample(linearSample(270, 28f))
    assertTrue("Expected trigger after restarted sequence, got $trigger", trigger is ChopEvent.DoubleChopTriggered)
  }

  @Test
  fun rebound_within_minimum_crossing_gap_is_rejected() {
    val engine = ChopGestureEngine(ChopEngineConfig(thresholdMps2 = 16f, requiredCrossings = 2))

    engine.onMotionSample(linearSample(0, -24f))
    assertTrue(engine.onMotionSample(linearSample(20, 0f)) is ChopEvent.CrossingDetected)

    // Alternating wave too close (< 60ms min gap)
    engine.onMotionSample(linearSample(35, 24f))
    val rebound = engine.onMotionSample(linearSample(50, 0f))
    assertTrue("Expected TOO_SOON_REFRACTORY, got $rebound", rebound is ChopEvent.Rejected)
    assertEquals(ChopRejectionReason.TOO_SOON_REFRACTORY, (rebound as ChopEvent.Rejected).reason)
    assertEquals(0, engine.diagnosticsSnapshot().triggerCount)
  }

  @Test
  fun window_timeout_expires_sequence_back_to_idle() {
    val engine = ChopGestureEngine(ChopEngineConfig(thresholdMps2 = 16f, requiredCrossings = 2))

    engine.onMotionSample(linearSample(0, -24f))
    assertTrue(engine.onMotionSample(linearSample(40, 0f)) is ChopEvent.CrossingDetected)

    val expired = engine.onMotionSample(linearSample(500, 0f))
    assertTrue("Expected WINDOW_EXPIRED, got $expired", expired is ChopEvent.Rejected)
    assertEquals(ChopRejectionReason.WINDOW_EXPIRED, (expired as ChopEvent.Rejected).reason)
    assertEquals(ChopEngineState.IDLE, engine.diagnosticsSnapshot().state)
    assertEquals(0, engine.diagnosticsSnapshot().activeCrossingCount)
  }

  @Test
  fun cooldown_blocks_immediate_retrigger_after_activation() {
    val engine = ChopGestureEngine(ChopEngineConfig(thresholdMps2 = 16f, requiredCrossings = 2))

    engine.onMotionSample(linearSample(0, -24f))
    engine.onMotionSample(linearSample(40, 0f))
    assertTrue(engine.onMotionSample(linearSample(120, 26f)) is ChopEvent.DoubleChopTriggered)

    // Try again during 900ms cooldown (expires at 1020ms)
    engine.onMotionSample(linearSample(250, 0f))
    assertEquals(ChopEvent.None, engine.onMotionSample(linearSample(600, -26f)))
    assertEquals(1, engine.diagnosticsSnapshot().triggerCount)

    // After cooldown expires
    engine.onMotionSample(linearSample(1050, 0f))
    engine.onMotionSample(linearSample(1100, -26f))
    assertTrue(engine.onMotionSample(linearSample(1150, 0f)) is ChopEvent.CrossingDetected)
  }

  @Test
  fun pocket_guard_blocks_trigger_and_resets_state() {
    var pocketCovered = false
    val engine = ChopGestureEngine(
      initialConfig = ChopEngineConfig(thresholdMps2 = 16f, requiredCrossings = 2),
      isPocketCovered = { pocketCovered },
    )

    engine.onMotionSample(linearSample(0, -24f))
    assertTrue(engine.onMotionSample(linearSample(40, 0f)) is ChopEvent.CrossingDetected)

    pocketCovered = true
    val blocked = engine.onMotionSample(linearSample(130, 26f))
    assertTrue("Expected POCKET_LOCKED, got $blocked", blocked is ChopEvent.Rejected)
    assertEquals(ChopRejectionReason.POCKET_LOCKED, (blocked as ChopEvent.Rejected).reason)
    assertEquals(ChopEngineState.IDLE, engine.diagnosticsSnapshot().state)
    assertEquals(0, engine.diagnosticsSnapshot().triggerCount)
  }

  @Test
  fun raw_accelerometer_with_gravity_triggers_cleanly_once() {
    val engine = ChopGestureEngine(ChopEngineConfig.forSensitivity(ChopSensitivity.BALANCED, requiredCrossings = 3))
    var triggers = 0

    var tMs = 0L
    repeat(20) {
      engine.onMotionSample(rawAccelSample(tMs, 0f, 3.8f, 9.0f))
      tMs += 10L
    }

    val waveX = listOf(
      -10f, -28f, -44f, -20f, 5f,
      28f, 40f, 34f, 10f, -8f,
      -34f, -64f, -40f, -5f, 8f, 0f,
    )
    for (ax in waveX) {
      if (engine.onMotionSample(rawAccelSample(tMs, ax, 3.8f + ax * 0.4f, 9.0f)) is ChopEvent.DoubleChopTriggered) {
        triggers++
      }
      tMs += 30L
    }

    assertEquals(1, triggers)
  }

  @Test
  fun sensitivity_presets_and_clamping_bounds_match_v4_defaults() {
    val low = ChopEngineConfig.forSensitivity(ChopSensitivity.LOW)
    val balanced = ChopEngineConfig.forSensitivity(ChopSensitivity.BALANCED)
    val high = ChopEngineConfig.forSensitivity(ChopSensitivity.HIGH)

    assertTrue(low.thresholdMps2 > balanced.thresholdMps2)
    assertTrue(balanced.thresholdMps2 > high.thresholdMps2)
    assertEquals(3, balanced.requiredCrossings)
    assertEquals(2, ChopEngineConfig(requiredCrossings = 1).clampedRequiredCrossings)
    assertEquals(3, ChopEngineConfig(requiredCrossings = 5).clampedRequiredCrossings)
    assertEquals(
      ChopEngineConfig.MIN_THRESHOLD_MPS2,
      ChopEngineConfig(thresholdMps2 = 1.0f).clampedThresholdMps2,
      0.001f,
    )
    assertEquals(
      ChopEngineConfig.MAX_THRESHOLD_MPS2,
      ChopEngineConfig(thresholdMps2 = 50.0f).clampedThresholdMps2,
      0.001f,
    )
  }
}
