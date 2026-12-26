package com.example.choptorch.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.choptorch.data.ChopTorchSettings
import com.example.choptorch.domain.ChopEngineConfig
import com.example.choptorch.domain.ChopSensitivity
import com.example.ui.theme.InfoCyan
import com.example.ui.theme.InfoCyanContainer
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.OnTorchAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldContainer
import com.example.ui.theme.TorchAmber
import com.example.ui.theme.TorchAmberContainer
import com.example.ui.theme.TorchCream
import com.example.ui.theme.WarningCoral
import java.util.Locale

@Composable
fun SettingsScreen(
  settings: ChopTorchSettings,
  hasProximitySensor: Boolean,
  isPocketCovered: Boolean,
  isIgnoringBatteryOptimizations: Boolean,
  onSelectSensitivity: (ChopSensitivity) -> Unit,
  onThresholdChange: (Float) -> Unit,
  onRequiredCrossingsChange: (Int) -> Unit,
  onPocketGuardChange: (Boolean) -> Unit,
  onHapticsChange: (Boolean) -> Unit,
  onRestoreOnBootChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current

  Box(
    modifier = modifier.fillMaxSize().background(ObsidianBackground),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("settings_list"),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = stringResource(R.string.title_settings),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.subtitle_settings),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      item {
        Card(
          modifier = Modifier.fillMaxWidth().testTag("settings_gesture_card"),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
          border = BorderStroke(1.dp, ObsidianOutlineSubtle),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SettingsSectionTitle(
              icon = Icons.Outlined.Tune,
              title = stringResource(R.string.section_sensitivity_tuning),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ChopSensitivity.entries.forEach { preset ->
                FilterChip(
                  selected = settings.sensitivity == preset,
                  onClick = { onSelectSensitivity(preset) },
                  label = {
                    Text(
                      text = preset.label,
                      style = MaterialTheme.typography.labelMedium,
                      maxLines = 1,
                    )
                  },
                  modifier =
                    Modifier.weight(1f)
                      .testTag("settings_sensitivity_${preset.name.lowercase()}"),
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = TorchAmberContainer,
                      selectedLabelColor = TorchCream,
                    ),
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.label_threshold_limit),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = String.format(Locale.US, "%.1f m/s²", settings.thresholdMps2),
                style = MaterialTheme.typography.labelLarge,
                color = TorchAmber,
              )
            }
            Slider(
              value =
                settings.thresholdMps2.coerceIn(
                  ChopEngineConfig.MIN_THRESHOLD_MPS2,
                  ChopEngineConfig.MAX_THRESHOLD_MPS2,
                ),
              onValueChange = onThresholdChange,
              valueRange = ChopEngineConfig.MIN_THRESHOLD_MPS2..ChopEngineConfig.MAX_THRESHOLD_MPS2,
              modifier = Modifier.fillMaxWidth().testTag("settings_threshold_slider"),
              colors =
                SliderDefaults.colors(
                  thumbColor = TorchAmber,
                  activeTrackColor = TorchAmber,
                  inactiveTrackColor = ObsidianSurfaceElevated,
                ),
            )

            HorizontalDivider(color = ObsidianOutlineSubtle)

            Text(
              text = stringResource(R.string.label_required_crossings),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(
                ChopEngineConfig.MIN_CROSSINGS to R.string.label_crossings_2,
                ChopEngineConfig.MAX_CROSSINGS to R.string.label_crossings_3,
              ).forEach { (count, labelRes) ->
                FilterChip(
                  selected = settings.requiredCrossings == count,
                  onClick = { onRequiredCrossingsChange(count) },
                  label = {
                    Text(
                      text = stringResource(labelRes),
                      style = MaterialTheme.typography.labelMedium,
                      maxLines = 1,
                    )
                  },
                  modifier = Modifier.weight(1f).testTag("settings_crossings_chip_$count"),
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = TorchAmberContainer,
                      selectedLabelColor = TorchCream,
                    ),
                )
              }
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = SignalEmerald,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text =
                  "${stringResource(R.string.label_accel_only_note)} · ${stringResource(R.string.subtitle_crossings_hint)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      item {
        Card(
          modifier = Modifier.fillMaxWidth().testTag("settings_protection_card"),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
          border = BorderStroke(1.dp, ObsidianOutlineSubtle),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              SettingsSectionTitle(
                icon = Icons.Outlined.Lock,
                title = stringResource(R.string.section_protection_feedback),
              )
              val (pillText, bg, fg) =
                when {
                  !hasProximitySensor -> Triple("NO PROX", ObsidianBackground, WarningCoral)
                  !settings.pocketGuardEnabled ->
                    Triple("OFF", ObsidianBackground, MaterialTheme.colorScheme.onSurfaceVariant)
                  isPocketCovered -> Triple("COVERED", TorchAmberContainer, TorchCream)
                  else -> Triple("CLEAR", SignalEmeraldContainer, SignalEmerald)
                }
              CompactBadge(text = pillText, containerColor = bg, contentColor = fg)
            }

            ToggleRow(
              icon = Icons.Outlined.Lock,
              title = stringResource(R.string.label_pocket_guard),
              subtitle =
                if (hasProximitySensor) {
                  stringResource(R.string.subtitle_pocket_guard)
                } else {
                  stringResource(R.string.subtitle_pocket_missing)
                },
              checked = settings.pocketGuardEnabled,
              enabled = hasProximitySensor,
              testTag = "pocket_guard_switch",
              onCheckedChange = onPocketGuardChange,
            )

            HorizontalDivider(color = ObsidianOutlineSubtle)

            ToggleRow(
              icon = Icons.Outlined.Vibration,
              title = stringResource(R.string.label_haptic_feedback),
              subtitle = stringResource(R.string.label_haptic_subtitle),
              checked = settings.hapticsEnabled,
              enabled = true,
              testTag = "settings_haptics_switch",
              onCheckedChange = onHapticsChange,
            )

            HorizontalDivider(color = ObsidianOutlineSubtle)

            ToggleRow(
              icon = Icons.Outlined.RestartAlt,
              title = stringResource(R.string.label_restore_on_boot),
              subtitle = stringResource(R.string.subtitle_restore_on_boot),
              checked = settings.restoreOnBoot,
              enabled = true,
              testTag = "restore_on_boot_switch",
              onCheckedChange = onRestoreOnBootChange,
            )
          }
        }
      }

      item {
        Card(
          modifier = Modifier.fillMaxWidth().testTag("battery_guidance_card"),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
          border = BorderStroke(1.dp, ObsidianOutlineSubtle),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              SettingsSectionTitle(
                icon = Icons.Outlined.BatterySaver,
                title = stringResource(R.string.section_battery_guidance),
              )
              CompactBadge(
                text = if (isIgnoringBatteryOptimizations) "UNRESTRICTED" else "OPTIMIZED",
                containerColor =
                  if (isIgnoringBatteryOptimizations) SignalEmeraldContainer else InfoCyanContainer,
                contentColor = if (isIgnoringBatteryOptimizations) SignalEmerald else InfoCyan,
              )
            }

            Text(
              text = stringResource(R.string.battery_guidance_body),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  val intent =
                    Intent(
                      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                      Uri.fromParts("package", context.packageName, null),
                    )
                  runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("open_app_info_button"),
                shape = RoundedCornerShape(12.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = TorchAmberContainer,
                    contentColor = TorchCream,
                  ),
                border = BorderStroke(1.dp, TorchAmber.copy(alpha = 0.4f)),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = stringResource(R.string.label_app_battery_settings),
                  style = MaterialTheme.typography.labelMedium,
                  maxLines = 1,
                )
              }

              OutlinedButton(
                onClick = {
                  val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                  runCatching { context.startActivity(intent) }
                },
                modifier =
                  Modifier.weight(1f).height(48.dp).testTag("open_battery_list_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ObsidianOutlineSubtle),
              ) {
                Text(
                  text = stringResource(R.string.label_battery_list),
                  style = MaterialTheme.typography.labelMedium,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }

      item {
        Card(
          modifier = Modifier.fillMaxWidth().testTag("privacy_guarantee_card"),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
          border = BorderStroke(1.dp, ObsidianOutlineSubtle),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SettingsSectionTitle(
              icon = Icons.Outlined.PrivacyTip,
              title = stringResource(R.string.section_privacy_offline),
            )
            Text(
              text = stringResource(R.string.privacy_offline_body),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              CompactBadge("NO INTERNET", ObsidianBackground, SignalEmerald)
              CompactBadge("NO ADS", ObsidianBackground, SignalEmerald)
              CompactBadge("LOCAL ONLY", ObsidianBackground, InfoCyan)
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}

@Composable
private fun SettingsSectionTitle(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
) {
  Row(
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
private fun ToggleRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  enabled: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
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
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Spacer(modifier = Modifier.width(8.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = enabled,
      modifier = Modifier.testTag(testTag),
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = OnTorchAmber,
          checkedTrackColor = TorchAmber,
        ),
    )
  }
}

@Composable
private fun CompactBadge(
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
