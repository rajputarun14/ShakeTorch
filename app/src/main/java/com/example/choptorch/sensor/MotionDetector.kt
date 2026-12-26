package com.example.choptorch.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.choptorch.domain.ChopEngineConfig
import com.example.choptorch.domain.ChopEvent
import com.example.choptorch.domain.ChopGestureEngine
import com.example.choptorch.domain.GestureDiagnosticsSnapshot
import com.example.choptorch.domain.MotionSample
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class MotionTelemetry(
  val isListening: Boolean = false,
  val accelerometerAvailable: Boolean = false,
  val usingWakeUpAccelerometer: Boolean = false,
  val diagnostics: GestureDiagnosticsSnapshot = GestureDiagnosticsSnapshot(),
  val waveformHistory: List<Float> = emptyList(),
  val config: ChopEngineConfig = ChopEngineConfig(),
)

/**
 * Accelerometer-only SensorManager wrapper feeding real IMU acceleration samples into
 * [ChopGestureEngine]. Gyroscope is intentionally not used or registered.
 */
class MotionDetector(
  context: Context,
  initialConfig: ChopEngineConfig = ChopEngineConfig(),
  isPocketCovered: () -> Boolean = { false },
) : SensorEventListener {

  private val sensorManager: SensorManager? = context.getSystemService(SensorManager::class.java)

  private val accelWakeUp: Sensor? =
    sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true)
  private val accelNonWakeUp: Sensor? =
    sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, false)
  private val activeAccelerometer: Sensor? = accelWakeUp ?: accelNonWakeUp

  val engine = ChopGestureEngine(initialConfig = initialConfig, isPocketCovered = isPocketCovered)

  private val waveformBuffer = ArrayDeque<Float>(WAVEFORM_CAPACITY)
  private var listening = false
  private var lastUiEmitNanos = 0L

  private val _telemetry =
    MutableStateFlow(
      MotionTelemetry(
        isListening = false,
        accelerometerAvailable = activeAccelerometer != null,
        usingWakeUpAccelerometer = accelWakeUp != null,
        config = initialConfig,
      )
    )
  val telemetry: StateFlow<MotionTelemetry> = _telemetry.asStateFlow()

  private val _events = MutableSharedFlow<ChopEvent>(extraBufferCapacity = 32)
  val events: SharedFlow<ChopEvent> = _events.asSharedFlow()

  val isListening: Boolean
    get() = listening

  fun start(samplingPeriodUs: Int = DEFAULT_SAMPLING_PERIOD_US): Boolean {
    if (listening) return true
    val manager = sensorManager ?: return false
    val accel = activeAccelerometer ?: return false

    engine.reset()
    waveformBuffer.clear()
    lastUiEmitNanos = 0L

    val accelRegistered = manager.registerListener(this, accel, samplingPeriodUs)
    if (!accelRegistered) {
      return false
    }

    listening = true
    emitTelemetry(force = true, nowNanos = 0L)
    return true
  }

  fun stop() {
    if (!listening) return
    sensorManager?.unregisterListener(this)
    listening = false
    emitTelemetry(force = true, nowNanos = 0L)
  }

  fun updateConfig(config: ChopEngineConfig) {
    engine.updateConfig(config)
    emitTelemetry(force = true, nowNanos = 0L)
  }

  fun onPocketStateChanged(covered: Boolean) {
    engine.onPocketStateChanged(covered)
    emitTelemetry(force = true, nowNanos = 0L)
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (event == null || !listening) return
    if (
      event.sensor.type != Sensor.TYPE_ACCELEROMETER &&
        event.sensor.type != Sensor.TYPE_LINEAR_ACCELERATION
    ) {
      return
    }

    val sample =
      MotionSample(
        timestampNanos = event.timestamp,
        x = event.values.getOrElse(0) { 0f },
        y = event.values.getOrElse(1) { 0f },
        z = event.values.getOrElse(2) { 0f },
        isLinearAcceleration = event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION,
      )
    val result = engine.onMotionSample(sample)
    val diagnostics = engine.diagnosticsSnapshot()

    if (waveformBuffer.size >= WAVEFORM_CAPACITY) {
      waveformBuffer.removeFirst()
    }
    waveformBuffer.addLast(diagnostics.latestMagnitudeMps2)

    val isSignificantEvent =
      result is ChopEvent.CrossingDetected ||
        result is ChopEvent.DoubleChopTriggered ||
        result is ChopEvent.Rejected
    if (isSignificantEvent) {
      _events.tryEmit(result)
    }
    emitTelemetry(force = isSignificantEvent, nowNanos = event.timestamp)
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    // No action needed.
  }

  private fun emitTelemetry(force: Boolean, nowNanos: Long) {
    if (!force && lastUiEmitNanos != 0L && nowNanos - lastUiEmitNanos < UI_EMIT_INTERVAL_NANOS) {
      return
    }
    lastUiEmitNanos = nowNanos
    _telemetry.value =
      MotionTelemetry(
        isListening = listening,
        accelerometerAvailable = activeAccelerometer != null,
        usingWakeUpAccelerometer = accelWakeUp != null,
        diagnostics = engine.diagnosticsSnapshot(),
        waveformHistory = waveformBuffer.toList(),
        config = engine.config,
      )
  }

  companion object {
    const val DEFAULT_SAMPLING_PERIOD_US = 10_000 // ~100 Hz (matches Moto icm4x6xx capture rate)
    const val WAVEFORM_CAPACITY = 100
    private const val UI_EMIT_INTERVAL_NANOS = 40_000_000L // ~25 fps
  }
}
