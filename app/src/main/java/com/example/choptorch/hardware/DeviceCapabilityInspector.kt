package com.example.choptorch.hardware

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager

data class SensorCapability(
  val label: String,
  val sensorType: Int,
  val required: Boolean,
  val isAvailable: Boolean,
  val hasWakeUpVariant: Boolean,
  val sensorName: String?,
  val vendor: String?,
  val maxRange: Float?,
  val minDelayMicros: Int?,
)

data class DeviceCapabilityReport(
  val manufacturer: String,
  val model: String,
  val deviceCode: String,
  val androidRelease: String,
  val sdkInt: Int,
  val hasCameraFlashFeature: Boolean,
  val torchCameraId: String?,
  val supportsTorchStrengthControl: Boolean,
  val maxTorchStrengthLevel: Int?,
  val hasVibrator: Boolean,
  val hasAmplitudeControl: Boolean,
  val sensors: List<SensorCapability>,
  val inspectedAtMillis: Long,
) {
  val hasRequiredHardware: Boolean
    get() =
      hasCameraFlashFeature &&
        torchCameraId != null &&
        sensors.any { it.sensorType == Sensor.TYPE_ACCELEROMETER && it.isAvailable }
}

/**
 * Inspects real Android hardware, sensor, torch, and vibrator capabilities on the active device.
 * Never fabricates hardware specs; missing capabilities are reported transparently.
 */
class DeviceCapabilityInspector(private val context: Context) {

  fun inspect(): DeviceCapabilityReport {
    val sensorManager = context.getSystemService(SensorManager::class.java)
    val cameraManager = context.getSystemService(CameraManager::class.java)
    val hasFlashFeature =
      context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)

    val torchInfo = inspectTorchCamera(cameraManager)
    val vibratorInfo = inspectVibrator()
    val sensors =
      listOf(
        inspectSensor(sensorManager, Sensor.TYPE_ACCELEROMETER, "Accelerometer", required = true),
        inspectSensor(
          sensorManager,
          Sensor.TYPE_LINEAR_ACCELERATION,
          "Linear Accel",
          required = false,
        ),
        inspectSensor(sensorManager, Sensor.TYPE_GYROSCOPE, "Gyroscope", required = false),
        inspectSensor(sensorManager, Sensor.TYPE_PROXIMITY, "Proximity", required = false),
        inspectSensor(sensorManager, Sensor.TYPE_GRAVITY, "Gravity", required = false),
      )

    return DeviceCapabilityReport(
      manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { "Unknown" },
      model = Build.MODEL.orEmpty().ifBlank { "Unknown" },
      deviceCode = Build.DEVICE.orEmpty().ifBlank { "Unknown" },
      androidRelease = Build.VERSION.RELEASE.orEmpty().ifBlank { "Unknown" },
      sdkInt = Build.VERSION.SDK_INT,
      hasCameraFlashFeature = hasFlashFeature,
      torchCameraId = torchInfo.cameraId,
      supportsTorchStrengthControl = torchInfo.supportsStrength,
      maxTorchStrengthLevel = torchInfo.maxStrengthLevel,
      hasVibrator = vibratorInfo.hasVibrator,
      hasAmplitudeControl = vibratorInfo.hasAmplitudeControl,
      sensors = sensors,
      inspectedAtMillis = System.currentTimeMillis(),
    )
  }

  private fun inspectSensor(
    sensorManager: SensorManager?,
    type: Int,
    label: String,
    required: Boolean,
  ): SensorCapability {
    val nonWake = sensorManager?.getDefaultSensor(type, false)
    val wake = sensorManager?.getDefaultSensor(type, true)
    val preferred = wake ?: nonWake
    return SensorCapability(
      label = label,
      sensorType = type,
      required = required,
      isAvailable = preferred != null,
      hasWakeUpVariant = wake != null,
      sensorName = preferred?.name,
      vendor = preferred?.vendor,
      maxRange = preferred?.maximumRange,
      minDelayMicros = preferred?.minDelay,
    )
  }

  private data class TorchCameraInfo(
    val cameraId: String?,
    val supportsStrength: Boolean,
    val maxStrengthLevel: Int?,
  )

  private fun inspectTorchCamera(cameraManager: CameraManager?): TorchCameraInfo {
    if (cameraManager == null) return TorchCameraInfo(null, false, null)
    return try {
      val rearFlashId =
        cameraManager.cameraIdList.firstOrNull { id ->
          val chars = cameraManager.getCameraCharacteristics(id)
          val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
          val lensFacing = chars.get(CameraCharacteristics.LENS_FACING)
          hasFlash && lensFacing == CameraCharacteristics.LENS_FACING_BACK
        }
      val anyFlashId =
        rearFlashId
          ?: cameraManager.cameraIdList.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id)
              .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
          }

      if (anyFlashId == null) {
        TorchCameraInfo(null, false, null)
      } else {
        val chars = cameraManager.getCameraCharacteristics(anyFlashId)
        val maxLevel =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)
          } else {
            null
          }
        TorchCameraInfo(
          cameraId = anyFlashId,
          supportsStrength = maxLevel != null && maxLevel > 1,
          maxStrengthLevel = maxLevel,
        )
      }
    } catch (_: Exception) {
      TorchCameraInfo(null, false, null)
    }
  }

  private data class VibratorInfo(
    val hasVibrator: Boolean,
    val hasAmplitudeControl: Boolean,
  )

  private fun inspectVibrator(): VibratorInfo {
    val vibrator: Vibrator? =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      }
    if (vibrator == null) return VibratorInfo(hasVibrator = false, hasAmplitudeControl = false)
    val hasAmp =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.hasAmplitudeControl()
      } else {
        false
      }
    return VibratorInfo(
      hasVibrator = vibrator.hasVibrator(),
      hasAmplitudeControl = hasAmp,
    )
  }
}
