package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.choptorch.domain.ChopEngineConfig
import com.example.choptorch.domain.ChopSensitivity
import com.example.choptorch.sensor.MotionDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class MotionDetectorAndDiagnosticsTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun motion_detector_handles_start_stop_and_config_safely() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val detector = MotionDetector(context)

    assertFalse(detector.isListening)
    detector.updateConfig(ChopEngineConfig.forSensitivity(ChopSensitivity.HIGH))
    assertEquals(ChopSensitivity.HIGH, detector.telemetry.value.config.sensitivity)

    // Under Robolectric without mocked sensors, start() returns false cleanly and never throws
    detector.start()
    detector.stop()
    assertFalse(detector.isListening)
  }

  @Test
  fun diagnostics_tab_renders_waveform_and_sensitivity_controls() {
    composeTestRule.onNodeWithTag("nav_tab_diagnostics").performClick()
    composeTestRule.onNodeWithTag("diagnostics_header_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("moto_capture_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("diagnostics_list").performScrollToNode(hasTestTag("waveform_card"))
    composeTestRule.onNodeWithTag("waveform_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("diagnostics_list").performScrollToNode(hasTestTag("sensitivity_card"))
    composeTestRule.onNodeWithTag("sensitivity_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sensitivity_chip_high").performClick()
    composeTestRule.onNodeWithTag("diagnostics_list").performScrollToNode(hasTestTag("live_vectors_card"))
    composeTestRule.onNodeWithTag("live_vectors_card").assertIsDisplayed()
  }
}
