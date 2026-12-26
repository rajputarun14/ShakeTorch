package com.example.choptorch.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.choptorch.service.ServiceRuntimeStatus
import com.example.ui.theme.InfoCyan
import com.example.ui.theme.InfoCyanContainer
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OnTorchAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldContainer
import com.example.ui.theme.TorchAmber
import com.example.ui.theme.WarningCoral
import com.example.ui.theme.WarningCoralContainer

@Composable
fun MonitoringControlCard(
  serviceStatus: ServiceRuntimeStatus,
  hasAccelerometer: Boolean,
  notificationPermissionMissing: Boolean,
  onToggleMonitoring: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val borderColor by
    animateColorAsState(
      targetValue =
        if (serviceStatus.isRunning) SignalEmerald.copy(alpha = 0.6f) else ObsidianOutlineSubtle,
      animationSpec = spring(),
      label = "monitor_border",
    )

  Card(
    modifier = modifier.fillMaxWidth().testTag("monitoring_control_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border = BorderStroke(1.dp, borderColor),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(40.dp)
                .clip(CircleShape)
                .background(
                  if (serviceStatus.isRunning) SignalEmeraldContainer else ObsidianBackground
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Shield,
              contentDescription = null,
              tint =
                if (serviceStatus.isRunning) {
                  SignalEmerald
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
              modifier = Modifier.size(20.dp),
            )
          }
          Column {
            Text(
              text = stringResource(R.string.section_monitoring),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                if (serviceStatus.isRunning) {
                  stringResource(R.string.monitoring_active_subtitle)
                } else {
                  stringResource(R.string.monitoring_idle_subtitle)
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ServicePill(
          text = if (serviceStatus.isRunning) "SERVICE ACTIVE" else "STOPPED",
          containerColor =
            if (serviceStatus.isRunning) SignalEmeraldContainer else ObsidianBackground,
          contentColor =
            if (serviceStatus.isRunning) SignalEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ServicePill(
          text = if (serviceStatus.isScreenOn) "SCREEN ON" else "SCREEN OFF",
          containerColor = InfoCyanContainer,
          contentColor = InfoCyan,
        )
        ServicePill(
          text = if (serviceStatus.usingWakeUpSensor) "WAKE-UP" else "STANDARD",
          containerColor = ObsidianBackground,
          contentColor = if (serviceStatus.usingWakeUpSensor) SignalEmerald else InfoCyan,
        )
      }

      if (serviceStatus.isRunning || serviceStatus.screenOffEventsReceived > 0 || serviceStatus.serviceTriggerCount > 0) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Service triggers: ${serviceStatus.serviceTriggerCount}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Screen-off events: ${serviceStatus.screenOffEventsReceived}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      serviceStatus.lastEventSummary?.let { summary ->
        Text(
          text = "Last event: $summary",
          style = MaterialTheme.typography.labelSmall,
          color = InfoCyan,
          modifier = Modifier.fillMaxWidth().testTag("last_service_event_summary"),
        )
      }

      if (notificationPermissionMissing) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = ObsidianBackground,
          border = BorderStroke(1.dp, TorchAmber.copy(alpha = 0.35f)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.NotificationsActive,
              contentDescription = null,
              tint = TorchAmber,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = stringResource(R.string.notif_permission_hint),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      serviceStatus.lastError?.let { error ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = WarningCoralContainer,
        ) {
          Text(
            text = error,
            style = MaterialTheme.typography.labelSmall,
            color = WarningCoral,
            modifier = Modifier.fillMaxWidth().padding(10.dp),
          )
        }
      }

      Button(
        onClick = onToggleMonitoring,
        enabled = hasAccelerometer || serviceStatus.isRunning,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("toggle_monitoring_button"),
        shape = RoundedCornerShape(14.dp),
        colors =
          if (serviceStatus.isRunning) {
            ButtonDefaults.buttonColors(
              containerColor = WarningCoralContainer,
              contentColor = WarningCoral,
            )
          } else {
            ButtonDefaults.buttonColors(
              containerColor = TorchAmber,
              contentColor = OnTorchAmber,
            )
          },
      ) {
        Icon(
          imageVector = Icons.Outlined.PowerSettingsNew,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            if (serviceStatus.isRunning) {
              stringResource(R.string.label_stop_monitoring)
            } else {
              stringResource(R.string.label_start_monitoring)
            },
          style = MaterialTheme.typography.titleSmall,
        )
      }

      Text(
        text = stringResource(R.string.monitoring_screen_off_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ServicePill(
  text: String,
  containerColor: Color,
  contentColor: Color,
) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = containerColor,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = contentColor,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
      maxLines = 1,
    )
  }
}
