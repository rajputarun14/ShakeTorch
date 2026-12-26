package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.choptorch.hardware.FlashlightController
import com.example.choptorch.hardware.HapticFeedbackController
import com.example.choptorch.hardware.TorchResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class FlashlightAndHapticsTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun flashlight_controller_handles_missing_camera_flash_safely() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val controller = FlashlightController(context)

    controller.startObserving()
    val result = controller.setTorch(true)
    if (!controller.state.value.isAvailable) {
      assertTrue(result is TorchResult.Unavailable || result is TorchResult.Error)
    }
    controller.stopObserving()
  }

  @Test
  fun haptic_controller_respects_enabled_toggle_and_never_throws() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val haptics = HapticFeedbackController(context)

    haptics.enabled = false
    assertFalse(haptics.playTorchOn())
    assertFalse(haptics.playTorchOff())
    assertFalse(haptics.playError())

    haptics.enabled = true
    // Safe execution even without physical vibrator motor in Robolectric
    haptics.playTorchOn()
    haptics.playTorchOff()
    haptics.playError()
  }

  @Test
  fun manifest_declares_vibrate_but_never_internet_or_camera() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val requested = pkgInfo.requestedPermissions?.toSet() ?: emptySet()

    assertTrue("VIBRATE permission required for Stage 3", requested.contains(Manifest.permission.VIBRATE))
    assertFalse(requested.contains(Manifest.permission.INTERNET))
    assertFalse(requested.contains(Manifest.permission.CAMERA))
  }

  @Test
  fun quick_torch_card_and_haptics_switch_render_on_overview() {
    composeTestRule
      .onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("quick_torch_card"))
    composeTestRule.onNodeWithTag("quick_torch_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("manual_torch_toggle_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("haptics_enabled_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("haptics_enabled_switch").performClick()
    composeTestRule.onNodeWithTag("haptics_enabled_switch").assertIsDisplayed()
  }
}
