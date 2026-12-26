# ChopTorch — Product Requirements Document (PRD)

## 1. Product Vision
**ChopTorch** is a personal, completely offline native Android utility built in Kotlin, Jetpack Compose, and Material 3 for the **Google Pixel 11**. It replicates Motorola's iconic **double-chop flashlight gesture**: two deliberate side-to-side/chopping motions toggle the rear LED torch ON/OFF instantly with crisp haptic confirmation.

## 2. Goals & Non-Goals
### Goals
- Reliable double-chop gesture recognition using `SensorManager` accelerometer (plus gyroscope validation when hardware supports it).
- Toggle the rear flashlight via `CameraManager.setTorchMode()` **without** requesting the `CAMERA` runtime permission.
- Continuous gesture monitoring via an Android-compliant **Foreground Service** (`specialUse`) across other apps, the lock screen, and screen-off states (subject to actual Android Doze and sensor hub/wake-up hardware capabilities).
- Pocket protection using the proximity sensor (and orientation/motion context) to prevent accidental activation.
- Vibration-only tactile feedback with configurable patterns and toggle.
- Premium dark-mode dashboard, settings, live sensor diagnostics, service status, and battery optimization guidance.
- Explicit user opt-in before monitoring starts; local preference persistence via Jetpack DataStore; reboot recovery via `BOOT_COMPLETED` where Android permits.
- Strict offline privacy: **no** `INTERNET` permission, **no** ads, **no** analytics, **no** tracking, **no** accounts, **no** cloud sync.

### Non-Goals
- Play Store distribution (personal installable APK for Pixel 11, though Play-compliant foreground service declarations and permission minimization are still followed).
- Camera preview, strobe/SOS gimmicks, or network-connected features.
- Permanent wake locks unless demonstrated strictly necessary during physical Pixel 11 validation.

## 3. Target Device & Environment Inspection (Stage 1 Findings)
- **Target Device:** Google Pixel 11 (hardware inspection not possible inside the cloud build container because no physical device, emulator, or ADB bridge is attached).
- **Mitigation:** ChopTorch includes a live, on-device `DeviceCapabilityInspector` that reads actual `Build`, `PackageManager`, `SensorManager`, `CameraManager`, and `VibratorManager` capabilities directly on the Pixel 11 once installed.
- **Project SDK Baseline:**
  - Android Gradle Plugin: `9.1.1`
  - Kotlin: `2.4.21`
  - Compose BOM: `2026.06.01`
  - `compileSdk`: `37` | `targetSdk`: `37` | `minSdk`: `24`
  - Robolectric: `4.16.1` (pinned to `sdk=36` in `app/src/test/resources/robolectric.properties`)
  - `namespace`: `com.example` (preserved to keep resource class and directory layout intact)
  - `applicationId`: `com.aistudio.choptorch.kxqvrm`

## 4. Functional Requirements by Stage
1. **Stage 1 — Setup, Architecture & Capability Investigation:** Custom app branding/icon, offline dependency pruning, modular MVVM package layout, live `DeviceCapabilityInspector`, documentation (`PRD.md`, `TECHNICAL_DESIGN.md`, `DEVELOPMENT_PROGRESS.md`, `TEST_PLAN.md`).
2. **Stage 2 — Motion Detection & Gesture Engine:** `MotionDetector` + pure-Kotlin `ChopGestureEngine` state machine (sensitivity, peak detection, alternating/jerk pattern validation, gyroscope confirmation, timing window, cooldown, false-positive suppression) + comprehensive JVM unit tests.
3. **Stage 3 — Flashlight & Haptics:** `FlashlightController` (`CameraManager.setTorchMode`, `TorchCallback` state sync, multi-camera safety, error handling) and `HapticFeedbackController` (vibration-only double-pulse / distinct ON vs OFF confirmation).
4. **Stage 4 — Foreground Service & Background Monitoring:** `TorchForegroundService` (`specialUse`), persistent low-priority notification with Stop/Toggle actions, `POST_NOTIFICATIONS` runtime flow (API 33+), screen-state awareness (`ACTION_SCREEN_ON`/`OFF`), graceful handling of `ForegroundServiceStartNotAllowedException`, lock-screen & screen-off notes for physical Pixel 11 verification.
5. **Stage 5 — Pocket Detection, Settings, Persistence & Reboot Recovery:** `PocketDetector` (proximity near/far with fallback safety), `SettingsRepository` (DataStore Preferences), `BootCompletedReceiver` (respecting Android 15–17 FGS launch restrictions), battery optimization guidance card linking to system settings.
6. **Stage 6 — Testing, Optimization, Privacy Audit & Signed APK:** Complete test suite, manifest permission audit, offline verification, release/debug build verification and install guidance.

## 5. Privacy & Permission Matrix
| Permission | Stage Added | Justification |
|---|---|---|
| `VIBRATE` | Stage 3 | Vibration-only haptic feedback on torch toggle |
| `FOREGROUND_SERVICE` | Stage 4 | Required to run continuous monitoring service |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Stage 4 | Android 14+ FGS type for user-initiated gesture flashlight |
| `POST_NOTIFICATIONS` | Stage 4 | Persistent monitoring notification on Android 13+ |
| `RECEIVE_BOOT_COMPLETED` | Stage 5 | Auto-restore monitoring after reboot if user opted in |
| `INTERNET` | **NEVER** | Guaranteed 100% offline |
| `CAMERA` | **NEVER** | `CameraManager.setTorchMode()` does not require it |
| `WAKE_LOCK` | **Omitted** | Not requested unless Pixel 11 screen-off testing proves necessity |

## 6. Success Criteria
- Zero unintended permissions, zero network dependencies, zero hardcoded secrets.
- Clean MVVM separation enabling pure JVM unit testing of the gesture engine.
- Honest hardware verification reporting: no claims of screen-off Pixel 11 behavior are marked "passed" until actually tested on the physical device.
