# ChopTorch — Development Progress

## Stage Tracker
| Stage | Scope | Status | Notes |
|---|---|---|---|
| **1** | Project setup, architecture, docs & device capability investigation | **Completed** | Pending Pixel 11 physical inspection |
| **2** | `MotionDetector` & `ChopGestureEngine` state machine + unit tests | **Completed** | Pure-JVM & Robolectric tests passing |
| **3** | `FlashlightController` & vibration-only `HapticFeedbackController` | **Completed** | Robolectric & UI tests passing |
| **4** | `TorchForegroundService`, background monitoring & lock-screen handling | **Completed** | Manifest, FGS lifecycle & UI tests passing |
| **5** | `PocketDetector`, `SettingsRepository`, local storage & reboot recovery | **Completed** | Proximity, DataStore, boot receiver & UI tests passing |
| **6** | Full testing, battery optimization, privacy audit & signed APK | **Completed** | 33/33 automated tests, clean merged manifest, debug-signed APK built |

## Stage 6 Log — 2026-12-24
### Completed
- Audited `app/src/main/` and merged manifest (`processDebugMainManifest`): confirmed strictly minimal permissions (`VIBRATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`) and zero `INTERNET`, `CAMERA`, `WAKE_LOCK`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, ads, analytics, or network libraries.
- Created `PRIVACY_AND_BATTERY_AUDIT.md` documenting offline privacy guarantees, battery optimization profile, and APK signing status.
- Added `Stage6PrivacyAndIntegrationTest.kt` (final strict permission audit + end-to-end 3-tab navigation test).
- Updated `strings.xml` and `DashboardViewModel.kt` to mark all 6 stages completed (`v1.0 Complete · Ready for Pixel 11`).
- Built and verified installable APK: `app/build/outputs/apk/debug/app-debug.apk` (20 MB, signed with `debugConfig`; release signing env vars `STORE_PASSWORD`/`KEY_PASSWORD` are not configured in this container).
- Ran full automated regression suite: **33/33 tests passing**.

### Next Step (User)
- Install the updated APK on your **Google Pixel 11** and re-test double-chop feel.

## Real Moto Edge 50 Pro Log-Matched Engine (Engine v4) — 2026-12-25
Analyzed all 8 real flashlight chop captures recorded by the user on a **Motorola Edge 50 Pro** (`icm4x6xx` accelerometer, Android API 36, **101 Hz**, `Torch_Chop__fac61e1b.txt`):
- **Observed real Moto signature (ON and OFF identical):** 3 alternating-sign X-axis half-waves (`-X → +X → -X`), spaced **99–149 ms apart (~115–125 ms)**, peaks `-21..-52 m/s²` → `+38..+46 m/s²` → `-53..-83 m/s²`, peak X-dominance ratio **`0.85–0.91`**. Wrist arc couples `linY` (`~40–60%` of `linX`, same sign) while `linZ` stays small (`< 16 m/s²`).
- **Engine v4 changes (`MotionModels.kt`, `ChopGestureEngine.kt`, `MotionDetector.kt`, `SettingsRepository.kt`, `TorchForegroundService.kt`, `strings.xml`):**
  - Switched from unsigned `|linX|` counting to **bipolar alternating X-axis half-waves** (`- → + → -` or `+ → - → +`, zero gyro).
  - Tracked true peak dominance per half-wave (prevents rejecting tilted rising-edge samples) and committed immediately on any zero-crossing polarity reversal.
  - Added fast immediate trigger on the final alternating wave as soon as it crosses threshold with valid X dominance (`minSideAxisRatio = 0.62`, `minXOverZRatio = 1.4`).
  - Calibrated defaults to real Moto timing & strength: `Balanced = 16.0 m/s²`, `Light = 9.5 m/s²`, `Firm = 24.0 m/s²`, `requiredCrossings = 3` (`3× Moto (-/+/-)` default, `2× Quick (-/+)` selectable), `minCrossingGapMs = 60 ms`, `maxHalfWaveGapMs = 380 ms`, `cooldownMs = 900 ms`, `gravityTimeConstantSec = 0.18 s`, and `10_000 µs` (~100 Hz) sampling.
- **Verification:** Added `MotoCaptureFixtures.kt` (verbatim Captures #1–#7) and rewrote `ChopGestureEngineTest.kt` to replay all 7 real captures on both linear and raw+gravity-filter streams. Caught & fixed a zero-crossing commit dead-band (`0 < |opposite| < rearmThreshold`). `compile_applet` succeeded, `./gradlew :app:testDebugUnitTest :app:assembleDebug` passed (**40/40 tests, 0 failures**), fresh `app/build/outputs/apk/debug/app-debug.apk` (**20 MB**).

## Accelerometer-Only Threshold-Crossing Refactor (Engine v3) — 2026-12-24
Refactored the gesture engine per user request to use **only the IMU accelerometer** (zero gyroscope registration, listening, filtering, or toggles):
- **3D linear acceleration magnitude `|a|`:** Rate-independent (`dt`-normalized, `tau = 0.18s`) gravity low-pass filter feeds `sqrt(linX² + linY² + linZ²)` so threshold crossings work in any phone orientation and at any Pixel sampling rate.
- **Configurable crossing count (`2×` or `3×`) & threshold (`6.0–25.0 m/s²`):** Stored locally via DataStore (`SettingsRepository`) and editable live in both **Diagnostics** (while watching the amber dashed threshold line + cyan hysteresis line on the waveform) and **Settings**.
- **Clean Schmitt-trigger hysteresis + debounce:** Must fall back below `50%` of threshold to re-arm so one wide motion wave counts as exactly 1 crossing; `120 ms` minimum gap rejects rebound noise; `1000 ms` sequence window; `800 ms` post-trigger cooldown; optional proximity Pocket Guard preserved.
- **Removed all gyroscope logic** from `MotionModels`, `ChopGestureEngine`, `MotionDetector`, `SettingsRepository`, `TorchForegroundService`, `BootCompletedReceiver`, `DashboardViewModel`, `DiagnosticsScreen`, `SettingsScreen`, and `MainActivity`.
- **Verification:** `compile_applet` succeeded, `./gradlew :app:testDebugUnitTest :app:assembleDebug` passed (**31/31 tests, 0 failures, 0 errors**), and `app/build/outputs/apk/debug/app-debug.apk` (20 MB) is ready.

## Moto-Style Haptics & Sensitivity Tuning (Engine v3.1) — 2026-12-24
- **Fixed silenced background/screen-off vibration (`HapticFeedbackController.kt`):** Switched from `VibrationAttributes.USAGE_TOUCH` (which Android silently drops when the app is in the background or screen is off) to `VibrationAttributes.USAGE_ALARM` (API 33+) / `AudioAttributes.USAGE_ALARM` (API 26–32), and strengthened patterns to crisp Moto-like double-buzz ON (`65/65/85 ms`) and firm single buzz OFF (`95 ms`).
- **Slightly lowered sensitivity & cleaner double-shake feel (`MotionModels.kt`):** Raised preset thresholds (`Light 11.0`, `Balanced 14.5`, `Firm 19.0 m/s²`), tightened hysteresis re-arm ratio (`0.45`), increased `minCrossingGapMs` (`120 → 175 ms`) to block single-shake braking rebounds, and increased `cooldownMs` (`800 → 950 ms`).
- **Local service event logging (`TorchForegroundService.kt`, `MonitoringStateHolder.kt`, `MonitoringControlCard.kt`):** Added local `Log.i` diagnostics (`ChopTorchService`, `ChopTorchHaptics`) and surfaced `lastEventSummary` directly inside the Overview monitoring card so screen-off triggers/filters are visible without ADB.
- **Verification:** `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest :app:assembleDebug` passed (**31/31 tests, 0 failures, 0 errors**).

## Side-to-Side X-Axis & Small-Impulse Engine (Engine v3.2) — 2026-12-24
- **Pixel 11 IMU mounting note:** Exact boardview coordinates are not publicly published, but Pixels surface-mount the IMU on the upper main logic board near the SoC, and Android's Sensors HAL guarantees remapping raw silicon axes into the canonical portrait body frame (`+X` = right/side-to-side, `+Y` = up/down, `+Z` = out of screen).
- **Strict side-to-side filtering (`MotionModels.kt`, `ChopGestureEngine.kt`):** Thresholds now track `|linX|` only and enforce `|linX| / |a| >= 0.72` so vertical `Y` shaking and `Z` screen taps/slaps are rejected as `NOT_SIDE_TO_SIDE`.
- **Small-impulse support:** Lowered slider floor to `3.5 m/s²` (`3.5–22.0 m/s²`) and tuned presets for side-to-side `|linX|` (`Light 6.5`, `Balanced 9.5`, `Firm 14.0 m/s²`, `minCrossingGapMs = 155 ms`).
- **Diagnostics UI:** Updated waveform (`Side-to-Side |X| (m/s²)`), tighter canvas scale (`maxOf(16f, threshold * 1.8f)`), and vector box label (`|X|`).
- **Verification:** `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest :app:assembleDebug` passed (**34/34 tests**, 20 MB debug APK).

## Passive Moto Gesture Capture Mode — 2026-12-25
- **Added `MotoCaptureRecorder.kt`:** Passive, zero-permission accelerometer recorder (~100 Hz, 2.4 s rolling buffer, zero gyro, zero network). When Motorola's built-in chop gesture toggles the torch ON or OFF (`CameraManager.TorchCallback`), it captures the preceding 1.8 s window, computes signed `linX/Y/Z` peaks, dominant axis, X-dominance ratio, detected peak count/span, and a compact pasteable CSV (`t_ms,linX,linY,linZ,rawX,rawY,rawZ`, ~90 rows max). Saved locally in app-private `moto_captures.txt`.
- **Added `MotoCaptureCard.kt` on Diagnostics tab:** Start/Stop Capture button, warning if ChopTorch background monitoring is active, live capture summaries, **Copy**, **Share** (`Intent.ACTION_SEND`), and **Clear** buttons.
- **Added `MotoCaptureRecorderTest.kt`:** Pure-JVM verification of axis dominance, signed peaks, peak spacing, and CSV export.
- **Verification:** `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest :app:assembleDebug` passed (**36/36 tests**, 20 MB debug APK).

## Real-World Tuning Pass (Engine v2) — 2026-12-24
Fixed 5 root causes reported from live Pixel testing ("sometimes works, sometimes doesn't"):
1. **Corrected chop axes (`X–Z` transverse plane, not `X–Y`):** Real karate chops accelerate perpendicular to the phone's long `Y` axis (`hypot(linX, linZ)`), capturing both flat side-to-side flicks and angled chops while ignoring upright `Y` walking bounces.
2. **Eliminated false `SUSTAINED_SHAKE` lockouts:** High-Hz Pixel accelerometer streams logged 3–4 raw samples inside a single wide chop impulse and falsely tripped cooldown during Chop 2. Now counts **only distinct Schmitt-rearmed pulses**.
3. **Rate-independent (`dt`-normalized) gravity filter (`tau = 0.18s`):** Fixed `alpha = 0.8` was eating chop peaks at 100–200 Hz. `alpha = tau / (tau + dt)` behaves identically across all Pixel sampling rates.
4. **Schmitt-trigger pulse hysteresis:** Replaced fragile drifting baseline jerk check with clean threshold crossing + valley re-arm (`48%` of peak threshold).
5. **Tuned Moto-like thresholds & optional strict gyro filter:** Lowered `Balanced` peak to `11.0 m/s²` (`Light`: `8.5`, `Firm`: `14.5`), widened timing window to `120–900 ms`, shortened cooldown to `800 ms`, and defaulted strict gyroscope confirmation to **OFF** so both straight-arm and wrist-flick chops trigger reliably.

## Stage 5 Log — 2026-12-24
### Completed
- Added `RECEIVE_BOOT_COMPLETED` and registered `BootCompletedReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`) in `AndroidManifest.xml` (still zero `INTERNET`, `CAMERA`, `WAKE_LOCK`, and `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`).
- Implemented `PocketDetector.kt` wrapping `Sensor.TYPE_PROXIMITY` (wake-up preferred) with binary/continuous threshold helper and safe uncovered fallback when hardware is missing.
- Implemented `SettingsRepository.kt` backed by local Jetpack DataStore Preferences (`choptorch_settings`) persisting sensitivity, haptics, pocket guard, gyro confirmation, explicit monitoring opt-in, and reboot recovery.
- Implemented `BootCompletedReceiver.kt` restoring monitoring via `goAsync()` **only** when `restoreOnBoot && monitoringOptedIn` are both true.
- Wired `PocketDetector`, `requireGyroConfirmation`, and notification-stop persistence into `TorchForegroundService.kt` and `MonitoringStateHolder.kt`.
- Built `SettingsScreen.kt` with sensitivity chips, gyro wrist-flick filter, pocket guard live badge, haptics toggle, boot recovery toggle, live battery optimization status (`UNRESTRICTED` vs `OPTIMIZED`) with standard Android Settings Intents, and offline privacy summary.
- Added 3rd `Settings` tab to `MainActivity.kt` with `BackHandler` and `onResume()` battery status refresh.
- Added `Stage5SettingsAndPocketTest.kt` (6 tests).

## Stage 4 Log — 2026-12-24
### Completed
- Updated `AndroidManifest.xml` with `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, and `POST_NOTIFICATIONS` (still zero `INTERNET`, `CAMERA`, and `WAKE_LOCK`).
- Registered non-exported `TorchForegroundService` with `android:foregroundServiceType="specialUse"` and mandatory `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE`.
- Created `MonitoringStateHolder.kt` singleton `StateFlow` hub tracking service state, screen ON/OFF status, wake-up sensor usage, service trigger count, screen-off event delivery count, and startup errors.
- Implemented `TorchForegroundService.kt`:
  - Quiet `IMPORTANCE_LOW` notification channel with quick `Toggle Torch` and `Stop` actions.
  - Hosts `MotionDetector`, `FlashlightController`, and `HapticFeedbackController` with zero permanent wake locks.
  - Tracks `ACTION_SCREEN_ON`, `ACTION_SCREEN_OFF`, and `ACTION_USER_PRESENT` via non-exported receiver.
  - Guards `startForegroundService()` against `ForegroundServiceStartNotAllowedException`.
- Built `MonitoringControlCard.kt` with explicit Start/Stop toggle, runtime `POST_NOTIFICATIONS` flow on Android 13+, and honest screen-off validation counters.
- Updated `DashboardViewModel` to stop foreground diagnostics preview before starting the service so duplicate sensor listeners never double-toggle the torch.
- Added `ForegroundServiceTest.kt` and updated `Stage1CapabilityTest.kt` / `FlashlightAndHapticsTest.kt` scroll behavior.

## Stage 3 Log — 2026-12-24
### Completed
- Added normal `android.permission.VIBRATE` permission to `AndroidManifest.xml` (still zero `INTERNET` and zero `CAMERA`).
- Implemented `FlashlightController.kt` using `CameraManager.setTorchMode()` (plus API 33+ `turnOnTorchWithStrengthLevel`), `CameraManager.TorchCallback` sync for external Quick Settings/Camera changes, and explicit error mapping (`CAMERA_IN_USE`, disconnected, unavailable).
- Implemented `HapticFeedbackController.kt` providing vibration-only feedback (double-pulse ON, single firm pulse OFF, subtle triple-tick error/blocked) with zero audio output and safe hardware-absent fallback.
- Created modular `QuickTorchCard.kt` with animated amber glow, manual torch toggle, conditional API 33+ brightness slider, vibration-only switch, and Test ON / Test OFF buttons.
- Wired `DashboardViewModel` to auto-toggle the flashlight and play haptic feedback whenever `MotionDetector` emits `ChopEvent.DoubleChopTriggered` during foreground testing.
- Added live `TORCH ON` / `TORCH OFF` status badge inside `DiagnosticsScreen`.
- Added `FlashlightAndHapticsTest.kt` (4 Robolectric tests).

## Stage 2 Log — 2026-12-24
### Completed
- Created `MotionModels.kt`: `MotionSample`, `GyroSample`, `ChopSensitivity` (`LOW`/`BALANCED`/`HIGH`), `ChopEngineConfig`, `ChopEngineState`, `ChopRejectionReason`, `ChopEvent`, and `GestureDiagnosticsSnapshot`.
- Implemented pure-Kotlin `ChopGestureEngine.kt` state machine with:
  - Gravity low-pass isolation for raw `TYPE_ACCELEROMETER` input (plus linear acceleration passthrough).
  - Lateral axis dominance check (`minLateralRatio`) to reject vertical drops and desk taps.
  - Sudden jerk delta validation (`minJerkDeltaMps2`) to reject slow swaying.
  - Optional gyroscope wrist-flick confirmation (`minGyroRadPerSec` inside `gyroRecencyWindowMs`, gracefully bypassed if no gyro hardware).
  - Anti-shake suppression (`maxPeaksInShakeWindow` inside `shakeWindowMs`) and post-trigger cooldown.
  - Pocket guard hook (`isPocketCovered`) ready for Stage 5 `PocketDetector`.
- Implemented `MotionDetector.kt` wrapping `SensorManager` (preferring wake-up accelerometer/gyroscope variants when present), emitting throttled `MotionTelemetry` (`StateFlow`) and immediate `ChopEvent` (`SharedFlow`).
- Built `DiagnosticsScreen.kt` with a custom Canvas lateral impulse waveform graph, active threshold dashed line, live `LIN X/Y/Z` & `GYRO` vectors, sensitivity chips, trigger/rejection counters, and gesture event log.
- Wired 2-tab Material 3 `NavigationBar` (`Overview` / `Diagnostics`) with `BackHandler` in `MainActivity.kt` and lifecycle-safe sensor stop in `DashboardViewModel.onCleared()`.
- Added `ChopGestureEngineTest.kt` (11 deterministic pure-JVM tests) and `MotionDetectorAndDiagnosticsTest.kt` (2 Robolectric tests).

## Stage 1 Log — 2026-12-24
### Completed
- Inspected existing project configuration: AGP `9.1.1`, Kotlin `2.4.21`, Compose BOM `2026.06.01`, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 24`, Robolectric `4.16.1` (`sdk=36`).
- Checked runtime environment: cloud Linux build container with **no physical Google Pixel 11, no emulator, and no ADB access**. Hardware facts are NOT fabricated; instead, real runtime inspection is implemented via `DeviceCapabilityInspector`.
- Researched official Android 14–17 Foreground Service documentation via Android Knowledge Base (`specialUse` type, `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, Android 15 `BOOT_COMPLETED` restrictions for `camera`/`dataSync`/etc.).
- Configured unique `applicationId = "com.aistudio.choptorch.kxqvrm"` (keeping `namespace = "com.example"` intact).
- Renamed app in `strings.xml`, `settings.gradle.kts`, and `metadata.json` to **ChopTorch**.
- Created custom adaptive launcher icon (generated geometric amber flashlight + double-chop slash emblem on solid `#0B0F17`) plus circular & square PNG mipmap fallbacks (removed default `.webp` icons).
- Bundled local Google Fonts (`Space Grotesk`, `Inter`, `JetBrains Mono`) into `app/src/main/res/font/`.
- Commented out unused network, Firebase, Room, and Retrofit dependencies in `app/build.gradle.kts` and enabled `androidx.datastore.preferences` and `androidx.navigation.compose`.
- Enforced strict offline privacy defaults (`allowBackup="false"`, zero `INTERNET`/`CAMERA` permissions in `AndroidManifest.xml`).
- Built `Obsidian & Torch Amber` dark-mode Material 3 theme (`Color.kt`, `Type.kt`, `Theme.kt`).
- Implemented `DeviceCapabilityInspector`, `DashboardViewModel`, and Stage 1 `DashboardScreen` displaying live hardware/sensor capabilities, background execution compliance summary, and stage roadmap.
- Created `PRD.md`, `TECHNICAL_DESIGN.md`, `DEVELOPMENT_PROGRESS.md`, and `TEST_PLAN.md`.
- Verified project compilation and Stage 1 unit/Robolectric tests.

### Known Limitations / Open Items for Pixel 11
- Physical Pixel 11 sensor vendor names, exact wake-up accelerometer availability, proximity sensor behavior, and Doze/screen-off throttling must be captured directly from the ChopTorch app once installed on the user's Pixel 11.
