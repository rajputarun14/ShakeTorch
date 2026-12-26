package com.example.choptorch.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PocketState(
  val isSensorAvailable: Boolean = false,
  val usingWakeUpSensor: Boolean = false,
  val isListening: Boolean = false,
  val isCovered: Boolean = false,
  val distanceCm: Float? = null,
  val maxRangeCm: Float? = null,
)

/**
 * Proximity-sensor pocket detector used to suppress accidental double-chop triggers
 * when the phone is inside a pocket, bag, or pressed face-down against a surface.
 * Degrades safely (returns uncovered) when no proximity sensor exists.
 */
class PocketDetector(
  context: Context,
  private val onCoverageChanged: (Boolean) -> Unit = {},
) : SensorEventListener {

  private val sensorManager: SensorManager? = context.getSystemService(SensorManager::class.java)
  private val wakeSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY, true)
  private val standardSensor: Sensor? =
    sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY, false)
  private val activeSensor: Sensor? = wakeSensor ?: standardSensor

  private val _state =
    MutableStateFlow(
      PocketState(
        isSensorAvailable = activeSensor != null,
        usingWakeUpSensor = wakeSensor != null,
        maxRangeCm = activeSensor?.maximumRange,
      )
    )
  val state: StateFlow<PocketState> = _state.asStateFlow()

  @Volatile
  var isCovered: Boolean = false
    private set

  private var listening = false

  fun start(): Boolean {
    if (listening) return true
    val manager = sensorManager ?: return false
    val sensor = activeSensor ?: return false

    val ok = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    if (ok) {
      listening = true
      _state.value = _state.value.copy(isListening = true)
    }
    return ok
  }

  fun stop() {
    if (!listening) return
    sensorManager?.unregisterListener(this)
    listening = false
    isCovered = false
    _state.value =
      _state.value.copy(
        isListening = false,
        isCovered = false,
        distanceCm = null,
      )
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (event == null || event.sensor.type != Sensor.TYPE_PROXIMITY) return
    val distance = event.values.getOrElse(0) { return }
    val maxRange = event.sensor.maximumRange.takeIf { it > 0f } ?: DEFAULT_MAX_RANGE_CM
    val covered = isProximityNear(distance, maxRange)
    val changed = covered != isCovered
    isCovered = covered
    _state.value =
      _state.value.copy(
        isCovered = covered,
        distanceCm = distance,
        maxRangeCm = maxRange,
      )
    if (changed) {
      onCoverageChanged(covered)
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    // No action needed for proximity threshold checks.
  }

  companion object {
    private const val DEFAULT_MAX_RANGE_CM = 5.0f
    private const val NEAR_THRESHOLD_CM = 5.0f

    /**
     * Evaluates whether a proximity reading indicates the sensor is covered.
     * Supports both binary (0 / maxRange) and continuous sensors.
     */
    fun isProximityNear(distanceCm: Float, maxRangeCm: Float): Boolean {
      if (distanceCm < 0f) return false
      return distanceCm < maxRangeCm && distanceCm < NEAR_THRESHOLD_CM
    }
  }
}
