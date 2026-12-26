package com.example.choptorch.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.choptorch.sensor.MotoCaptureState
import com.example.choptorch.sensor.MotoCaptureSummary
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
import com.example.ui.theme.TorchCream
import com.example.ui.theme.WarningCoral
import com.example.ui.theme.WarningCoralContainer
import java.util.Locale

@Composable
fun MotoCaptureCard(
  state: MotoCaptureState,
  isServiceRunning: Boolean,
  onToggleRecording: () -> Unit,
  onClearCaptures: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var copiedFeedback by remember { mutableStateOf(false) }
  val hasLogs = state.fullExportText.isNotBlank()

  Card(
    modifier = modifier.fillMaxWidth().testTag("moto_capture_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border =
      BorderStroke(
        1.dp,
        if (state.isRecording) InfoCyan.copy(alpha = 0.65f) else ObsidianOutlineSubtle,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
            imageVector = Icons.Rounded.Science,
            contentDescription = null,
            tint = InfoCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Learn from Moto (Capture)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = if (state.isRecording) InfoCyanContainer else ObsidianSurfaceElevated,
        ) {
          Text(
            text = if (state.isRecording) "RECORDING" else "IDLE",
            style = MaterialTheme.typography.labelSmall,
            color = if (state.isRecording) InfoCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
          )
        }
      }

      Text(
        text =
          "Turn OFF ChopTorch monitoring on Overview, enable Moto's built-in Flashlight gesture, " +
            "tap Start Capture, then do 5–10 real Moto chops (ON & OFF). Share or copy the logs here.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (isServiceRunning) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = WarningCoralContainer,
        ) {
          Text(
            text = "Stop ChopTorch background monitoring first so only Moto toggles the torch.",
            style = MaterialTheme.typography.labelSmall,
            color = WarningCoral,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
          )
        }
      }

      Button(
        onClick = {
          copiedFeedback = false
          onToggleRecording()
        },
        enabled = state.accelerometerAvailable && state.cameraTorchAvailable && !isServiceRunning,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("moto_capture_toggle_button"),
        shape = RoundedCornerShape(12.dp),
        colors =
          if (state.isRecording) {
            ButtonDefaults.buttonColors(
              containerColor = WarningCoralContainer,
              contentColor = WarningCoral,
            )
          } else {
            ButtonDefaults.buttonColors(
              containerColor = InfoCyan,
              contentColor = OnTorchAmber,
            )
          },
      ) {
        Icon(
          imageVector =
            if (state.isRecording) Icons.Outlined.Stop else Icons.Outlined.FiberManualRecord,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (state.isRecording) "Stop Moto Capture" else "Start Moto Capture",
          style = MaterialTheme.typography.titleSmall,
        )
      }

      state.statusMessage?.let { msg ->
        Text(
          text = if (copiedFeedback) "Logs copied! Paste them into chat." else msg,
          style = MaterialTheme.typography.labelSmall,
          color = if (copiedFeedback) SignalEmerald else InfoCyan,
        )
      }

      if (state.captures.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          state.captures.take(5).forEach { capture ->
            CaptureSummaryRow(capture = capture)
          }
        }
      }

      if (hasLogs) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              copyLogsToClipboard(context, state.fullExportText)
              copiedFeedback = true
            },
            modifier = Modifier.weight(1f).height(48.dp).testTag("moto_capture_copy_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, ObsidianOutlineSubtle),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.ContentCopy,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Copy", style = MaterialTheme.typography.labelMedium, maxLines = 1)
          }

          Button(
            onClick = { shareLogs(context, state.fullExportText) },
            modifier = Modifier.weight(1f).height(48.dp).testTag("moto_capture_share_button"),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = TorchAmber,
                contentColor = OnTorchAmber,
              ),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Share,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Share", style = MaterialTheme.typography.labelMedium, maxLines = 1)
          }

          OutlinedButton(
            onClick = {
              copiedFeedback = false
              onClearCaptures()
            },
            modifier = Modifier.height(48.dp).testTag("moto_capture_clear_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, ObsidianOutlineSubtle),
            contentPadding = PaddingValues(horizontal = 12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = "Clear Moto captures",
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CaptureSummaryRow(capture: MotoCaptureSummary) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = ObsidianBackground,
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.background(
            if (capture.torchOn) SignalEmeraldContainer else ObsidianSurfaceElevated,
            RoundedCornerShape(6.dp),
          )
            .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = if (capture.torchOn) "ON" else "OFF",
          style = MaterialTheme.typography.labelSmall,
          color = if (capture.torchOn) SignalEmerald else TorchCream,
        )
      }
      Text(
        text =
          String.format(
            Locale.US,
            "#%d · %s · X=[%+.1f,%+.1f] · %dpk · %.0fHz",
            capture.id,
            capture.dominantAxis,
            capture.minLinX,
            capture.maxLinX,
            capture.detectedPeaksX,
            capture.sampleRateHz,
          ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

private fun copyLogsToClipboard(context: Context, text: String) {
  val cm = context.getSystemService(ClipboardManager::class.java) ?: return
  cm.setPrimaryClip(ClipData.newPlainText("ChopTorch Moto Capture", text))
}

private fun shareLogs(context: Context, text: String) {
  val intent =
    Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, "ChopTorch Moto Capture Logs")
      putExtra(Intent.EXTRA_TEXT, text)
    }
  runCatching {
    context.startActivity(Intent.createChooser(intent, "Share Moto capture logs"))
  }
}
