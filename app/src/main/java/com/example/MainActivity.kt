package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.choptorch.ui.DashboardScreen
import com.example.choptorch.ui.DashboardViewModel
import com.example.choptorch.ui.DiagnosticsScreen
import com.example.choptorch.ui.SettingsScreen
import com.example.ui.theme.ChopTorchTheme
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TorchAmber
import com.example.ui.theme.TorchAmberContainer
import com.example.ui.theme.TorchCream

private enum class ChopTorchTab {
  OVERVIEW,
  DIAGNOSTICS,
  SETTINGS,
}

class MainActivity : ComponentActivity() {
  private val dashboardViewModel: DashboardViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      ChopTorchTheme {
        val context = LocalContext.current
        val uiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
        var currentTab by rememberSaveable { mutableStateOf(ChopTorchTab.OVERVIEW) }

        val notificationPermissionLauncher =
          rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
          ) { granted ->
            dashboardViewModel.setNotificationPermissionMissing(!granted)
            dashboardViewModel.toggleBackgroundMonitoring()
          }

        LaunchedEffect(Unit) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted =
              ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
              ) == PackageManager.PERMISSION_GRANTED
            dashboardViewModel.setNotificationPermissionMissing(!granted)
          }
        }

        val onToggleMonitoringClick: () -> Unit = {
          if (
            !uiState.serviceStatus.isRunning &&
              Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
              ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
              ) != PackageManager.PERMISSION_GRANTED
          ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          } else {
            dashboardViewModel.toggleBackgroundMonitoring()
          }
        }

        if (currentTab != ChopTorchTab.OVERVIEW) {
          BackHandler { currentTab = ChopTorchTab.OVERVIEW }
        }

        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = ObsidianBackground,
          contentWindowInsets = WindowInsets.safeDrawing,
          bottomBar = {
            NavigationBar(
              containerColor = ObsidianSurface,
              modifier = Modifier.testTag("bottom_nav_bar"),
            ) {
              NavigationBarItem(
                selected = currentTab == ChopTorchTab.OVERVIEW,
                onClick = { currentTab = ChopTorchTab.OVERVIEW },
                icon = {
                  Icon(
                    imageVector =
                      if (currentTab == ChopTorchTab.OVERVIEW) {
                        Icons.Rounded.Home
                      } else {
                        Icons.Outlined.Home
                      },
                    contentDescription = stringResource(R.string.nav_overview),
                  )
                },
                label = { Text(stringResource(R.string.nav_overview)) },
                modifier = Modifier.testTag("nav_tab_overview"),
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = TorchCream,
                    selectedTextColor = TorchAmber,
                    indicatorColor = TorchAmberContainer,
                  ),
              )
              NavigationBarItem(
                selected = currentTab == ChopTorchTab.DIAGNOSTICS,
                onClick = { currentTab = ChopTorchTab.DIAGNOSTICS },
                icon = {
                  Icon(
                    imageVector =
                      if (currentTab == ChopTorchTab.DIAGNOSTICS) {
                        Icons.Rounded.GraphicEq
                      } else {
                        Icons.Outlined.GraphicEq
                      },
                    contentDescription = stringResource(R.string.nav_diagnostics),
                  )
                },
                label = { Text(stringResource(R.string.nav_diagnostics)) },
                modifier = Modifier.testTag("nav_tab_diagnostics"),
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = TorchCream,
                    selectedTextColor = TorchAmber,
                    indicatorColor = TorchAmberContainer,
                  ),
              )
              NavigationBarItem(
                selected = currentTab == ChopTorchTab.SETTINGS,
                onClick = { currentTab = ChopTorchTab.SETTINGS },
                icon = {
                  Icon(
                    imageVector =
                      if (currentTab == ChopTorchTab.SETTINGS) {
                        Icons.Rounded.Settings
                      } else {
                        Icons.Outlined.Settings
                      },
                    contentDescription = stringResource(R.string.nav_settings),
                  )
                },
                label = { Text(stringResource(R.string.nav_settings)) },
                modifier = Modifier.testTag("nav_tab_settings"),
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = TorchCream,
                    selectedTextColor = TorchAmber,
                    indicatorColor = TorchAmberContainer,
                  ),
              )
            }
          },
        ) { innerPadding ->
          when (currentTab) {
            ChopTorchTab.OVERVIEW ->
              DashboardScreen(
                uiState = uiState,
                onRefreshInspection = dashboardViewModel::refreshInspection,
                onToggleMonitoring = onToggleMonitoringClick,
                onToggleTorch = dashboardViewModel::toggleTorchManually,
                onTorchStrengthChange = dashboardViewModel::setTorchStrength,
                onHapticsEnabledChange = dashboardViewModel::setHapticsEnabled,
                onTestHapticOn = dashboardViewModel::testHapticOn,
                onTestHapticOff = dashboardViewModel::testHapticOff,
                modifier = Modifier.padding(innerPadding),
              )
            ChopTorchTab.DIAGNOSTICS ->
              DiagnosticsScreen(
                telemetry = uiState.motionTelemetry,
                selectedSensitivity = uiState.selectedSensitivity,
                thresholdMps2 = uiState.settings.thresholdMps2,
                requiredCrossings = uiState.settings.requiredCrossings,
                eventLog = uiState.gestureEventLog,
                isTorchOn = uiState.torchState.isTorchOn,
                isServiceRunning = uiState.serviceStatus.isRunning,
                motoCaptureState = uiState.motoCaptureState,
                onToggleListening = dashboardViewModel::toggleSensorPreview,
                onSelectSensitivity = dashboardViewModel::selectSensitivity,
                onThresholdChange = dashboardViewModel::setThresholdMps2,
                onRequiredCrossingsChange = dashboardViewModel::setRequiredCrossings,
                onClearLog = dashboardViewModel::clearEventLog,
                onToggleMotoCapture = dashboardViewModel::toggleMotoCapture,
                onClearMotoCaptures = dashboardViewModel::clearMotoCaptures,
                modifier = Modifier.padding(innerPadding),
              )
            ChopTorchTab.SETTINGS ->
              SettingsScreen(
                settings = uiState.settings,
                hasProximitySensor = uiState.hasProximitySensor,
                isPocketCovered = uiState.isPocketCovered,
                isIgnoringBatteryOptimizations = uiState.isIgnoringBatteryOptimizations,
                onSelectSensitivity = dashboardViewModel::selectSensitivity,
                onThresholdChange = dashboardViewModel::setThresholdMps2,
                onRequiredCrossingsChange = dashboardViewModel::setRequiredCrossings,
                onPocketGuardChange = dashboardViewModel::setPocketGuardEnabled,
                onHapticsChange = dashboardViewModel::setHapticsEnabled,
                onRestoreOnBootChange = dashboardViewModel::setRestoreOnBoot,
                modifier = Modifier.padding(innerPadding),
              )
          }
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    dashboardViewModel.refreshBatteryStatus()
  }
}
