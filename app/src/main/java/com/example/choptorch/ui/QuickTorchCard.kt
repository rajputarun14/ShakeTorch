package com.example.choptorch.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.choptorch.hardware.TorchState
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.OnTorchAmber
import com.example.ui.theme.TorchAmber
import com.example.ui.theme.TorchAmberContainer
import com.example.ui.theme.TorchCream
import com.example.ui.theme.WarningCoral

@Composable
fun QuickTorchControlCard(
  torchState: TorchState,
  hapticsEnabled: Boolean,
  hasVibrator: Boolean,
  onToggleTorch: () -> Unit,
  onStrengthChange: (Int) -> Unit,
  onHapticsEnabledChange: (Boolean) -> Unit,
  onTestHapticOn: () -> Unit,
  onTestHapticOff: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val buttonContainer by
    animateColorAsState(
      targetValue = if (torchState.isTorchOn) TorchAmber else ObsidianSurfaceElevated,
      animationSpec = spring(),
      label = "torch_container_color",
    )
  val buttonContent by
    animateColorAsState(
      targetValue = if (torchState.isTorchOn) OnTorchAmber else TorchCream,
      animationSpec = spring(),
      label = "torch_content_color",
    )

  Card(
    modifier = modifier.fillMaxWidth().testTag("quick_torch_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border =
      BorderStroke(
        width = 1.dp,
        color = if (torchState.isTorchOn) TorchAmber.copy(alpha = 0.65f) else ObsidianOutlineSubtle,
      ),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            if (torchState.isTorchOn) {
              Brush.radialGradient(
                colors = listOf(TorchAmber.copy(alpha = 0.24f), Color.Transparent),
                radius = 480f,
              )
            } else {
              Brush.radialGradient(colors = listOf(Color.Transparent, Color.Transparent))
            }
          )
          .padding(16.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    if (torchState.isTorchOn) TorchAmberContainer else ObsidianBackground
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector =
                  if (torchState.isTorchOn) {
                    Icons.Rounded.FlashlightOn
                  } else {
                    Icons.Outlined.FlashlightOff
                  },
                contentDescription = stringResource(R.string.cd_toggle_torch),
                tint =
                  if (torchState.isTorchOn) {
                    TorchAmber
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
                modifier = Modifier.size(22.dp),
              )
            }
            Column {
              Text(
                text = stringResource(R.string.section_quick_torch),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  when {
                    !torchState.isAvailable -> stringResource(R.string.label_torch_unavailable)
                    torchState.lastError != null -> torchState.lastError
                    torchState.isTorchOn -> "Rear LED active · Camera #${torchState.cameraId}"
                    else -> "Ready · Camera #${torchState.cameraId}"
                  },
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (torchState.lastError != null) {
                    WarningCoral
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
              )
            }
          }

          Button(
            onClick = onToggleTorch,
            enabled = torchState.isAvailable,
            modifier = Modifier.height(48.dp).testTag("manual_torch_toggle_button"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = buttonContainer,
                contentColor = buttonContent,
              ),
          ) {
            Text(
              text =
                if (torchState.isTorchOn) {
                  stringResource(R.string.label_torch_on)
                } else {
                  stringResource(R.string.label_torch_off)
                },
              style = MaterialTheme.typography.titleSmall,
            )
          }
        }

        if (torchState.supportsStrengthControl && torchState.maxStrengthLevel > 1) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = stringResource(R.string.label_torch_brightness),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "${torchState.selectedStrengthLevel} / ${torchState.maxStrengthLevel}",
                style = MaterialTheme.typography.labelMedium,
                color = TorchAmber,
              )
            }
            Slider(
              value = torchState.selectedStrengthLevel.toFloat(),
              onValueChange = { onStrengthChange(it.toInt()) },
              valueRange = 1f..torchState.maxStrengthLevel.toFloat(),
              steps = (torchState.maxStrengthLevel - 2).coerceAtLeast(0),
              modifier = Modifier.testTag("torch_strength_slider"),
              colors =
                SliderDefaults.colors(
                  thumbColor = TorchAmber,
                  activeTrackColor = TorchAmber,
                ),
            )
          }
        }

        HorizontalDivider(color = ObsidianOutlineSubtle)

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Outlined.Vibration,
              contentDescription = null,
              tint = TorchAmber,
              modifier = Modifier.size(18.dp),
            )
            Column {
              Text(
                text = stringResource(R.string.label_haptic_feedback),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = stringResource(R.string.label_haptic_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = hapticsEnabled,
            onCheckedChange = onHapticsEnabledChange,
            modifier = Modifier.testTag("haptics_enabled_switch"),
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = OnTorchAmber,
                checkedTrackColor = TorchAmber,
              ),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onTestHapticOn,
            enabled = hapticsEnabled && hasVibrator,
            modifier = Modifier.weight(1f).height(48.dp).testTag("test_haptic_on_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, ObsidianOutlineSubtle),
          ) {
            Text(
              text = stringResource(R.string.label_test_on_pulse),
              style = MaterialTheme.typography.labelMedium,
            )
          }
          Spacer(modifier = Modifier.width(2.dp))
          OutlinedButton(
            onClick = onTestHapticOff,
            enabled = hapticsEnabled && hasVibrator,
            modifier = Modifier.weight(1f).height(48.dp).testTag("test_haptic_off_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, ObsidianOutlineSubtle),
          ) {
            Text(
              text = stringResource(R.string.label_test_off_pulse),
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }
    }
  }
}
