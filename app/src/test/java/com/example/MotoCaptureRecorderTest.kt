package com.example

import com.example.choptorch.sensor.MotoCaptureRecorder
import com.example.choptorch.sensor.RecordedAccelSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoCaptureRecorderTest {

  private fun sample(tMs: Long, lx: Float, ly: Float = 0f, lz: Float = 0f) =
    RecordedAccelSample(
      timestampNanos = tMs * 1_000_000L,
      rawX = lx,
      rawY = ly,
      rawZ = lz + 9.81f,
      linX = lx,
      linY = ly,
      linZ = lz,
    )

  @Test
  fun analyze_window_extracts_dominant_x_axis_peaks_and_csv_report() {
    val samples =
      listOf(
        sample(0, 0f),
        sample(50, 2f),
        sample(100, 12.5f, ly = 1.0f, lz = 0.5f),
        sample(160, 0.5f),
        sample(240, -14.2f, ly = -1.2f, lz = 0.8f),
        sample(320, 0.2f),
        sample(400, 0f),
      )

    val summary =
      MotoCaptureRecorder.analyzeWindow(
        id = 1,
        torchOn = true,
        samples = samples,
        sensorName = "Test Accel",
        deviceLabel = "motorola edge",
      )

    assertEquals("X", summary.dominantAxis)
    assertEquals(-14.2f, summary.minLinX, 0.01f)
    assertEquals(12.5f, summary.maxLinX, 0.01f)
    assertEquals(2, summary.detectedPeaksX)
    assertEquals(140L, summary.peakGapMs)
    assertNotNull(summary.peakGapMs)
    assertTrue(summary.xDominanceRatio > 0.9f)
    assertTrue(summary.reportBlock.contains("Torch=ON"))
    assertTrue(summary.reportBlock.contains("t_ms,linX,linY,linZ,rawX,rawY,rawZ"))
    assertTrue(summary.reportBlock.contains("Dom=X"))
  }

  @Test
  fun analyze_window_reports_z_axis_when_z_dominates() {
    val samples =
      listOf(
        sample(0, 0f, 0f, 0f),
        sample(80, 1f, 0.5f, 16.0f),
        sample(160, 0f, 0f, 0f),
        sample(280, -1f, 0.5f, -15.5f),
        sample(360, 0f, 0f, 0f),
      )

    val summary =
      MotoCaptureRecorder.analyzeWindow(
        id = 2,
        torchOn = false,
        samples = samples,
        sensorName = "Test Accel",
        deviceLabel = "motorola edge",
      )

    assertEquals("Z", summary.dominantAxis)
    assertTrue(summary.peakAbsZ > summary.peakAbsX)
    assertTrue(summary.reportBlock.contains("Torch=OFF"))
  }
}
