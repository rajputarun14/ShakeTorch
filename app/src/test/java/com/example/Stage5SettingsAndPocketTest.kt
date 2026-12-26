package com.example

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.choptorch.data.SettingsRepository
import com.example.choptorch.domain.ChopSensitivity
import com.example.choptorch.sensor.PocketDetector
import com.example.choptorch.service.BootCompletedReceiver
import com.example.choptorch.service.MonitoringStateHolder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class Stage5SettingsAndPocketTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun pocket_proximity_threshold_handles_binary_and_continuous_sensors() {
    // Binary sensor (0 cm = near, 5 cm = far)
    assertTrue(PocketDetector.isProximityNear(distanceCm = 0f, maxRangeCm = 5f))
    assertFalse(PocketDetector.isProximityNear(distanceCm = 5f, maxRangeCm = 5f))

    // Continuous sensor (max 10 cm)
    assertTrue(PocketDetector.isProximityNear(distanceCm = 2.4f, maxRangeCm = 10f))
    assertFalse(PocketDetector.isProximityNear(distanceCm = 6.5f, maxRangeCm = 10f))

    // Invalid negative value safely treated as uncovered
    assertFalse(PocketDetector.isProximityNear(distanceCm = -1f, maxRangeCm = 5f))
  }

  @Test
  fun pocket_detector_starts_and_stops_safely_without_sensor() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val detector = PocketDetector(context)
    detector.start()
    detector.stop()
    assertFalse(detector.isCovered)
  }

  @Test
  fun settings_repository_persists_all_preferences_locally() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = SettingsRepository(context)

    repo.setSensitivity(ChopSensitivity.LOW)
    repo.setThresholdMps2(14.5f)
    repo.setRequiredCrossings(3)
    repo.setHapticsEnabled(false)
    repo.setPocketGuardEnabled(false)
    repo.setMonitoringOptedIn(true)
    repo.setRestoreOnBoot(true)

    val loaded = repo.readOnce()
    assertEquals(ChopSensitivity.LOW, loaded.sensitivity)
    assertEquals(14.5f, loaded.thresholdMps2, 0.01f)
    assertEquals(3, loaded.requiredCrossings)
    assertFalse(loaded.hapticsEnabled)
    assertFalse(loaded.pocketGuardEnabled)
    assertTrue(loaded.monitoringOptedIn)
    assertTrue(loaded.restoreOnBoot)
  }

  @Test
  fun manifest_declares_boot_receiver_without_restricted_permissions() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val requested = pkgInfo.requestedPermissions?.toSet() ?: emptySet()

    assertTrue(requested.contains(Manifest.permission.RECEIVE_BOOT_COMPLETED))
    assertFalse(requested.contains(Manifest.permission.INTERNET))
    assertFalse(requested.contains(Manifest.permission.CAMERA))
    assertFalse(requested.contains(Manifest.permission.WAKE_LOCK))
    assertFalse(requested.contains(Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS))

    val receiverInfo =
      context.packageManager.getReceiverInfo(
        ComponentName(context, BootCompletedReceiver::class.java),
        PackageManager.GET_META_DATA,
      )
    assertTrue(receiverInfo.exported)
  }

  @Test
  fun boot_receiver_ignores_unrelated_intents() {
    MonitoringStateHolder.resetForStop()
    val context = ApplicationProvider.getApplicationContext<Context>()
    BootCompletedReceiver().onReceive(context, Intent("com.example.UNRELATED"))
    assertFalse(MonitoringStateHolder.status.value.isRunning)
  }

  @Test
  fun settings_tab_renders_protection_and_battery_guidance_cards() {
    composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
    composeTestRule.onNodeWithTag("settings_gesture_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_protection_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pocket_guard_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("restore_on_boot_switch").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("battery_guidance_card"))
    composeTestRule.onNodeWithTag("battery_guidance_card").assertIsDisplayed()
  }
}
