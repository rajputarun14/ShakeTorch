package com.example.choptorch.service

import com.example.choptorch.domain.ChopSensitivity
import com.example.choptorch.hardware.TorchState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ServiceRuntimeStatus(
  val isRunning: Boolean = false,
  val isScreenOn: Boolean = true,
  val usingWakeUpSensor: Boolean = false,
  val isPocketCovered: Boolean = false,
  val pocketGuardEnabled: Boolean = true,
  val screenOffEventsReceived: Int = 0,
  val serviceTriggerCount: Int = 0,
  val activeSensitivity: ChopSensitivity = ChopSensitivity.BALANCED,
  val hapticsEnabled: Boolean = true,
  val lastEventSummary: String? = null,
  val lastError: String? = null,
  val startedAtMillis: Long? = null,
  val torchState: TorchState = TorchState(),
)

/**
 * In-process state hub connecting [TorchForegroundService] with the Compose UI layer
 * without leaking Activity/Service references or requiring bound-service boilerplate.
 */
object MonitoringStateHolder {
  private val _status = MutableStateFlow(ServiceRuntimeStatus())
  val status: StateFlow<ServiceRuntimeStatus> = _status.asStateFlow()

  fun update(transform: (ServiceRuntimeStatus) -> ServiceRuntimeStatus) {
    _status.update(transform)
  }

  fun resetForStop(lastError: String? = null) {
    _status.update { current ->
      current.copy(
        isRunning = false,
        isPocketCovered = false,
        lastError = lastError,
        startedAtMillis = null,
      )
    }
  }
}
