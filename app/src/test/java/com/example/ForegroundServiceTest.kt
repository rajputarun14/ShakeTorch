package com.example

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.choptorch.service.MonitoringStateHolder
import com.example.choptorch.service.TorchForegroundService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ForegroundServiceTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Before
  fun setUp() {
    MonitoringStateHolder.resetForStop()
  }

  @Test
  fun manifest_declares_special_use_service_and_zero_forbidden_permissions() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val requested = pkgInfo.requestedPermissions?.toSet() ?: emptySet()

    assertTrue(requested.contains(Manifest.permission.FOREGROUND_SERVICE))
    assertTrue(requested.contains(Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE))
    assertTrue(requested.contains(Manifest.permission.POST_NOTIFICATIONS))
    assertTrue(requested.contains(Manifest.permission.VIBRATE))

    assertFalse("INTERNET must never be declared", requested.contains(Manifest.permission.INTERNET))
    assertFalse("CAMERA must never be declared", requested.contains(Manifest.permission.CAMERA))
    assertFalse(
      "WAKE_LOCK must not be declared without proven hardware necessity",
      requested.contains(Manifest.permission.WAKE_LOCK),
    )

    val serviceInfo =
      context.packageManager.getServiceInfo(
        ComponentName(context, TorchForegroundService::class.java),
        PackageManager.GET_META_DATA,
      )
    assertFalse("Service must not be exported", serviceInfo.exported)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      assertEquals(
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        serviceInfo.foregroundServiceType,
      )
    }
  }

  @Test
  fun service_creates_notification_channel_and_stops_cleanly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val controller = Robolectric.buildService(TorchForegroundService::class.java).create()
    val service = controller.get()

    val nm = context.getSystemService(NotificationManager::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      assertNotNull(nm?.getNotificationChannel(TorchForegroundService.CHANNEL_ID))
    }

    val stopIntent =
      Intent(context, TorchForegroundService::class.java).apply {
        action = TorchForegroundService.ACTION_STOP
      }
    service.onStartCommand(stopIntent, 0, 1)
    assertFalse(MonitoringStateHolder.status.value.isRunning)

    controller.destroy()
  }

  @Test
  fun monitoring_control_card_is_visible_and_starts_stopped() {
    composeTestRule.onNodeWithTag("monitoring_control_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("toggle_monitoring_button").assertIsDisplayed()
    assertFalse(MonitoringStateHolder.status.value.isRunning)
  }
}
