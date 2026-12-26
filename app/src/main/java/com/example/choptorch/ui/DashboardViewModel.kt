package com.example.choptorch.ui

import android.app.Application
import android.hardware.Sensor
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.choptorch.data.ChopTorchSettings
import com.example.choptorch.data.SettingsRepository
import com.example.choptorch.domain.ChopEngineConfig
import com.example.choptorch.domain.ChopEvent
import com.example.choptorch.domain.ChopSensitivity
import com.example.choptorch.hardware.DeviceCapabilityInspector
import com.example.choptorch.hardware.DeviceCapabilityReport
import com.example.choptorch.hardware.FlashlightController
import com.example.choptorch.hardware.HapticFeedbackController
import com.example.choptorch.hardware.TorchResult
import com.example.choptorch.hardware.TorchState
import com.example.choptorch.sensor.MotoCaptureRecorder
import com.example.choptorch.sensor.MotoCaptureState
import com.example.choptorch.sensor.MotionDetector
import com.example.choptorch.sensor.MotionTelemetry
import com.example.choptorch.sensor.PocketDetector
import com.example.choptorch.service.MonitoringStateHolder
import com.example.choptorch.service.ServiceRuntimeStatus
import com.example.choptorch.service.TorchForegroundService
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StageStatus {
  COMPLETED,
  NEXT,
  PLANNED,
}

data class RoadmapStage(
  val number: Int,
  val title: String,
  val detail: String,
  val status: StageStatus,
)

data class DashboardUiState(
  val capabilityReport: DeviceCapabilityReport,
  val stages: List<RoadmapStage>,
  val settings: ChopTorchSettings = ChopTorchSettings(),
  val selectedSensitivity: ChopSensitivity = ChopSensitivity.BALANCED,
  val motionTelemetry: MotionTelemetry = MotionTelemetry(),
  val gestureEventLog: List<GestureLogEntry> = emptyList(),
  val torchState: TorchState = TorchState(),
  val hapticsEnabled: Boolean = true,
  val serviceStatus: ServiceRuntimeStatus = ServiceRuntimeStatus(),
  val isPocketCovered: Boolean = false,
  val isIgnoringBatteryOptimizations: Boolean = false,
  val notificationPermissionMissing: Boolean = false,
  val motoCaptureState: MotoCaptureState = MotoCaptureState(),
) {
  val hasAccelerometer: Boolean
    get() =
      capabilityReport.sensors.any { it.sensorType == Sensor.TYPE_ACCELEROMETER && it.isAvailable }

  val hasProximitySensor: Boolean
    get() =
      capabilityReport.sensors.any { it.sensorType == Sensor.TYPE_PROXIMITY && it.isAvailable }
}

class DashboardViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val settingsRepository = SettingsRepository(appContext)
  private val inspector = DeviceCapabilityInspector(appContext)
  private val flashlightController = FlashlightController(appContext)
  private val hapticController = HapticFeedbackController(appContext)

  private var pocketGuardEnabled = true
  private val pocketDetector: PocketDetector =
    PocketDetector(
      context = appContext,
      onCoverageChanged = { covered ->
        motionDetector.onPocketStateChanged(covered && pocketGuardEnabled)
        _uiState.update { it.copy(isPocketCovered = covered && pocketGuardEnabled) }
      },
    )

  private val motionDetector: MotionDetector =
    MotionDetector(
      context = appContext,
      initialConfig = ChopTorchSettings().toEngineConfig(),
      isPocketCovered = { pocketGuardEnabled && pocketDetector.isCovered },
    )

  private val motoCaptureRecorder = MotoCaptureRecorder(appContext)

  private var nextLogId = 1L

  private val _uiState =
    MutableStateFlow(
      DashboardUiState(
        capabilityReport = inspector.inspect(),
        stages = defaultStages(),
        motionTelemetry = motionDetector.telemetry.value,
        torchState = flashlightController.state.value,
        hapticsEnabled = hapticController.enabled,
        serviceStatus = MonitoringStateHolder.status.value,
        isIgnoringBatteryOptimizations = readBatteryOptimizationIgnored(),
        motoCaptureState = motoCaptureRecorder.state.value,
      )
    )
  val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

  init {
    flashlightController.startObserving()

    viewModelScope.launch {
      settingsRepository.settings.collect { loaded ->
        pocketGuardEnabled = loaded.pocketGuardEnabled
        hapticController.enabled = loaded.hapticsEnabled
        motionDetector.updateConfig(loaded.toEngineConfig())
        _uiState.update {
          it.copy(
            settings = loaded,
            selectedSensitivity = loaded.sensitivity,
            hapticsEnabled = loaded.hapticsEnabled,
          )
        }
        TorchForegroundService.updateConfig(
          context = appContext,
          sensitivity = loaded.sensitivity,
          thresholdMps2 = loaded.thresholdMps2,
          requiredCrossings = loaded.requiredCrossings,
          hapticsEnabled = loaded.hapticsEnabled,
          pocketGuardEnabled = loaded.pocketGuardEnabled,
        )
      }
    }

    viewModelScope.launch {
      flashlightController.state.collect { torch ->
        _uiState.update { it.copy(torchState = torch) }
      }
    }
    viewModelScope.launch {
      MonitoringStateHolder.status.collect { status ->
        _uiState.update { state ->
          state.copy(
            serviceStatus = status,
            torchState = if (status.isRunning) status.torchState else state.torchState,
            isPocketCovered =
              if (status.isRunning) status.isPocketCovered else state.isPocketCovered,
          )
        }
      }
    }
    viewModelScope.launch {
      motionDetector.telemetry.collect { telemetry ->
        _uiState.update { it.copy(motionTelemetry = telemetry) }
      }
    }
    viewModelScope.launch {
      motionDetector.events.collect { event ->
        if (event is ChopEvent.DoubleChopTriggered && !MonitoringStateHolder.status.value.isRunning) {
          handleTorchResult(flashlightController.toggle())
        }
        val entry = eventToLogEntry(event) ?: return@collect
        _uiState.update { state ->
          state.copy(gestureEventLog = (listOf(entry) + state.gestureEventLog).take(MAX_LOG_ENTRIES))
        }
      }
    }
    viewModelScope.launch {
      motoCaptureRecorder.state.collect { capture ->
        _uiState.update { it.copy(motoCaptureState = capture) }
      }
    }
  }

  fun setNotificationPermissionMissing(missing: Boolean) {
    _uiState.update { it.copy(notificationPermissionMissing = missing) }
  }

  fun refreshBatteryStatus() {
    _uiState.update { it.copy(isIgnoringBatteryOptimizations = readBatteryOptimizationIgnored()) }
  }

  fun refreshInspection() {
    flashlightController.refreshCapabilities()
    _uiState.update {
      it.copy(
        capabilityReport = inspector.inspect(),
        torchState = flashlightController.state.value,
        isIgnoringBatteryOptimizations = readBatteryOptimizationIgnored(),
      )
    }
  }

  fun toggleBackgroundMonitoring() {
    if (MonitoringStateHolder.status.value.isRunning) {
      viewModelScope.launch { settingsRepository.setMonitoringOptedIn(false) }
      TorchForegroundService.stop(appContext)
    } else {
      motoCaptureRecorder.stop()
      motionDetector.stop()
      pocketDetector.stop()
      val s = _uiState.value.settings
      viewModelScope.launch { settingsRepository.setMonitoringOptedIn(true) }
      TorchForegroundService.start(
        context = appContext,
        sensitivity = s.sensitivity,
        thresholdMps2 = s.thresholdMps2,
        requiredCrossings = s.requiredCrossings,
        hapticsEnabled = s.hapticsEnabled,
        pocketGuardEnabled = s.pocketGuardEnabled,
      )
    }
  }

  fun toggleSensorPreview() {
    if (motionDetector.isListening) {
      motionDetector.stop()
      pocketDetector.stop()
    } else {
      motoCaptureRecorder.stop()
      val started = motionDetector.start()
      if (started && pocketGuardEnabled) {
        pocketDetector.start()
      }
    }
  }

  fun toggleMotoCapture() {
    if (motoCaptureRecorder.isRecording) {
      motoCaptureRecorder.stop()
    } else {
      if (MonitoringStateHolder.status.value.isRunning) return
      motionDetector.stop()
      pocketDetector.stop()
      motoCaptureRecorder.start()
    }
  }

  fun clearMotoCaptures() {
    motoCaptureRecorder.clearCaptures()
  }

  fun selectSensitivity(sensitivity: ChopSensitivity) {
    _uiState.update {
      it.copy(
        selectedSensitivity = sensitivity,
        settings =
          it.settings.copy(
            sensitivity = sensitivity,
            thresholdMps2 = sensitivity.thresholdMps2,
          ),
      )
    }
    viewModelScope.launch { settingsRepository.setSensitivity(sensitivity) }
  }

  fun setThresholdMps2(threshold: Float) {
    val clamped =
      threshold.coerceIn(
        ChopEngineConfig.MIN_THRESHOLD_MPS2,
        ChopEngineConfig.MAX_THRESHOLD_MPS2,
      )
    _uiState.update { it.copy(settings = it.settings.copy(thresholdMps2 = clamped)) }
    viewModelScope.launch { settingsRepository.setThresholdMps2(clamped) }
  }

  fun setRequiredCrossings(count: Int) {
    val clamped = count.coerceIn(ChopEngineConfig.MIN_CROSSINGS, ChopEngineConfig.MAX_CROSSINGS)
    _uiState.update { it.copy(settings = it.settings.copy(requiredCrossings = clamped)) }
    viewModelScope.launch { settingsRepository.setRequiredCrossings(clamped) }
  }

  fun setPocketGuardEnabled(enabled: Boolean) {
    pocketGuardEnabled = enabled
    _uiState.update { it.copy(settings = it.settings.copy(pocketGuardEnabled = enabled)) }
    if (motionDetector.isListening) {
      if (enabled) pocketDetector.start() else pocketDetector.stop()
    }
    viewModelScope.launch { settingsRepository.setPocketGuardEnabled(enabled) }
  }

  fun setRestoreOnBoot(enabled: Boolean) {
    _uiState.update { it.copy(settings = it.settings.copy(restoreOnBoot = enabled)) }
    viewModelScope.launch { settingsRepository.setRestoreOnBoot(enabled) }
  }

  fun toggleTorchManually() {
    handleTorchResult(flashlightController.toggle())
  }

  fun setTorchStrength(level: Int) {
    flashlightController.setStrengthLevel(level)
  }

  fun setHapticsEnabled(enabled: Boolean) {
    hapticController.enabled = enabled
    _uiState.update {
      it.copy(
        hapticsEnabled = enabled,
        settings = it.settings.copy(hapticsEnabled = enabled),
      )
    }
    viewModelScope.launch { settingsRepository.setHapticsEnabled(enabled) }
  }

  fun testHapticOn() {
    hapticController.playTorchOn()
  }

  fun testHapticOff() {
    hapticController.playTorchOff()
  }

  fun clearEventLog() {
    _uiState.update { it.copy(gestureEventLog = emptyList()) }
  }

  override fun onCleared() {
    motoCaptureRecorder.stop()
    motionDetector.stop()
    pocketDetector.stop()
    flashlightController.stopObserving()
    super.onCleared()
  }

  private fun readBatteryOptimizationIgnored(): Boolean {
    val pm = appContext.getSystemService(PowerManager::class.java) ?: return false
    return pm.isIgnoringBatteryOptimizations(appContext.packageName)
  }

  private fun handleTorchResult(result: TorchResult) {
    when (result) {
      is TorchResult.Success -> {
        if (result.isOn) {
          hapticController.playTorchOn()
        } else {
          hapticController.playTorchOff()
        }
      }
      is TorchResult.Unavailable,
      is TorchResult.Error -> hapticController.playError()
    }
  }

  private fun eventToLogEntry(event: ChopEvent): GestureLogEntry? =
    when (event) {
      ChopEvent.None -> null
      is ChopEvent.CrossingDetected ->
        GestureLogEntry(
          id = nextLogId++,
          kind = LogKind.CHOP_1,
          title = "Crossing ${event.crossingIndex} / ${event.requiredCrossings}",
          detail = String.format(Locale.US, "Peak %.1f m/s²", event.peakMps2),
        )
      is ChopEvent.DoubleChopTriggered ->
        GestureLogEntry(
          id = nextLogId++,
          kind = LogKind.TRIGGERED,
          title = "Triggered (${event.crossings}× threshold)",
          detail = String.format(Locale.US, "In %dms · max %.1f m/s²", event.elapsedMs, event.peakMps2),
        )
      is ChopEvent.Rejected ->
        GestureLogEntry(
          id = nextLogId++,
          kind = LogKind.REJECTED,
          title = "Filtered: ${event.reason.displayLabel}",
          detail = String.format(Locale.US, "|a| = %.1f m/s²", event.magnitudeMps2),
        )
    }

  private fun defaultStages(): List<RoadmapStage> =
    listOf(
      RoadmapStage(
        1,
        "Setup & Capability Audit",
        "Architecture, docs, icon, offline deps & live hardware probe",
        StageStatus.COMPLETED,
      ),
      RoadmapStage(
        2,
        "Motion & Gesture Engine",
        "Accelerometer-only threshold-crossing engine & JVM unit tests",
        StageStatus.COMPLETED,
      ),
      RoadmapStage(
        3,
        "Flashlight & Haptics",
        "CameraManager torch control & vibration-only pulses",
        StageStatus.COMPLETED,
      ),
      RoadmapStage(
        4,
        "Foreground Service",
        "specialUse monitoring, notification & lock-screen handling",
        StageStatus.COMPLETED,
      ),
      RoadmapStage(
        5,
        "Pocket Guard & Settings",
        "Proximity filter, DataStore prefs & boot recovery",
        StageStatus.COMPLETED,
      ),
      RoadmapStage(
        6,
        "QA, Battery & APK",
        "Full tests, privacy audit & installable Pixel 11 APK",
        StageStatus.COMPLETED,
      ),
    )

  companion object {
    private const val MAX_LOG_ENTRIES = 25
  }
}
