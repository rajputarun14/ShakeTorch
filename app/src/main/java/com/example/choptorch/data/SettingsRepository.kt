package com.example.choptorch.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.choptorch.domain.ChopEngineConfig
import com.example.choptorch.domain.ChopSensitivity
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.chopTorchDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "choptorch_settings")

data class ChopTorchSettings(
  val sensitivity: ChopSensitivity = ChopSensitivity.BALANCED,
  val thresholdMps2: Float = ChopSensitivity.BALANCED.thresholdMps2,
  val requiredCrossings: Int = 3,
  val hapticsEnabled: Boolean = true,
  val pocketGuardEnabled: Boolean = true,
  val monitoringOptedIn: Boolean = false,
  val restoreOnBoot: Boolean = false,
) {
  fun toEngineConfig(): ChopEngineConfig =
    ChopEngineConfig(
      sensitivity = sensitivity,
      thresholdMps2 = thresholdMps2.coerceIn(
        ChopEngineConfig.MIN_THRESHOLD_MPS2,
        ChopEngineConfig.MAX_THRESHOLD_MPS2,
      ),
      requiredCrossings = requiredCrossings.coerceIn(
        ChopEngineConfig.MIN_CROSSINGS,
        ChopEngineConfig.MAX_CROSSINGS,
      ),
    )
}

/**
 * Local-only preferences repository backed by Jetpack DataStore.
 * No cloud backup, no network sync, no accounts.
 */
class SettingsRepository(private val context: Context) {

  val settings: Flow<ChopTorchSettings> =
    context.chopTorchDataStore.data
      .catch { error ->
        if (error is IOException) {
          emit(emptyPreferences())
        } else {
          throw error
        }
      }
      .map { prefs -> prefs.toSettings() }

  suspend fun readOnce(): ChopTorchSettings = settings.first()

  suspend fun setSensitivity(sensitivity: ChopSensitivity) {
    context.chopTorchDataStore.edit {
      it[KEY_SENSITIVITY] = sensitivity.name
      it[KEY_THRESHOLD_MPS2] = sensitivity.thresholdMps2
    }
  }

  suspend fun setThresholdMps2(threshold: Float) {
    val clamped =
      threshold.coerceIn(
        ChopEngineConfig.MIN_THRESHOLD_MPS2,
        ChopEngineConfig.MAX_THRESHOLD_MPS2,
      )
    context.chopTorchDataStore.edit { it[KEY_THRESHOLD_MPS2] = clamped }
  }

  suspend fun setRequiredCrossings(count: Int) {
    val clamped = count.coerceIn(ChopEngineConfig.MIN_CROSSINGS, ChopEngineConfig.MAX_CROSSINGS)
    context.chopTorchDataStore.edit { it[KEY_REQUIRED_CROSSINGS] = clamped }
  }

  suspend fun setHapticsEnabled(enabled: Boolean) {
    context.chopTorchDataStore.edit { it[KEY_HAPTICS_ENABLED] = enabled }
  }

  suspend fun setPocketGuardEnabled(enabled: Boolean) {
    context.chopTorchDataStore.edit { it[KEY_POCKET_GUARD_ENABLED] = enabled }
  }

  suspend fun setMonitoringOptedIn(optedIn: Boolean) {
    context.chopTorchDataStore.edit { it[KEY_MONITORING_OPTED_IN] = optedIn }
  }

  suspend fun setRestoreOnBoot(enabled: Boolean) {
    context.chopTorchDataStore.edit { it[KEY_RESTORE_ON_BOOT] = enabled }
  }

  private fun Preferences.toSettings(): ChopTorchSettings {
    val sensName = this[KEY_SENSITIVITY]
    val sensitivity =
      ChopSensitivity.entries.firstOrNull { it.name == sensName } ?: ChopSensitivity.BALANCED
    val threshold = this[KEY_THRESHOLD_MPS2] ?: sensitivity.thresholdMps2
    val crossings = this[KEY_REQUIRED_CROSSINGS] ?: 3
    return ChopTorchSettings(
      sensitivity = sensitivity,
      thresholdMps2 = threshold.coerceIn(
        ChopEngineConfig.MIN_THRESHOLD_MPS2,
        ChopEngineConfig.MAX_THRESHOLD_MPS2,
      ),
      requiredCrossings = crossings.coerceIn(
        ChopEngineConfig.MIN_CROSSINGS,
        ChopEngineConfig.MAX_CROSSINGS,
      ),
      hapticsEnabled = this[KEY_HAPTICS_ENABLED] ?: true,
      pocketGuardEnabled = this[KEY_POCKET_GUARD_ENABLED] ?: true,
      monitoringOptedIn = this[KEY_MONITORING_OPTED_IN] ?: false,
      restoreOnBoot = this[KEY_RESTORE_ON_BOOT] ?: false,
    )
  }

  companion object {
    private val KEY_SENSITIVITY = stringPreferencesKey("sensitivity")
    private val KEY_THRESHOLD_MPS2 = floatPreferencesKey("threshold_mps2")
    private val KEY_REQUIRED_CROSSINGS = intPreferencesKey("required_crossings")
    private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    private val KEY_POCKET_GUARD_ENABLED = booleanPreferencesKey("pocket_guard_enabled")
    private val KEY_MONITORING_OPTED_IN = booleanPreferencesKey("monitoring_opted_in")
    private val KEY_RESTORE_ON_BOOT = booleanPreferencesKey("restore_on_boot")
  }
}
