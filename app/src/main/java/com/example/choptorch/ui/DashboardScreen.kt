package com.example.choptorch.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.choptorch.hardware.DeviceCapabilityReport
import com.example.choptorch.hardware.SensorCapability
import com.example.ui.theme.InfoCyan
import com.example.ui.theme.InfoCyanContainer
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldContainer
import com.example.ui.theme.TorchAmber
import com.example.ui.theme.TorchAmberContainer
import com.example.ui.theme.TorchCream
import com.example.ui.theme.WarningCoral
import com.example.ui.theme.WarningCoralContainer

@Composable
fun DashboardScreen(
  uiState: DashboardUiState,
  onRefreshInspection: () -> Unit,
  onToggleMonitoring: () -> Unit,
  onToggleTorch: () -> Unit,
  onTorchStrengthChange: (Int) -> Unit,
  onHapticsEnabledChange: (Boolean) -> Unit,
  onTestHapticOn: () -> Unit,
  onTestHapticOff: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize().background(ObsidianBackground),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("dashboard_list"),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
          HeaderHero(
            report = uiState.capabilityReport,
            onRefreshInspection = onRefreshInspection,
          )
        }

        item {
          MonitoringControlCard(
            serviceStatus = uiState.serviceStatus,
            hasAccelerometer = uiState.hasAccelerometer,
            notificationPermissionMissing = uiState.notificationPermissionMissing,
            onToggleMonitoring = onToggleMonitoring,
          )
        }

        item {
          QuickTorchControlCard(
            torchState = uiState.torchState,
            hapticsEnabled = uiState.hapticsEnabled,
            hasVibrator = uiState.capabilityReport.hasVibrator,
            onToggleTorch = onToggleTorch,
            onStrengthChange = onTorchStrengthChange,
            onHapticsEnabledChange = onHapticsEnabledChange,
            onTestHapticOn = onTestHapticOn,
            onTestHapticOff = onTestHapticOff,
          )
        }

        item {
          DeviceProfileCard(report = uiState.capabilityReport)
        }

        item {
          SectionHeader(
            icon = Icons.Rounded.Sensors,
            title = stringResource(R.string.section_sensor_capabilities),
          )
        }

        item {
          SensorMatrixCard(sensors = uiState.capabilityReport.sensors)
        }

        item {
          SectionHeader(
            icon = Icons.Outlined.FlashOn,
            title = stringResource(R.string.section_torch_haptics),
          )
        }

        item {
          TorchAndHapticsCard(report = uiState.capabilityReport)
        }

        item {
          SectionHeader(
            icon = Icons.Outlined.Shield,
            title = stringResource(R.string.section_platform_notes),
          )
        }

        item {
          PolicyComplianceCard()
        }

        item {
          SectionHeader(
            icon = Icons.Outlined.Memory,
            title = stringResource(R.string.section_stage_roadmap),
          )
        }

        items(uiState.stages, key = { it.number }) { stage ->
          StageRoadmapItem(stage = stage)
        }

        item {
          Button(
            onClick = onRefreshInspection,
            modifier =
              Modifier.fillMaxWidth().height(52.dp).testTag("refresh_hardware_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = TorchAmberContainer,
                contentColor = TorchCream,
              ),
            border = BorderStroke(1.dp, TorchAmber.copy(alpha = 0.45f)),
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.label_refresh_inspection),
              style = MaterialTheme.typography.titleSmall,
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
        }
      }
    }
  }

@Composable
private fun HeaderHero(
  report: DeviceCapabilityReport,
  onRefreshInspection: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("stage1_hero_card"),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.radialGradient(
              colors = listOf(TorchAmber.copy(alpha = 0.22f), Color.Transparent),
              radius = 520f,
            )
          )
          .padding(20.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Image(
            painter = painterResource(id = R.drawable.choptorch_icon_fg_1798180583513),
            contentDescription = stringResource(R.string.cd_app_emblem),
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ObsidianBackground),
          )
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.headlineLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.subtitle_offline),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onRefreshInspection,
            modifier = Modifier.testTag("header_refresh_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = stringResource(R.string.cd_refresh_hardware),
              tint = TorchAmber,
              modifier = Modifier.size(22.dp),
            )
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StatusPill(
            text = stringResource(R.string.stage_1_banner),
            containerColor = TorchAmberContainer,
            contentColor = TorchCream,
          )
          StatusPill(
            text = if (report.hasRequiredHardware) "HW READY" else "CHECK HW",
            containerColor =
              if (report.hasRequiredHardware) SignalEmeraldContainer else WarningCoralContainer,
            contentColor = if (report.hasRequiredHardware) SignalEmerald else WarningCoral,
          )
        }

        Text(
          text = stringResource(R.string.stage_next_hint),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun DeviceProfileCard(report: DeviceCapabilityReport) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("device_profile_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.section_device_profile),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      SpecRow(
        label = stringResource(R.string.label_model),
        value = "${report.manufacturer} ${report.model} (${report.deviceCode})",
      )
      HorizontalDivider(color = ObsidianOutlineSubtle)
      SpecRow(
        label = stringResource(R.string.label_android_version),
        value = "Android ${report.androidRelease} · API ${report.sdkInt}",
      )
      Text(
        text = stringResource(R.string.env_note_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SensorMatrixCard(sensors: List<SensorCapability>) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("sensor_matrix_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
      sensors.forEachIndexed { index, sensor ->
        SensorRow(sensor = sensor)
        if (index < sensors.lastIndex) {
          HorizontalDivider(
            color = ObsidianOutlineSubtle,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SensorRow(sensor: SensorCapability) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      Icon(
        imageVector =
          if (sensor.isAvailable) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
        contentDescription = stringResource(R.string.cd_sensor_status),
        tint = if (sensor.isAvailable) SignalEmerald else WarningCoral,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column {
        Text(
          text = if (sensor.required) "${sensor.label} *" else sensor.label,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text =
            sensor.sensorName?.let { name ->
              val delay = sensor.minDelayMicros?.let { " · ${it}µs" } ?: ""
              "$name$delay"
            } ?: stringResource(R.string.label_status_missing),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (sensor.isAvailable) {
      Spacer(modifier = Modifier.width(8.dp))
      StatusPill(
        text =
          if (sensor.hasWakeUpVariant) {
            stringResource(R.string.label_wakeup)
          } else {
            stringResource(R.string.label_non_wakeup)
          },
        containerColor =
          if (sensor.hasWakeUpVariant) SignalEmeraldContainer else InfoCyanContainer,
        contentColor = if (sensor.hasWakeUpVariant) SignalEmerald else InfoCyan,
      )
    }
  }
}

@Composable
private fun TorchAndHapticsCard(report: DeviceCapabilityReport) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("torch_haptics_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SpecRow(
        label = stringResource(R.string.label_flash_feature),
        value =
          if (report.hasCameraFlashFeature) {
            stringResource(R.string.label_status_available)
          } else {
            stringResource(R.string.label_status_missing)
          },
        valueColor = if (report.hasCameraFlashFeature) SignalEmerald else WarningCoral,
      )
      HorizontalDivider(color = ObsidianOutlineSubtle)
      SpecRow(
        label = stringResource(R.string.label_torch_camera),
        value =
          report.torchCameraId?.let { id ->
            val strength =
              if (report.supportsTorchStrengthControl) {
                " · Strength 1..${report.maxTorchStrengthLevel}"
              } else {
                ""
              }
            "Camera #$id$strength"
          } ?: stringResource(R.string.label_status_missing),
        valueColor = if (report.torchCameraId != null) TorchAmber else WarningCoral,
      )
      HorizontalDivider(color = ObsidianOutlineSubtle)
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Outlined.Vibration,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.label_vibrator),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text =
            if (report.hasVibrator) {
              if (report.hasAmplitudeControl) "Ready · Amplitude" else "Ready · Basic"
            } else {
              stringResource(R.string.label_status_missing)
            },
          style = MaterialTheme.typography.labelMedium,
          color = if (report.hasVibrator) SignalEmerald else WarningCoral,
        )
      }
    }
  }
}

@Composable
private fun PolicyComplianceCard() {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("policy_compliance_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurfaceElevated),
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.CheckCircle,
          contentDescription = null,
          tint = SignalEmerald,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = stringResource(R.string.policy_summary_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        text = stringResource(R.string.policy_summary_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusPill("NO INTERNET", ObsidianBackground, SignalEmerald)
        StatusPill("NO CAMERA PERM", ObsidianBackground, SignalEmerald)
        StatusPill("specialUse FGS", ObsidianBackground, InfoCyan)
      }
    }
  }
}

@Composable
private fun StageRoadmapItem(stage: RoadmapStage) {
  val (icon, tint) =
    when (stage.status) {
      StageStatus.COMPLETED -> Icons.Rounded.CheckCircle to SignalEmerald
      StageStatus.NEXT -> Icons.Rounded.Schedule to TorchAmber
      StageStatus.PLANNED -> Icons.Rounded.RadioButtonUnchecked to MaterialTheme.colorScheme.onSurfaceVariant
    }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("roadmap_stage_${stage.number}"),
    shape = RoundedCornerShape(14.dp),
    color = if (stage.status == StageStatus.NEXT) TorchAmberContainer.copy(alpha = 0.35f) else ObsidianSurface,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (stage.status == StageStatus.NEXT) TorchAmber.copy(alpha = 0.4f) else ObsidianOutlineSubtle,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(32.dp)
            .clip(CircleShape)
            .background(ObsidianBackground),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Stage ${stage.number} · ${stage.title}",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stage.detail,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun SectionHeader(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = TorchAmber,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun SpecRow(
  label: String,
  value: String,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun StatusPill(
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
