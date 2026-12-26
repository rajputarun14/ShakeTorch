package com.example.choptorch.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RecordedAccelSample(
  val timestampNanos: Long,
  val rawX: Float,
  val rawY: Float,
  val rawZ: Float,
  val linX: Float,
  val linY: Float,
  val linZ: Float,
)

data class MotoCaptureSummary(
  val id: Int,
  val torchOn: Boolean,
  val dominantAxis: String,
  val minLinX: Float,
  val maxLinX: Float,
  val peakAbsX: Float,
  val peakAbsY: Float,
  val peakAbsZ: Float,
  val xDominanceRatio: Float,
  val detectedPeaksX: Int,
  val peakGapMs: Long?,
  val sampleRateHz: Float,
  val sampleCount: Int,
  val reportBlock: String,
)

data class MotoCaptureState(
  val isRecording: Boolean = false,
  val accelerometerAvailable: Boolean = false,
  val cameraTorchAvailable: Boolean = false,
  val statusMessage: String? = null,
  val lastTorchState: Boolean? = null,
  val captures: List<MotoCaptureSummary> = emptyList(),
  val fullExportText: String = "",
)

/**
 * Passive Moto gesture recorder (zero extra permissions, zero network, zero gyro).
 *
 * Keeps a rolling 2.2 s accelerometer buffer while Motorola's built-in chop-chop gesture
 * stays enabled. Whenever [CameraManager.TorchCallback] reports a real torch ON/OFF change,
 * it freezes the preceding 1.8 s waveform, extracts axis/peak/timing statistics, and saves
 * a compact shareable report in app-private internal storage.
 */
class MotoCaptureRecorder(context: Context) : SensorEventListener {

  private val appContext = context.applicationContext
  private val sensorManager: SensorManager? = appContext.getSystemService(SensorManager::class.java)
  private val cameraManager: CameraManager? = appContext.getSystemService(CameraManager::class.java)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val exportFile = File(appContext.filesDir, EXPORT_FILE_NAME)

  private val accelSensor: Sensor? =
    sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, false)
      ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true)

  private val targetCameraId: String? = resolveRearFlashCameraId()

  private val buffer = ArrayDeque<RecordedAccelSample>(MAX_BUFFER_SAMPLES)
  private var gravityInitialized = false
  private var lastTsNanos = 0L
  private var gx = 0f
  private var gy = 0f
  private var gz = 0f

  private var recording = false
  private var torchCallbackRegistered = false
  private var previousTorchOn: Boolean? = null
  private var nextCaptureId = 1

  private val _state =
    MutableStateFlow(
      MotoCaptureState(
        isRecording = false,
        accelerometerAvailable = accelSensor != null,
        cameraTorchAvailable = targetCameraId != null,
        fullExportText = readSavedExport(),
      )
    )
  val state: StateFlow<MotoCaptureState> = _state.asStateFlow()

  private val torchCallback =
    object : CameraManager.TorchCallback() {
      override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
        if (targetCameraId != null && cameraId != targetCameraId) return
        val prev = previousTorchOn
        previousTorchOn = enabled
        _state.update { it.copy(lastTorchState = enabled) }

        // Skip initial state snapshot fired immediately after callback registration
        if (prev == null || prev == enabled || !recording) return
        captureCurrentWindow(torchOn = enabled)
      }
    }

  val isRecording: Boolean
    get() = recording

  fun start(): Boolean {
    if (recording) return true
    val sm = sensorManager ?: return false
    val sensor = accelSensor ?: return false
    val cm = cameraManager ?: return false
    if (targetCameraId == null) {
      _state.update { it.copy(statusMessage = "No camera flash unit found to detect toggles.") }
      return false
    }

    buffer.clear()
    gravityInitialized = false
    lastTsNanos = 0L
    gx = 0f
    gy = 0f
    gz = 0f
    previousTorchOn = null

    val registered = sm.registerListener(this, sensor, FAST_SAMPLING_PERIOD_US)
    if (!registered) {
      _state.update { it.copy(statusMessage = "Could not register accelerometer listener.") }
      return false
    }

    try {
      cm.registerTorchCallback(torchCallback, mainHandler)
      torchCallbackRegistered = true
    } catch (_: Exception) {
      sm.unregisterListener(this)
      _state.update { it.copy(statusMessage = "Could not register TorchCallback.") }
      return false
    }

    recording = true
    _state.update {
      it.copy(
        isRecording = true,
        statusMessage = "Listening passively for Moto torch toggles…",
      )
    }
    return true
  }

  fun stop() {
    if (!recording) return
    recording = false
    sensorManager?.unregisterListener(this)
    if (torchCallbackRegistered) {
      try {
        cameraManager?.unregisterTorchCallback(torchCallback)
      } catch (_: Exception) {
        // Ignore cleanup errors
      } finally {
        torchCallbackRegistered = false
      }
    }
    _state.update {
      it.copy(
        isRecording = false,
        statusMessage =
          if (it.captures.isNotEmpty() || it.fullExportText.isNotBlank()) {
            "Capture paused. Tap Copy or Share to send logs."
          } else {
            "Capture stopped."
          },
      )
    }
  }

  fun clearCaptures() {
    nextCaptureId = 1
    runCatching { if (exportFile.exists()) exportFile.delete() }
    _state.update {
      it.copy(
        captures = emptyList(),
        fullExportText = "",
        statusMessage = "Saved Moto captures cleared.",
      )
    }
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (!recording || event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
    val ts = event.timestamp
    val rx = event.values.getOrElse(0) { 0f }
    val ry = event.values.getOrElse(1) { 0f }
    val rz = event.values.getOrElse(2) { 0f }

    val (lx, ly, lz) = removeGravity(ts, rx, ry, rz)
    val point = RecordedAccelSample(ts, rx, ry, rz, lx, ly, lz)

    synchronized(buffer) {
      buffer.addLast(point)
      val cutoff = ts - BUFFER_RETENTION_NANOS
      while (buffer.size > MAX_BUFFER_SAMPLES || (buffer.isNotEmpty() && buffer.first().timestampNanos < cutoff)) {
        buffer.removeFirst()
      }
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    // No action needed.
  }

  private fun captureCurrentWindow(torchOn: Boolean) {
    val snapshot =
      synchronized(buffer) {
        if (buffer.isEmpty()) return
        val endTs = buffer.last().timestampNanos
        val startTs = endTs - WINDOW_DURATION_NANOS
        buffer.filter { it.timestampNanos >= startTs }
      }
    if (snapshot.size < 5) return

    val id = nextCaptureId++
    val summary =
      analyzeWindow(
        id = id,
        torchOn = torchOn,
        samples = snapshot,
        sensorName = accelSensor?.name ?: "unknown",
        deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})",
      )

    val existing = _state.value.fullExportText
    val updatedExport =
      buildString {
        if (existing.isBlank()) {
          appendLine("=== ChopTorch Moto Capture Log ===")
          appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} · Android API ${Build.VERSION.SDK_INT}")
          appendLine("Sensor: ${accelSensor?.name ?: "unknown"} (${accelSensor?.vendor ?: "unknown"})")
          appendLine("Note: t_ms is relative to torch toggle (0 ms = TorchCallback fired).")
          appendLine()
        } else {
          append(existing.trimEnd())
          appendLine()
          appendLine()
        }
        append(summary.reportBlock)
      }

    saveExport(updatedExport)
    _state.update {
      it.copy(
        captures = listOf(summary) + it.captures,
        fullExportText = updatedExport,
        statusMessage = "Captured #$id (${if (torchOn) "ON" else "OFF"} · dom=${summary.dominantAxis})",
      )
    }
  }

  private fun removeGravity(ts: Long, rx: Float, ry: Float, rz: Float): Triple<Float, Float, Float> {
    if (!gravityInitialized || lastTsNanos == 0L) {
      gx = rx
      gy = ry
      gz = rz
      gravityInitialized = true
      lastTsNanos = ts
      return Triple(0f, 0f, 0f)
    }
    val rawDt = (ts - lastTsNanos).coerceAtLeast(0L) / 1_000_000_000f
    val dt = rawDt.coerceIn(0.002f, 0.100f)
    lastTsNanos = ts
    val alpha = GRAVITY_TAU_SEC / (GRAVITY_TAU_SEC + dt)
    gx = alpha * gx + (1f - alpha) * rx
    gy = alpha * gy + (1f - alpha) * ry
    gz = alpha * gz + (1f - alpha) * rz
    return Triple(rx - gx, ry - gy, rz - gz)
  }

  private fun resolveRearFlashCameraId(): String? {
    val cm = cameraManager ?: return null
    return try {
      cm.cameraIdList.firstOrNull { id ->
        val c = cm.getCameraCharacteristics(id)
        c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
          c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
      }
        ?: cm.cameraIdList.firstOrNull { id ->
          cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (_: Exception) {
      null
    }
  }

  private fun saveExport(text: String) {
    runCatching { exportFile.writeText(text) }
  }

  private fun readSavedExport(): String =
    runCatching { if (exportFile.exists()) exportFile.readText() else "" }.getOrDefault("")

  companion object {
    private const val EXPORT_FILE_NAME = "moto_captures.txt"
    private const val FAST_SAMPLING_PERIOD_US = 10_000 // ~100 Hz
    private const val BUFFER_RETENTION_NANOS = 2_400_000_000L // 2.4 s rolling buffer
    private const val WINDOW_DURATION_NANOS = 1_800_000_000L // 1.8 s before toggle
    private const val MAX_BUFFER_SAMPLES = 500
    private const val MAX_EXPORT_ROWS = 90
    private const val GRAVITY_TAU_SEC = 0.18f

    fun analyzeWindow(
      id: Int,
      torchOn: Boolean,
      samples: List<RecordedAccelSample>,
      sensorName: String,
      deviceLabel: String,
    ): MotoCaptureSummary {
      val endTs = samples.last().timestampNanos
      val startTs = samples.first().timestampNanos
      val spanSec = ((endTs - startTs).coerceAtLeast(1L)) / 1_000_000_000f
      val sampleRateHz = (samples.size - 1).coerceAtLeast(1) / spanSec

      var minX = 0f
      var maxX = 0f
      var peakAbsX = 0f
      var peakAbsY = 0f
      var peakAbsZ = 0f
      var ratioAtPeakX = 0f

      samples.forEach { s ->
        if (s.linX < minX) minX = s.linX
        if (s.linX > maxX) maxX = s.linX
        val ax = abs(s.linX)
        val ay = abs(s.linY)
        val az = abs(s.linZ)
        if (ax > peakAbsX) {
          peakAbsX = ax
          val total = sqrt(s.linX * s.linX + s.linY * s.linY + s.linZ * s.linZ)
          ratioAtPeakX = if (total > 0.001f) ax / total else 0f
        }
        if (ay > peakAbsY) peakAbsY = ay
        if (az > peakAbsZ) peakAbsZ = az
      }

      val dominantAxis =
        when {
          peakAbsX >= peakAbsY && peakAbsX >= peakAbsZ -> "X"
          peakAbsY >= peakAbsX && peakAbsY >= peakAbsZ -> "Y"
          else -> "Z"
        }

      // Count distinct valley-separated peaks on |linX| >= 40% of peakAbsX
      val peakThreshold = maxOf(3.0f, peakAbsX * 0.40f)
      val rearmThreshold = peakThreshold * 0.45f
      var armed = true
      val peakTimesMs = mutableListOf<Long>()
      var lastPeakMs = Long.MIN_VALUE

      samples.forEach { s ->
        val ax = abs(s.linX)
        val tMs = (s.timestampNanos - endTs) / 1_000_000L
        if (!armed) {
          if (ax <= rearmThreshold) armed = true
        } else if (ax >= peakThreshold && (lastPeakMs == Long.MIN_VALUE || tMs - lastPeakMs >= 90L)) {
          armed = false
          lastPeakMs = tMs
          peakTimesMs.add(tMs)
        }
      }

      val peakGapMs =
        if (peakTimesMs.size >= 2) peakTimesMs.last() - peakTimesMs.first() else null

      // Downsample cleanly so logs stay compact and pasteable into chat
      val step = ((samples.size + MAX_EXPORT_ROWS - 1) / MAX_EXPORT_ROWS).coerceAtLeast(1)
      val exported = samples.filterIndexed { index, _ -> index % step == 0 || index == samples.lastIndex }

      val reportBlock =
        buildString {
          appendLine("--- Capture #$id | Torch=${if (torchOn) "ON" else "OFF"} | $deviceLabel ---")
          appendLine(
            String.format(
              Locale.US,
              "Sensor=%s | Rate=%.0fHz | Samples=%d (export=%d) | Dom=%s",
              sensorName,
              sampleRateHz,
              samples.size,
              exported.size,
              dominantAxis,
            )
          )
          appendLine(
            String.format(
              Locale.US,
              "Peaks: linX=[%.2f, %.2f] (|X|=%.2f, ratio=%.2f) | |Y|=%.2f | |Z|=%.2f",
              minX,
              maxX,
              peakAbsX,
              ratioAtPeakX,
              peakAbsY,
              peakAbsZ,
            )
          )
          appendLine(
            "X_Peaks_Count=${peakTimesMs.size} | X_Peak_Times_ms=$peakTimesMs | Span_ms=${peakGapMs ?: "n/a"}"
          )
          appendLine("t_ms,linX,linY,linZ,rawX,rawY,rawZ")
          exported.forEach { s ->
            val tMs = (s.timestampNanos - endTs) / 1_000_000L
            appendLine(
              String.format(
                Locale.US,
                "%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f",
                tMs,
                s.linX,
                s.linY,
                s.linZ,
                s.rawX,
                s.rawY,
                s.rawZ,
              )
            )
          }
        }.trimEnd()

      return MotoCaptureSummary(
        id = id,
        torchOn = torchOn,
        dominantAxis = dominantAxis,
        minLinX = minX,
        maxLinX = maxX,
        peakAbsX = peakAbsX,
        peakAbsY = peakAbsY,
        peakAbsZ = peakAbsZ,
        xDominanceRatio = ratioAtPeakX,
        detectedPeaksX = peakTimesMs.size,
        peakGapMs = peakGapMs,
        sampleRateHz = sampleRateHz,
        sampleCount = samples.size,
        reportBlock = reportBlock,
      )
    }
  }
}
