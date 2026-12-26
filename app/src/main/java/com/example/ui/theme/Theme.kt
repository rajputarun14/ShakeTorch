package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ChopTorchDarkColorScheme =
  darkColorScheme(
    primary = TorchAmber,
    onPrimary = OnTorchAmber,
    primaryContainer = TorchAmberContainer,
    onPrimaryContainer = TorchCream,
    secondary = InfoCyan,
    onSecondary = ObsidianBackground,
    secondaryContainer = InfoCyanContainer,
    onSecondaryContainer = InkPrimary,
    tertiary = SignalEmerald,
    onTertiary = ObsidianBackground,
    tertiaryContainer = SignalEmeraldContainer,
    onTertiaryContainer = SignalEmerald,
    error = WarningCoral,
    onError = ObsidianBackground,
    errorContainer = WarningCoralContainer,
    onErrorContainer = WarningCoral,
    background = ObsidianBackground,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
  )

val ChopTorchShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
  )

@Composable
fun ChopTorchTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = ChopTorchDarkColorScheme,
    typography = ChopTorchTypography,
    shapes = ChopTorchShapes,
    content = content,
  )
}
