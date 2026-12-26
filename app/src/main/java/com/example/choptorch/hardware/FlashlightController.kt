package com.example.choptorch.hardware

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class TorchState(
  val isAvailable: Boolean = false,
  val cameraId: String? = null,
  val isTorchOn: Boolean = false,
  val supportsStrengthControl: Boolean = false,
  val maxStrengthLevel: Int = 1,
  val selectedStrengthLevel: Int = 1,
  val lastError: String? = null,
)

sealed class TorchResult {
  data class Success(val isOn: Boolean) : TorchResult()

  data class Unavailable(val reason: String) : TorchResult()

  data class Error(val message: String) : TorchResult()
}

/**
 * Controls the rear camera LED torch using [CameraManager.setTorchMode] without requiring
 * the CAMERA runtime permission. Keeps state synchronized with external toggles (such as
 * Quick Settings or the Camera app) via [CameraManager.TorchCallback].
 */
class FlashlightController(context: Context) {

  private val cameraManager: CameraManager? = context.getSystemService(CameraManager::class.java)
  private val mainHandler = Handler(Looper.getMainLooper())
  private var callbackRegistered = false

  private val _state = MutableStateFlow(resolveInitialState())
  val state: StateFlow<TorchState> = _state.asStateFlow()

  private val torchCallback =
    object : CameraManager.TorchCallback() {
      override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
        if (cameraId == _state.value.cameraId) {
          _state.update { it.copy(isTorchOn = enabled, isAvailable = true, lastError = null) }
        }
      }

      override fun onTorchModeUnavailable(cameraId: String) {
        if (cameraId == _state.value.cameraId) {
          _state.update {
            it.copy(
              isTorchOn = false,
              lastError = "Flashlight temporarily in use by another app",
            )
          }
        }
      }

      override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
        if (cameraId == _state.value.cameraId) {
          _state.update { it.copy(selectedStrengthLevel = newStrengthLevel) }
        }
      }
    }

  fun startObserving() {
    if (callbackRegistered) return
    val manager = cameraManager ?: return
    try {
      manager.registerTorchCallback(torchCallback, mainHandler)
      callbackRegistered = true
    } catch (_: Exception) {
      // Device/environment may reject callback registration; direct calls remain guarded.
    }
  }

  fun stopObserving() {
    if (!callbackRegistered) return
    try {
      cameraManager?.unregisterTorchCallback(torchCallback)
    } catch (_: Exception) {
      // Ignore cleanup exceptions.
    } finally {
      callbackRegistered = false
    }
  }

  fun refreshCapabilities() {
    val currentOn = _state.value.isTorchOn
    val fresh = resolveInitialState()
    _state.value = fresh.copy(isTorchOn = if (fresh.isAvailable) currentOn else false)
  }

  fun toggle(): TorchResult = setTorch(!_state.value.isTorchOn)

  fun setTorch(enabled: Boolean): TorchResult {
    val manager = cameraManager
      ?: return TorchResult.Unavailable("CameraManager unavailable").also {
        recordError(it.reason)
      }
    val current = _state.value
    val targetId = current.cameraId
      ?: return TorchResult.Unavailable("No camera flash unit detected").also {
        recordError(it.reason)
      }

    return try {
      if (
        enabled &&
          current.supportsStrengthControl &&
          Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
      ) {
        val clamped = current.selectedStrengthLevel.coerceIn(1, current.maxStrengthLevel)
        manager.turnOnTorchWithStrengthLevel(targetId, clamped)
      } else {
        manager.setTorchMode(targetId, enabled)
      }
      _state.update { it.copy(isTorchOn = enabled, lastError = null) }
      TorchResult.Success(enabled)
    } catch (e: CameraAccessException) {
      val msg =
        when (e.reason) {
          CameraAccessException.CAMERA_IN_USE -> "Flash busy (camera in use)"
          CameraAccessException.MAX_CAMERAS_IN_USE -> "Camera resource busy"
          CameraAccessException.CAMERA_DISCONNECTED -> "Flash hardware disconnected"
          CameraAccessException.CAMERA_DISABLED -> "Camera disabled by system policy"
          else -> "Unable to access flashlight (${e.reason})"
        }
      recordError(msg)
      TorchResult.Error(msg)
    } catch (e: IllegalArgumentException) {
      val msg = "Flashlight does not support torch mode"
      recordError(msg)
      TorchResult.Error(msg)
    } catch (e: SecurityException) {
      val msg = "Torch access denied by system"
      recordError(msg)
      TorchResult.Error(msg)
    }
  }

  fun setStrengthLevel(level: Int): TorchResult {
    val current = _state.value
    if (!current.supportsStrengthControl) {
      return TorchResult.Unavailable("Variable torch brightness not supported on this device")
    }
    val clamped = level.coerceIn(1, current.maxStrengthLevel)
    _state.update { it.copy(selectedStrengthLevel = clamped, lastError = null) }
    return if (current.isTorchOn) {
      setTorch(true)
    } else {
      TorchResult.Success(false)
    }
  }

  private fun recordError(message: String) {
    _state.update { it.copy(lastError = message) }
  }

  private fun resolveInitialState(): TorchState {
    val manager = cameraManager ?: return TorchState()
    return try {
      val rearFlashId =
        manager.cameraIdList.firstOrNull { id ->
          val chars = manager.getCameraCharacteristics(id)
          val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
          val facing = chars.get(CameraCharacteristics.LENS_FACING)
          hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
        }
      val fallbackFlashId =
        rearFlashId
          ?: manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
              .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
          }

      if (fallbackFlashId == null) {
        TorchState(isAvailable = false)
      } else {
        val chars = manager.getCameraCharacteristics(fallbackFlashId)
        val maxLevel =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
          } else {
            1
          }
        val defaultLevel =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: maxLevel
          } else {
            1
          }
        TorchState(
          isAvailable = true,
          cameraId = fallbackFlashId,
          supportsStrengthControl = maxLevel > 1,
          maxStrengthLevel = maxLevel.coerceAtLeast(1),
          selectedStrengthLevel = defaultLevel.coerceIn(1, maxLevel.coerceAtLeast(1)),
        )
      }
    } catch (_: Exception) {
      TorchState(isAvailable = false, lastError = "Failed to query camera flash hardware")
    }
  }
}
