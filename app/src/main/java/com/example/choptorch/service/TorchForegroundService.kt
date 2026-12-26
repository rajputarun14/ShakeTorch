package com.example.choptorch.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import com.example.MainActivity
import com.example.R
import com.example.choptorch.data.SettingsRepository
import com.example.choptorch.domain.ChopEngineConfig
import com.example.choptorch.domain.ChopEvent
import com.example.choptorch.domain.ChopSensitivity
import com.example.choptorch.hardware.FlashlightController
import com.example.choptorch.hardware.HapticFeedbackController
import com.example.choptorch.hardware.TorchResult
import com.example.choptorch.sensor.MotionDetector
import com.example.choptorch.sensor.PocketDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

sealed class ServiceStartResult {
  data object Started : ServiceStartResult()

  data class Blocked(val reason: String) : ServiceStartResult()
}

/**
 * Android-compliant `specialUse` foreground service that continuously monitors the IMU
 * accelerometer (zero gyroscope dependency) and toggles the flashlight when acceleration
 * crosses the configured threshold 2 or 3 times inside the timing window.
 *
 * Wake-lock policy: No permanent PARTIAL_WAKE_LOCK is acquired.
 */
class TorchForegroundService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private lateinit var settingsRepository: SettingsRepository
  private lateinit var pocketDetector: PocketDetector
  private lateinit var motionDetector: MotionDetector
  private lateinit var flashlightController: FlashlightController
  private lateinit var hapticController: HapticFeedbackController

  @Volatile
  private var pocketGuardEnabled = true
  private var activeSensitivity = ChopSensitivity.BALANCED
  private var thresholdMps2 = ChopSensitivity.BALANCED.thresholdMps2
  private var requiredCrossings = 3

  private var screenReceiverRegistered = false
  private var isScreenInteractive = true
  private var monitoringActive = false

  private val screenStateReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
          Intent.ACTION_SCREEN_ON,
          Intent.ACTION_USER_PRESENT -> {
            isScreenInteractive = true
            MonitoringStateHolder.update { it.copy(isScreenOn = true) }
            updateNotification()
          }
          Intent.ACTION_SCREEN_OFF -> {
            isScreenInteractive = false
            MonitoringStateHolder.update { it.copy(isScreenOn = false) }
            updateNotification()
          }
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    settingsRepository = SettingsRepository(applicationContext)
    flashlightController = FlashlightController(applicationContext)
    hapticController = HapticFeedbackController(applicationContext)
    pocketDetector =
      PocketDetector(
        context = applicationContext,
        onCoverageChanged = { covered ->
          motionDetector.onPocketStateChanged(covered && pocketGuardEnabled)
          MonitoringStateHolder.update { it.copy(isPocketCovered = covered && pocketGuardEnabled) }
        },
      )
    motionDetector =
      MotionDetector(
        context = applicationContext,
        initialConfig =
          ChopEngineConfig(
            sensitivity = activeSensitivity,
            thresholdMps2 = thresholdMps2,
            requiredCrossings = requiredCrossings,
          ),
        isPocketCovered = { pocketGuardEnabled && pocketDetector.isCovered },
      )

    createNotificationChannel()
    observeComponents()
    registerScreenReceiver()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        val fromNotification = intent.getBooleanExtra(EXTRA_PERSIST_STOP, false)
        if (fromNotification) {
          serviceScope.launch(Dispatchers.IO) { settingsRepository.setMonitoringOptedIn(false) }
        }
        stopMonitoringAndSelf()
        return START_NOT_STICKY
      }
      ACTION_TOGGLE_TORCH -> {
        ensureForeground()
        handleTorchToggle()
        updateNotification()
        return if (monitoringActive) START_STICKY else START_NOT_STICKY
      }
      ACTION_UPDATE_CONFIG -> {
        applyConfigFromIntent(intent)
        syncPocketListener()
        return if (monitoringActive) START_STICKY else START_NOT_STICKY
      }
      else -> {
        applyConfigFromIntent(intent)
        val enteredForeground = ensureForeground()
        if (!enteredForeground) {
          stopSelf()
          return START_NOT_STICKY
        }
        startMonitoring()
        return START_STICKY
      }
    }
  }

  override fun onDestroy() {
    stopMonitoringInternal()
    unregisterScreenReceiver()
    flashlightController.stopObserving()
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun observeComponents() {
    flashlightController.startObserving()

    serviceScope.launch {
      flashlightController.state.collect { torchState ->
        MonitoringStateHolder.update { it.copy(torchState = torchState) }
        if (monitoringActive) {
          updateNotification()
        }
      }
    }

    serviceScope.launch {
      motionDetector.telemetry.collect { telemetry ->
        if (monitoringActive && !isScreenInteractive) {
          MonitoringStateHolder.update {
            it.copy(
              usingWakeUpSensor = telemetry.usingWakeUpAccelerometer,
              screenOffEventsReceived = it.screenOffEventsReceived + 1,
            )
          }
        } else {
          MonitoringStateHolder.update {
            it.copy(usingWakeUpSensor = telemetry.usingWakeUpAccelerometer)
          }
        }
      }
    }

    serviceScope.launch {
      motionDetector.events.collect { event ->
        if (!monitoringActive) return@collect
        when (event) {
          is ChopEvent.CrossingDetected -> {
            val summary =
              String.format(
                Locale.US,
                "Shake %d/%d · %.1f m/s²",
                event.crossingIndex,
                event.requiredCrossings,
                event.peakMps2,
              )
            Log.i(TAG, summary)
            MonitoringStateHolder.update { it.copy(lastEventSummary = summary) }
          }
          is ChopEvent.DoubleChopTriggered -> {
            val summary =
              String.format(
                Locale.US,
                "Triggered %d× in %dms · max %.1f m/s²",
                event.crossings,
                event.elapsedMs,
                event.peakMps2,
              )
            Log.i(TAG, summary)
            MonitoringStateHolder.update {
              it.copy(
                serviceTriggerCount = it.serviceTriggerCount + 1,
                lastEventSummary = summary,
              )
            }
            handleTorchToggle()
            updateNotification()
          }
          is ChopEvent.Rejected -> {
            val summary =
              String.format(
                Locale.US,
                "Filtered: %s (%.1f m/s²)",
                event.reason.displayLabel,
                event.magnitudeMps2,
              )
            Log.d(TAG, summary)
            MonitoringStateHolder.update { it.copy(lastEventSummary = summary) }
          }
          ChopEvent.None -> Unit
        }
      }
    }
  }

  private fun applyConfigFromIntent(intent: Intent?) {
    intent?.getStringExtra(EXTRA_SENSITIVITY)?.let { name ->
      ChopSensitivity.entries.firstOrNull { it.name == name }?.let { activeSensitivity = it }
    }
    if (intent?.hasExtra(EXTRA_THRESHOLD_MPS2) == true) {
      thresholdMps2 =
        intent
          .getFloatExtra(EXTRA_THRESHOLD_MPS2, activeSensitivity.thresholdMps2)
          .coerceIn(ChopEngineConfig.MIN_THRESHOLD_MPS2, ChopEngineConfig.MAX_THRESHOLD_MPS2)
    }
    if (intent?.hasExtra(EXTRA_REQUIRED_CROSSINGS) == true) {
      requiredCrossings =
        intent
          .getIntExtra(EXTRA_REQUIRED_CROSSINGS, 3)
          .coerceIn(ChopEngineConfig.MIN_CROSSINGS, ChopEngineConfig.MAX_CROSSINGS)
    }
    if (intent?.hasExtra(EXTRA_HAPTICS_ENABLED) == true) {
      hapticController.enabled = intent.getBooleanExtra(EXTRA_HAPTICS_ENABLED, true)
    }
    if (intent?.hasExtra(EXTRA_POCKET_GUARD_ENABLED) == true) {
      pocketGuardEnabled = intent.getBooleanExtra(EXTRA_POCKET_GUARD_ENABLED, true)
    }

    motionDetector.updateConfig(
      ChopEngineConfig(
        sensitivity = activeSensitivity,
        thresholdMps2 = thresholdMps2,
        requiredCrossings = requiredCrossings,
      )
    )

    MonitoringStateHolder.update {
      it.copy(
        activeSensitivity = activeSensitivity,
        hapticsEnabled = hapticController.enabled,
        pocketGuardEnabled = pocketGuardEnabled,
        isPocketCovered = pocketGuardEnabled && pocketDetector.isCovered,
      )
    }
  }

  private fun syncPocketListener() {
    if (!monitoringActive) return
    if (pocketGuardEnabled) {
      pocketDetector.start()
    } else {
      pocketDetector.stop()
      motionDetector.onPocketStateChanged(false)
    }
  }

  private fun startMonitoring() {
    val pm = getSystemService(PowerManager::class.java)
    isScreenInteractive = pm?.isInteractive ?: true

    val started = motionDetector.start(MotionDetector.DEFAULT_SAMPLING_PERIOD_US)
    monitoringActive = started
    if (started && pocketGuardEnabled) {
      pocketDetector.start()
    }

    val errorMsg =
      if (started) null else "Accelerometer unavailable; monitoring could not start"
    MonitoringStateHolder.update {
      it.copy(
        isRunning = started,
        isScreenOn = isScreenInteractive,
        usingWakeUpSensor = motionDetector.telemetry.value.usingWakeUpAccelerometer,
        pocketGuardEnabled = pocketGuardEnabled,
        isPocketCovered = pocketGuardEnabled && pocketDetector.isCovered,
        screenOffEventsReceived = 0,
        lastError = errorMsg,
        startedAtMillis = if (started) System.currentTimeMillis() else null,
      )
    }
    if (!started) {
      stopMonitoringAndSelf(errorMsg)
    } else {
      updateNotification()
    }
  }

  private fun stopMonitoringInternal() {
    monitoringActive = false
    motionDetector.stop()
    pocketDetector.stop()
  }

  private fun stopMonitoringAndSelf(error: String? = null) {
    stopMonitoringInternal()
    MonitoringStateHolder.resetForStop(lastError = error)
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun handleTorchToggle() {
    when (val result = flashlightController.toggle()) {
      is TorchResult.Success -> {
        val vibrated =
          if (result.isOn) {
            hapticController.playTorchOn()
          } else {
            hapticController.playTorchOff()
          }
        Log.i(TAG, "Torch toggled -> on=${result.isOn}, vibrated=$vibrated")
      }
      is TorchResult.Unavailable -> {
        Log.w(TAG, "Torch unavailable: ${result.reason}")
        hapticController.playError()
      }
      is TorchResult.Error -> {
        Log.w(TAG, "Torch error: ${result.message}")
        hapticController.playError()
      }
    }
  }

  private fun ensureForeground(): Boolean {
    return try {
      val notification = buildNotification()
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        startForeground(
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
      true
    } catch (e: Exception) {
      val message =
        if (
          Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            e is ForegroundServiceStartNotAllowedException
        ) {
          "Android blocked background service start. Open ChopTorch and start manually."
        } else {
          "Failed to enter foreground mode: ${e.message ?: "unknown error"}"
        }
      MonitoringStateHolder.resetForStop(lastError = message)
      false
    }
  }

  private fun updateNotification() {
    val nm = getSystemService(NotificationManager::class.java) ?: return
    nm.notify(NOTIFICATION_ID, buildNotification())
  }

  private fun buildNotification(): Notification {
    val isTorchOn = flashlightController.state.value.isTorchOn
    val title =
      if (isTorchOn) {
        getString(R.string.notif_title_torch_on)
      } else {
        getString(R.string.notif_title_monitoring)
      }
    val sensorLabel =
      if (motionDetector.telemetry.value.usingWakeUpAccelerometer) {
        getString(R.string.label_wakeup)
      } else {
        getString(R.string.label_non_wakeup)
      }
    val contentText =
      if (isScreenInteractive) {
        "${requiredCrossings}× threshold (${"%.1f".format(thresholdMps2)} m/s²) · $sensorLabel"
      } else {
        "Screen off · ${requiredCrossings}× accel · $sensorLabel"
      }

    val openIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        this,
        REQUEST_OPEN_APP,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val toggleIntent =
      Intent(this, TorchForegroundService::class.java).apply { action = ACTION_TOGGLE_TORCH }
    val togglePendingIntent =
      PendingIntent.getService(
        this,
        REQUEST_TOGGLE_TORCH,
        toggleIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopIntent =
      Intent(this, TorchForegroundService::class.java).apply {
        action = ACTION_STOP
        putExtra(EXTRA_PERSIST_STOP, true)
      }
    val stopPendingIntent =
      PendingIntent.getService(
        this,
        REQUEST_STOP,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher_round)
      .setContentTitle(title)
      .setContentText(contentText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setContentIntent(openPendingIntent)
      .addAction(
        0,
        if (isTorchOn) getString(R.string.label_torch_off) else getString(R.string.label_torch_on),
        togglePendingIntent,
      )
      .addAction(0, getString(R.string.label_stop), stopPendingIntent)
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          getString(R.string.notif_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = getString(R.string.notif_channel_desc)
          setShowBadge(false)
          enableVibration(false)
          setSound(null, null)
        }
      getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }
  }

  private fun registerScreenReceiver() {
    if (screenReceiverRegistered) return
    val filter =
      IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_USER_PRESENT)
      }
    ContextCompat.registerReceiver(
      this,
      screenStateReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    screenReceiverRegistered = true
  }

  private fun unregisterScreenReceiver() {
    if (!screenReceiverRegistered) return
    try {
      unregisterReceiver(screenStateReceiver)
    } catch (_: IllegalArgumentException) {
      // Already unregistered
    } finally {
      screenReceiverRegistered = false
    }
  }

  companion object {
    private const val TAG = "ChopTorchService"
    const val CHANNEL_ID = "choptorch_monitor"
    const val NOTIFICATION_ID = 4101

    const val ACTION_START = "com.example.choptorch.action.START_MONITORING"
    const val ACTION_STOP = "com.example.choptorch.action.STOP_MONITORING"
    const val ACTION_TOGGLE_TORCH = "com.example.choptorch.action.TOGGLE_TORCH"
    const val ACTION_UPDATE_CONFIG = "com.example.choptorch.action.UPDATE_CONFIG"

    const val EXTRA_SENSITIVITY = "extra_sensitivity"
    const val EXTRA_THRESHOLD_MPS2 = "extra_threshold_mps2"
    const val EXTRA_REQUIRED_CROSSINGS = "extra_required_crossings"
    const val EXTRA_HAPTICS_ENABLED = "extra_haptics_enabled"
    const val EXTRA_POCKET_GUARD_ENABLED = "extra_pocket_guard_enabled"
    const val EXTRA_PERSIST_STOP = "extra_persist_stop"

    private const val REQUEST_OPEN_APP = 100
    private const val REQUEST_TOGGLE_TORCH = 101
    private const val REQUEST_STOP = 102

    fun start(
      context: Context,
      sensitivity: ChopSensitivity,
      thresholdMps2: Float,
      requiredCrossings: Int,
      hapticsEnabled: Boolean,
      pocketGuardEnabled: Boolean = true,
    ): ServiceStartResult {
      val intent =
        Intent(context, TorchForegroundService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_SENSITIVITY, sensitivity.name)
          putExtra(EXTRA_THRESHOLD_MPS2, thresholdMps2)
          putExtra(EXTRA_REQUIRED_CROSSINGS, requiredCrossings)
          putExtra(EXTRA_HAPTICS_ENABLED, hapticsEnabled)
          putExtra(EXTRA_POCKET_GUARD_ENABLED, pocketGuardEnabled)
        }
      return try {
        ContextCompat.startForegroundService(context, intent)
        ServiceStartResult.Started
      } catch (e: Exception) {
        val reason =
          if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
              e is ForegroundServiceStartNotAllowedException
          ) {
            "System blocked foreground service start from background."
          } else {
            e.message ?: "Unable to start monitoring service"
          }
        MonitoringStateHolder.resetForStop(lastError = reason)
        ServiceStartResult.Blocked(reason)
      }
    }

    fun updateConfig(
      context: Context,
      sensitivity: ChopSensitivity,
      thresholdMps2: Float,
      requiredCrossings: Int,
      hapticsEnabled: Boolean,
      pocketGuardEnabled: Boolean,
    ) {
      if (!MonitoringStateHolder.status.value.isRunning) return
      val intent =
        Intent(context, TorchForegroundService::class.java).apply {
          action = ACTION_UPDATE_CONFIG
          putExtra(EXTRA_SENSITIVITY, sensitivity.name)
          putExtra(EXTRA_THRESHOLD_MPS2, thresholdMps2)
          putExtra(EXTRA_REQUIRED_CROSSINGS, requiredCrossings)
          putExtra(EXTRA_HAPTICS_ENABLED, hapticsEnabled)
          putExtra(EXTRA_POCKET_GUARD_ENABLED, pocketGuardEnabled)
        }
      context.startService(intent)
    }

    fun stop(context: Context) {
      val intent =
        Intent(context, TorchForegroundService::class.java).apply { action = ACTION_STOP }
      context.startService(intent)
    }
  }
}
