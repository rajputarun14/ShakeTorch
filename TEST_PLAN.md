# ChopTorch — Test Plan

## 1. Test Environment Strategy
Because this build environment has **no Android Emulator, no ADB, and no connected Google Pixel 11**, verification is split into two tiers:
1. **Automated Host Verification (Stages 1–6):**
   - `./gradlew compileDebugKotlin` / `compile_applet`
   - JUnit 4 pure-JVM unit tests (deterministic timestamped sensor sequences)
   - Robolectric 4.16.1 tests (SDK 36) for Android components, DataStore, BroadcastReceiver, and Compose UI nodes
2. **Physical Device Verification Checklist (User's Google Pixel 11):**
   - Required before claiming real-world sensor accuracy, torch latency, haptic feel, lock-screen, screen-off, or battery drain performance.

## 2. Stage-by-Stage Automated Tests
### Stage 1 (Current)
- [x] `DeviceCapabilityInspector` handles empty/missing sensors and cameras safely without throwing.
- [x] `MainActivity` launches under Robolectric with ChopTorch header & hardware profile sections visible.
- [x] Manifest audit confirms zero `INTERNET` and zero `CAMERA` permissions.

### Stage 2 (Completed — Verified on JVM/Robolectric)
- [x] Double-chop pattern within window triggers exactly one `DoubleChopTriggered` event (linear & raw gravity accel).
- [x] Single chop expires back to `IDLE` without firing.
- [x] Rebound peak inside refractory window (`< minChopIntervalMs`) ignored.
- [x] Slow gradual motion, sustained shake (4+ peaks), and vertical Z-axis drop rejected.
- [x] Gyroscope confirmation accepts wrist-flick chops and rejects zero-rotation linear bumps.
- [x] Cooldown prevents duplicate toggle during follow-through motion.
- [x] Sensitivity presets (`LOW`, `BALANCED`, `HIGH`) enforce strictly ordered thresholds.
- [x] Pocket gate suppresses trigger even on a valid double-chop and clears pending Chop 1.
- [x] `MotionDetector` handles missing sensors safely and `DiagnosticsScreen` renders waveform + controls.

### Stage 3 (Completed — Verified on Robolectric)
- [x] `FlashlightController` selects rear camera with flash and handles missing flash/unavailable safely.
- [x] `CameraManager.TorchCallback` observes external torch changes cleanly without throwing.
- [x] `HapticFeedbackController` respects user enabled toggle, produces vibration-only patterns, and never throws when vibrator absent.
- [x] Manifest declares `VIBRATE` while keeping `INTERNET` and `CAMERA` strictly absent.
- [x] `QuickTorchControlCard` and haptics switch render and respond on Overview tab.

### Stage 4 (Completed — Verified on Robolectric)
- [x] `TorchForegroundService` declares `specialUse` FGS type, subtype property, and `exported="false"`.
- [x] Manifest declares `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `VIBRATE` and keeps `INTERNET`, `CAMERA`, `WAKE_LOCK` strictly absent.
- [x] `TorchForegroundService` creates quiet notification channel and handles `ACTION_STOP` cleanly.
- [x] Monitoring starts ONLY on explicit user action; `MonitoringControlCard` renders stopped state by default.
- [x] Guards against `ForegroundServiceStartNotAllowedException` without crashing.

### Stage 5 (Completed — Verified on Robolectric)
- [x] `PocketDetector` evaluates binary and continuous proximity thresholds and degrades safely when sensor absent.
- [x] `SettingsRepository` persists and reloads all preferences locally via DataStore.
- [x] `BootCompletedReceiver` ignores unrelated intents and only restores when both `restoreOnBoot` and `monitoringOptedIn` are true.
- [x] Manifest declares `RECEIVE_BOOT_COMPLETED` and omits `INTERNET`, `CAMERA`, `WAKE_LOCK`, and `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
- [x] `Settings` tab renders gesture, protection, boot restore, and battery optimization guidance cards.

### Stage 6 (Completed — Verified on Host)
- [x] Full regression suite passes (`./gradlew :app:testDebugUnitTest` — 33/33 tests).
- [x] Final source & merged manifest audit confirms zero ads, trackers, network libs, `INTERNET`, `CAMERA`, `WAKE_LOCK`, or `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
- [x] Installable debug-signed APK built cleanly (`app/build/outputs/apk/debug/app-debug.apk`, 20 MB).

## 3. Google Pixel 11 Physical Acceptance Checklist
To be executed on the physical Pixel 11 after APK installation:
1. Open ChopTorch Stage 1/final dashboard and verify real `Sensor Hardware Matrix` (note whether Accelerometer & Gyroscope report `Wake-up` variants).
2. Perform 10 deliberate double-chops in foreground → verify toggle accuracy & haptic feel.
3. Perform 10 single chops, desk taps, pocket insertion/removal, brisk walking, and putting phone down → verify zero/minimal false triggers.
4. Open another app (Camera, Browser) and repeat double-chop → verify foreground service continues monitoring.
5. Lock the screen (AOD and screen completely OFF for 5 min / 30 min) and test double-chop → record whether Pixel 11 delivers sensor events without a wake lock or requires battery **Unrestricted** setting.
6. Toggle Flashlight from Pixel Quick Settings and verify ChopTorch stays in sync.
7. Reboot Pixel 11 with auto-start enabled → confirm monitoring notification restores cleanly.
8. Inspect Settings → Battery → App usage after 24 hours of normal use.
