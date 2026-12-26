package com.example.choptorch.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Sensors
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.choptorch.domain.ChopEngineConfig
import com.example.choptorch.domain.ChopEngineState
import com.example.choptorch.domain.ChopSensitivity
import com.example.choptorch.sensor.MotoCaptureState
import com.example.choptorch.sensor.MotionTelemetry
import com.example.ui.theme.InfoCyan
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
import com.example.ui.theme.WarningCoralContainer
import java.util.Locale

data class GestureLogEntry(
  val id: Long,
  val kind: LogKind,
  val title: String,
  val detail: String,
)

enum class LogKind {
  TRIGGERED,
  CHOP_1,
  REJECTED,
}

@Composable
fun DiagnosticsScreen(
  telemetry: MotionTelemetry,
  selectedSensitivity: ChopSensitivity,
  thresholdMps2: Float,
  requiredCrossings: Int,
  eventLog: List<GestureLogEntry>,
  isTorchOn: Boolean,
  isServiceRunning: Boolean,
  motoCaptureState: MotoCaptureState,
  onToggleListening: () -> Unit,
  onSelectSensitivity: (ChopSensitivity) -> Unit,
  onThresholdChange: (Float) -> Unit,
  onRequiredCrossingsChange: (Int) -> Unit,
  onClearLog: () -> Unit,
  onToggleMotoCapture: () -> Unit,
  onClearMotoCaptures: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize().background(ObsidianBackground),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("diagnostics_list"),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        DiagnosticsHeaderCard(
          telemetry = telemetry,
          isTorchOn = isTorchOn,
          onToggleListening = onToggleListening,
        )
      }

      item {
        MotoCaptureCard(
          state = motoCaptureState,
          isServiceRunning = isServiceRunning,
          onToggleRecording = onToggleMotoCapture,
          onClearCaptures = onClearMotoCaptures,
        )
      }

      item {
        WaveformCard(
          telemetry = telemetry,
          activeThreshold = thresholdMps2,
          requiredCrossings = requiredCrossings,
        )
      }

      item {
        SensitivityCard(
          selected = selectedSensitivity,
          thresholdMps2 = thresholdMps2,
          requiredCrossings = requiredCrossings,
          windowMs = telemetry.config.windowMs,
          onSelect = onSelectSensitivity,
          onThresholdChange = onThresholdChange,
          onRequiredCrossingsChange = onRequiredCrossingsChange,
        )
      }

      item {
        LiveVectorsCard(telemetry = telemetry)
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.FilterAlt,
              contentDescription = null,
              tint = TorchAmber,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.section_gesture_event_log),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          if (eventLog.isNotEmpty()) {
            OutlinedButton(
              onClick = onClearLog,
              modifier = Modifier.testTag("clear_event_log_button"),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              border = BorderStroke(1.dp, ObsidianOutlineSubtle),
            ) {
              Icon(
                imageVector = Icons.Outlined.RestartAlt,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = stringResource(R.string.label_clear),
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }
      }

      if (eventLog.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("empty_event_log_card"),
            shape = RoundedCornerShape(16.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianOutlineSubtle),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(18.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
              )
              Text(
                text = stringResource(R.string.empty_gesture_log_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(eventLog, key = { it.id }) { entry ->
          EventLogRow(entry = entry)
        }
      }

      item {
        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}

@Composable
private fun DiagnosticsHeaderCard(
  telemetry: MotionTelemetry,
  isTorchOn: Boolean,
  onToggleListening: () -> Unit,
) {
  val d = telemetry.diagnostics
  val stateBadge =
    when (d.state) {
      ChopEngineState.IDLE ->
        Triple("IDLE", ObsidianSurfaceElevated, MaterialTheme.colorScheme.onSurfaceVariant)
      ChopEngineState.COUNTING ->
        Triple(
          "${d.activeCrossingCount} / ${d.requiredCrossings} CROSSINGS",
          TorchAmberContainer,
          TorchCream,
        )
      ChopEngineState.COOLDOWN ->
        Triple("COOLDOWN", SignalEmeraldContainer, SignalEmerald)
    }

  Card(
    modifier = Modifier.fillMaxWidth().testTag("diagnostics_header_card"),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.title_live_diagnostics),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.subtitle_stage2_preview),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = stateBadge.second,
          ) {
            Text(
              text = stateBadge.first,
              style = MaterialTheme.typography.labelSmall,
              color = stateBadge.third,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              maxLines = 1,
            )
          }
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isTorchOn) TorchAmberContainer else ObsidianBackground,
          ) {
            Text(
              text = if (isTorchOn) "TORCH ON" else "TORCH OFF",
              style = MaterialTheme.typography.labelSmall,
              color = if (isTorchOn) TorchAmber else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
              maxLines = 1,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        StatChip(
          label = "TRIGGERS",
          value = telemetry.diagnostics.triggerCount.toString(),
          accent = SignalEmerald,
          modifier = Modifier.weight(1f),
        )
        StatChip(
          label = "REJECTED",
          value = telemetry.diagnostics.rejectedCount.toString(),
          accent = WarningCoral,
          modifier = Modifier.weight(1f),
        )
        StatChip(
          label = "LAST TIME",
          value = telemetry.diagnostics.lastElapsedMs?.let { "${it}ms" } ?: "—",
          accent = InfoCyan,
          modifier = Modifier.weight(1f),
        )
      }

      Button(
        onClick = onToggleListening,
        enabled = telemetry.accelerometerAvailable,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("toggle_sensor_test_button"),
        shape = RoundedCornerShape(14.dp),
        colors =
          if (telemetry.isListening) {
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
          imageVector = if (telemetry.isListening) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            when {
              !telemetry.accelerometerAvailable -> stringResource(R.string.label_no_accelerometer)
              telemetry.isListening -> stringResource(R.string.label_stop_sensor_test)
              else -> stringResource(R.string.label_start_sensor_test)
            },
          style = MaterialTheme.typography.titleSmall,
        )
      }
    }
  }
}

@Composable
private fun WaveformCard(
  telemetry: MotionTelemetry,
  activeThreshold: Float,
  requiredCrossings: Int,
) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("waveform_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Sensors,
            contentDescription = null,
            tint = TorchAmber,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.label_lateral_waveform),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Text(
          text =
            String.format(
              Locale.US,
              "%.1f / %.1f m/s²",
              telemetry.diagnostics.latestMagnitudeMps2,
              activeThreshold,
            ),
          style = MaterialTheme.typography.labelMedium,
          color = TorchAmber,
        )
      }

      LateralWaveformCanvas(
        samples = telemetry.waveformHistory,
        threshold = activeThreshold,
        rearmRatio = telemetry.config.rearmHysteresisRatio,
        modifier =
          Modifier.fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianBackground)
            .testTag("waveform_canvas"),
      )

      Text(
        text =
          if (telemetry.isListening) {
            "Move left–right across the dashed amber line $requiredCrossings times within 1.0 s. Vertical (Y) and tap (Z) motion is ignored."
          } else {
            "Tap Start Live Sensor Test to stream live side-to-side (X-axis) acceleration."
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun LateralWaveformCanvas(
  samples: List<Float>,
  threshold: Float,
  rearmRatio: Float,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val maxScale = maxOf(16f, threshold * 1.8f)
    val width = size.width
    val height = size.height
    val padY = 12.dp.toPx()
    val usableHeight = (height - padY * 2).coerceAtLeast(1f)

    // Subtle horizontal grid lines
    val gridColor = Color(0xFF1E293B)
    for (i in 1..3) {
      val y = padY + usableHeight * (i / 4f)
      drawLine(
        color = gridColor,
        start = Offset(0f, y),
        end = Offset(width, y),
        strokeWidth = 1.dp.toPx(),
      )
    }

    // Subtle re-arm hysteresis line
    val rearmLevel = threshold * rearmRatio
    val rearmY =
      (height - padY - (rearmLevel / maxScale).coerceIn(0f, 1f) * usableHeight)
    drawLine(
      color = InfoCyan.copy(alpha = 0.35f),
      start = Offset(0f, rearmY),
      end = Offset(width, rearmY),
      strokeWidth = 1.dp.toPx(),
      pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f),
    )

    // Active acceleration threshold dashed line
    val thresholdY =
      (height - padY - (threshold / maxScale).coerceIn(0f, 1f) * usableHeight)
    drawLine(
      color = TorchAmber.copy(alpha = 0.85f),
      start = Offset(0f, thresholdY),
      end = Offset(width, thresholdY),
      strokeWidth = 1.8.dp.toPx(),
      pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
    )

    if (samples.size < 2) return@Canvas

    val stepX = width / (samples.size - 1).coerceAtLeast(1)
    val linePath = Path()
    val fillPath = Path()

    samples.forEachIndexed { index, value ->
      val x = index * stepX
      val normalized = (value / maxScale).coerceIn(0f, 1f)
      val y = height - padY - normalized * usableHeight
      if (index == 0) {
        linePath.moveTo(x, y)
        fillPath.moveTo(x, height - padY)
        fillPath.lineTo(x, y)
      } else {
        linePath.lineTo(x, y)
        fillPath.lineTo(x, y)
      }
    }
    fillPath.lineTo((samples.size - 1) * stepX, height - padY)
    fillPath.close()

    drawPath(
      path = fillPath,
      brush =
        Brush.verticalGradient(
          colors = listOf(InfoCyan.copy(alpha = 0.28f), Color.Transparent),
        ),
    )
    drawPath(
      path = linePath,
      color = InfoCyan,
      style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
  }
}

@Composable
private fun SensitivityCard(
  selected: ChopSensitivity,
  thresholdMps2: Float,
  requiredCrossings: Int,
  windowMs: Long,
  onSelect: (ChopSensitivity) -> Unit,
  onThresholdChange: (Float) -> Unit,
  onRequiredCrossingsChange: (Int) -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("sensitivity_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.section_sensitivity_tuning),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ChopSensitivity.entries.forEach { preset ->
          FilterChip(
            selected = selected == preset,
            onClick = { onSelect(preset) },
            label = {
              Text(
                text = preset.label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
              )
            },
            modifier = Modifier.weight(1f).testTag("sensitivity_chip_${preset.name.lowercase()}"),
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
          text = String.format(Locale.US, "%.1f m/s²", thresholdMps2),
          style = MaterialTheme.typography.labelLarge,
          color = TorchAmber,
        )
      }
      Slider(
        value = thresholdMps2.coerceIn(ChopEngineConfig.MIN_THRESHOLD_MPS2, ChopEngineConfig.MAX_THRESHOLD_MPS2),
        onValueChange = onThresholdChange,
        valueRange = ChopEngineConfig.MIN_THRESHOLD_MPS2..ChopEngineConfig.MAX_THRESHOLD_MPS2,
        modifier = Modifier.fillMaxWidth().testTag("threshold_slider"),
        colors =
          SliderDefaults.colors(
            thumbColor = TorchAmber,
            activeTrackColor = TorchAmber,
            inactiveTrackColor = ObsidianSurfaceElevated,
          ),
      )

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
            selected = requiredCrossings == count,
            onClick = { onRequiredCrossingsChange(count) },
            label = {
              Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
              )
            },
            modifier = Modifier.weight(1f).testTag("crossings_chip_$count"),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = TorchAmberContainer,
                selectedLabelColor = TorchCream,
              ),
          )
        }
      }

      HorizontalDivider(color = ObsidianOutlineSubtle)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "${requiredCrossings}× ≥ ${String.format(Locale.US, "%.1f", thresholdMps2)} m/s²",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "Window ≤ ${windowMs}ms",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "Side X only",
          style = MaterialTheme.typography.labelSmall,
          color = SignalEmerald,
        )
      }
    }
  }
}

@Composable
private fun LiveVectorsCard(telemetry: MotionTelemetry) {
  val d = telemetry.diagnostics
  Card(
    modifier = Modifier.fillMaxWidth().testTag("live_vectors_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.section_linear_vectors),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        VectorBox("LIN X", String.format(Locale.US, "%+.1f", d.latestLinearX), Modifier.weight(1f))
        VectorBox("LIN Y", String.format(Locale.US, "%+.1f", d.latestLinearY), Modifier.weight(1f))
        VectorBox("LIN Z", String.format(Locale.US, "%+.1f", d.latestLinearZ), Modifier.weight(1f))
        VectorBox("|X|", String.format(Locale.US, "%.1f", d.latestMagnitudeMps2), Modifier.weight(1f))
      }
      Text(
        text = "Last event filter: ${d.lastRejectionReason.displayLabel}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun VectorBox(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = ObsidianBackground,
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun StatChip(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = ObsidianBackground,
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        color = accent,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun EventLogRow(entry: GestureLogEntry) {
  val (icon, tint) =
    when (entry.kind) {
      LogKind.TRIGGERED -> Icons.Rounded.CheckCircle to SignalEmerald
      LogKind.CHOP_1 -> Icons.Rounded.Bolt to TorchAmber
      LogKind.REJECTED -> Icons.Rounded.FilterAlt to WarningCoral
    }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("event_log_item_${entry.id}"),
    shape = RoundedCornerShape(12.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianOutlineSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier.size(30.dp).clip(CircleShape).background(ObsidianBackground),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.size(16.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.title,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = entry.detail,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
