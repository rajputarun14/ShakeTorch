package com.example.choptorch.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.choptorch.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restores [TorchForegroundService] after device reboot or app update ONLY when the user has
 * explicitly enabled [restoreOnBoot] AND previously left monitoring active ([monitoringOptedIn]).
 *
 * Gracefully records any Android 15–17 background-start restriction without crashing.
 */
class BootCompletedReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context?, intent: Intent?) {
    val ctx = context ?: return
    val action = intent?.action ?: return
    if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
      return
    }

    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val settings = SettingsRepository(ctx.applicationContext).readOnce()
        if (settings.restoreOnBoot && settings.monitoringOptedIn) {
          TorchForegroundService.start(
            context = ctx.applicationContext,
            sensitivity = settings.sensitivity,
            thresholdMps2 = settings.thresholdMps2,
            requiredCrossings = settings.requiredCrossings,
            hapticsEnabled = settings.hapticsEnabled,
            pocketGuardEnabled = settings.pocketGuardEnabled,
          )
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
