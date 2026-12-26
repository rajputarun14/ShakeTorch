package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class Stage6PrivacyAndIntegrationTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun final_manifest_contains_strictly_minimal_offline_permissions() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val requested = pkgInfo.requestedPermissions?.toSet() ?: emptySet()

    val requiredPermissions =
      setOf(
        Manifest.permission.VIBRATE,
        Manifest.permission.FOREGROUND_SERVICE,
        Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE,
        Manifest.permission.POST_NOTIFICATIONS,
        Manifest.permission.RECEIVE_BOOT_COMPLETED,
      )
    assertTrue(
      "Missing required permissions: ${requiredPermissions - requested}",
      requested.containsAll(requiredPermissions),
    )

    val forbiddenPermissions =
      setOf(
        Manifest.permission.INTERNET,
        Manifest.permission.ACCESS_NETWORK_STATE,
        Manifest.permission.CAMERA,
        Manifest.permission.WAKE_LOCK,
        Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.RECORD_AUDIO,
      )
    val violated = requested.intersect(forbiddenPermissions)
    assertTrue("Forbidden permissions found in manifest: $violated", violated.isEmpty())
  }

  @Test
  fun full_three_tab_navigation_flow_works_end_to_end() {
    composeTestRule.onNodeWithTag("stage1_hero_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("monitoring_control_card").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_diagnostics").performClick()
    composeTestRule.onNodeWithTag("diagnostics_header_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("waveform_card").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
    composeTestRule.onNodeWithTag("settings_gesture_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_protection_card").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_overview").performClick()
    composeTestRule.onNodeWithTag("stage1_hero_card").assertIsDisplayed()
  }
}
