package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.choptorch.hardware.DeviceCapabilityInspector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class Stage1CapabilityTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun inspector_returns_valid_report_without_throwing() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val report = DeviceCapabilityInspector(context).inspect()

    assertTrue(report.sdkInt > 0)
    assertNotNull(report.manufacturer)
    assertTrue(report.sensors.size == 5)
    assertTrue(report.inspectedAtMillis > 0L)
  }

  @Test
  fun manifest_declares_no_internet_or_camera_permissions() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val requested = pkgInfo.requestedPermissions?.toSet() ?: emptySet()

    assertFalse(
      "INTERNET permission must never be declared in ChopTorch",
      requested.contains(Manifest.permission.INTERNET),
    )
    assertFalse(
      "CAMERA permission must never be declared for setTorchMode",
      requested.contains(Manifest.permission.CAMERA),
    )
  }

  @Test
  fun dashboard_renders_stage1_sections() {
    composeTestRule.onNodeWithTag("stage1_hero_card").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("device_profile_card"))
    composeTestRule.onNodeWithTag("device_profile_card").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("sensor_matrix_card"))
    composeTestRule.onNodeWithTag("sensor_matrix_card").assertIsDisplayed()
  }
}
