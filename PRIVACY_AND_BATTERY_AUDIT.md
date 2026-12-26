# ChopTorch — Privacy, Permissions & Battery Audit (Stage 6)

## 1. Merged Manifest Permission Audit
Verified against `app/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml`:

| Permission | Reason |
|---|---|
| `android.permission.VIBRATE` | Vibration-only haptic confirmation on torch toggle |
| `android.permission.FOREGROUND_SERVICE` | Continuous gesture monitoring service |
| `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` | Android 14+ FGS type (`specialUse`) |
| `android.permission.POST_NOTIFICATIONS` | Persistent status & Stop/Toggle notification controls (API 33+) |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Optional reboot recovery when user opts in |
| `com.aistudio.choptorch.kxqvrm.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Auto-generated AndroidX internal receiver protection |

### Confirmed Absent (Zero Transitive Injection)
- `INTERNET`, `ACCESS_NETWORK_STATE`
- `CAMERA` (not required for `CameraManager.setTorchMode`)
- `WAKE_LOCK` (no permanent wake locks)
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
- Location, Storage, Media, Contacts, Microphone

## 2. Offline & Dependency Audit
- Source scan across `app/src/main/` confirmed zero references to `HttpURLConnection`, `OkHttp`, `Retrofit`, `Firebase`, `WakeLock`, ads, or analytics SDKs.
- Unused template dependencies (Firebase, Room, Retrofit, OkHttp, Moshi, Coil) are commented out in `app/build.gradle.kts`.
- `android:allowBackup="false"` with explicit exclusions in `backup_rules.xml` and `data_extraction_rules.xml`.
- Preferences are stored strictly on-device in Jetpack DataStore (`choptorch_settings`).

## 3. Battery Optimization Profile
- Monitoring starts **only** on explicit user activation.
- **No permanent `PARTIAL_WAKE_LOCK`** is held.
- Accelerometer & optional gyroscope use `SENSOR_DELAY_GAME` while active for snappy chop detection; proximity pocket guard uses lower-power `SENSOR_DELAY_NORMAL` and stops immediately when Pocket Guard is toggled OFF.
- Foreground diagnostics preview stops automatically when the foreground service starts or when the UI closes (`ViewModel.onCleared()`).
- In-app **Battery Optimization** card directs users to standard Android Settings → App Battery Usage → **Unrestricted** if desired for screen-off reliability on Pixel 11.

## 4. APK Build & Signing Status
- **Installable APK:** `app/build/outputs/apk/debug/app-debug.apk` (**20 MB**), signed with the project's `debugConfig` keystore.
- **Release keystore note:** `STORE_PASSWORD` and `KEY_PASSWORD` environment variables are not configured in this build container, so no release-signed keystore was fabricated. Export via AI Studio's APK/AAB build settings or sign locally with your own upload keystore if desired.
