# ChopTorch — Technical Design Document

## 1. Architecture Overview
ChopTorch follows a clean, offline-first **MVVM + modular hardware abstraction** pattern under `com.example.choptorch`:

```
app/src/main/java/com/example/
├── MainActivity.kt                        # Edge-to-edge host, Compose root
├── ui/theme/
│   ├── Color.kt                           # Obsidian & Torch Amber dark palette
│   ├── Type.kt                            # Space Grotesk + Inter + JetBrains Mono
│   └── Theme.kt                           # Material 3 dark-first theme
└── choptorch/
    ├── hardware/
    │   ├── DeviceCapabilityInspector.kt   # Stage 1: Real hardware/sensor/torch/vibrator audit
    │   ├── FlashlightController.kt        # Stage 3: CameraManager torch control + TorchCallback
    │   └── HapticFeedbackController.kt    # Stage 3: Vibration-only haptic feedback
    ├── domain/
    │   ├── MotionModels.kt                # Stage 2: Sample, GestureEvent, EngineState, Config
    │   ├── ChopGestureEngine.kt           # Stage 2: Pure-Kotlin double-chop state machine
    │   └── SensitivityPreset.kt           # Stage 2/5: Low / Balanced / High / Custom tuning
    ├── sensor/
    │   ├── MotionDetector.kt              # Stage 2: SensorManager accelerometer + gyro wrapper
    │   └── PocketDetector.kt              # Stage 5: Proximity near/far gate
    ├── service/
    │   ├── TorchForegroundService.kt      # Stage 4: specialUse FGS + notification controls
    │   └── BootCompletedReceiver.kt       # Stage 5: Conditional post-reboot restoration
    ├── data/
    │   └── SettingsRepository.kt          # Stage 5: Jetpack DataStore Preferences
    └── ui/
        ├── DashboardViewModel.kt          # Stage 1+: StateFlow orchestration
        ├── DashboardScreen.kt             # Stage 1: Hardware Audit -> Stage 4: Full Dashboard
        ├── DiagnosticsScreen.kt           # Stage 2+: Live sensor waveforms & event log
        └── SettingsScreen.kt              # Stage 5: Sensitivity, pocket guard, battery guidance
```

## 2. Stage 1 Core Component: `DeviceCapabilityInspector`
Queries real Android system services without mocking or inventing Pixel 11 specs:
- **OS & Hardware Profile:** `Build.MANUFACTURER`, `Build.MODEL`, `Build.DEVICE`, `Build.VERSION.RELEASE`, `Build.VERSION.SDK_INT`.
- **Sensors (`SensorManager`):** Checks both non-wakeup and wake-up (`getDefaultSensor(type, true)`) variants for:
  - `Sensor.TYPE_ACCELEROMETER` (required primary input)
  - `Sensor.TYPE_LINEAR_ACCELERATION` (optional gravity-free fusion)
  - `Sensor.TYPE_GYROSCOPE` (optional rotational validation to reject bumps/drops)
  - `Sensor.TYPE_PROXIMITY` (optional pocket protection)
  - `Sensor.TYPE_GRAVITY` (optional orientation context)
  Reports vendor, name, max range, resolution, min delay (µs), reporting mode, and wake-up flag.
- **Flashlight (`CameraManager` & `PackageManager`):**
  - Verifies `FEATURE_CAMERA_FLASH`.
  - Iterates `cameraIdList` for `LENS_FACING_BACK` + `FLASH_INFO_AVAILABLE == true`.
  - Detects Android 13+ torch strength API (`FLASH_INFO_STRENGTH_MAXIMUM_LEVEL` > 1).
- **Haptics (`VibratorManager` / `Vibrator`):**
  - Verifies `hasVibrator()` and `hasAmplitudeControl()`.

## 3. Planned Double-Chop State Machine (Stage 2)
Pure Kotlin, deterministic, timestamped (`event.timestamp` in nanoseconds from `SensorEvent`) for 100% JVM unit testability:
- **States:** `IDLE` -> `CHOP_1_PEAK` -> `AWAITING_CHOP_2` -> `TRIGGERED` -> `COOLDOWN` -> `IDLE`.
- **Signal Processing:**
  - High-pass gravity isolation (or `TYPE_LINEAR_ACCELERATION` fallback when appropriate).
  - Dominant lateral chop axis check (X/Y ratio vs Z to ignore vertical walking/table taps).
  - Optional gyroscope angular velocity validation to distinguish wrist-flick chops from linear drops/shaking.
  - Configurable sensitivity threshold, min/max inter-chop interval (e.g. 120 ms – 800 ms), refractory period, and cooldown (e.g. 1200 ms) to prevent double-toggling.
  - Pocket gate suppression hook (`isPocketCovered: () -> Boolean`).

## 4. Android Background Execution Strategy (Android 14–17 / API 34–37)
- **Foreground Service Type:** `android:foregroundServiceType="specialUse"` with mandatory `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="Continuous user-initiated accelerometer monitoring to detect double-chop gesture and toggle the device flashlight." />`.
- **Why NOT `camera` FGS type?**
  - `CameraManager.setTorchMode()` does **not** require `CAMERA` permission or a `camera` FGS type.
  - Android 15+ strictly forbids launching `camera` FGS from `BOOT_COMPLETED`. `specialUse` is not subject to that camera-specific block, though all background starts remain wrapped in `try/catch (ForegroundServiceStartNotAllowedException)`.
- **Battery & Wake-Lock Policy:**
  - No permanent `PARTIAL_WAKE_LOCK` by default.
  - Prefer `SENSOR_DELAY_GAME` while screen is on and evaluate wake-up sensor / `SENSOR_DELAY_NORMAL` or batching when screen is off during Pixel 11 hardware validation.
  - In-app guidance directs the user to Settings → App battery usage → **Unrestricted** if desired for reliable screen-off operation on Pixel devices.

## 5. Offline Dependency Optimization
In `app/build.gradle.kts`, unused template libraries (`firebase-*`, `room-*`, `retrofit`, `okhttp`, `moshi`, `coil`) have been commented out. Only Jetpack Compose, Material 3, Lifecycle, Navigation Compose, DataStore Preferences, and Kotlin Coroutines are included.

## 6. Visual Design System — "Obsidian & Torch Amber"
- **Palette:**
  - Deep Obsidian background `#0B0F17`
  - Elevated Slate surfaces `#121926`, `#1A2333`, `#222E42`
  - Luminous Torch Amber primary `#FFB300` / `#FFC53D`
  - Electric Cream glow `#FFF3C4`
  - Signal Emerald `#34D399` (Available / Active / Ready)
  - Warning Coral `#F87171` (Missing / Error / Blocked)
  - Muted Steel text `#94A3B8`
- **Typography (bundled locally in `res/font/`):**
  - Display / Headers: `Space Grotesk`
  - Body / Labels: `Inter`
  - Live Telemetry / Specs: `JetBrains Mono`
- **Iconography:** Custom adaptive launcher icon (amber flashlight beam + double-chop slash chevrons on `#0B0F17`).
