# SafalGuard

Minimal, offline-first Android anti-theft protection built with Kotlin and Jetpack Compose.

SafalGuard uses your phone's existing screen lock (PIN, Pattern, Password, or Biometrics) to protect shutdown controls, connectivity toggles, and recovery tools—with zero internet permissions, zero analytics SDKs, and near-zero idle battery impact.

---

## Screenshots

| Home (Armed Shield) | Protection Rules | SMS Commands | Setup & Permissions |
| :---: | :---: | :---: | :---: |
| ![Home Screen](docs/screenshots/home.png) | ![Protection Rules](docs/screenshots/rules.png) | ![SMS Commands](docs/screenshots/sms.png) | ![Setup & Permissions](docs/screenshots/setup.png) |

---

## Features

> **Beta Notice:** **Lock-Screen Power Menu Protection** and **Quick Settings Blocking** are currently in **BETA**. System UI layouts, power dialogs, and background process restrictions vary across OEM ROMs (Pixel/AOSP, One UI, HyperOS/MIUI, ColorOS, FuntouchOS). Offline SMS location tracking, Remote Siren, Low-Battery Last Ping, Device Admin, and Failed-Unlock Intruder Capture are stable.

- **Native Screen-Lock Authentication**
  - Uses Android's `BiometricPrompt` and `KeyguardManager` across Android 8.0–16 (API 26–36).
  - No separate app PIN or password database to maintain.
  - Disarming protection, disabling critical rules, removing Device Admin, or viewing captured intruder photos requires device verification.

- **Lock-Screen Power Menu & Quick Settings Shield** `[BETA]`
  - Event-driven `AccessibilityService` (`SafalGuardAccessibilityService`) inspects system UI windows **only while the device is actively locked**.
  - Detects and collapses unauthorized Power Menu dialogs (Power Off / Restart sliders and dialogs) and Quick Settings connectivity toggles (Wi-Fi, Hotspot, Mobile Data, Airplane Mode, Location, Bluetooth) across AOSP/Pixel, Samsung One UI, Xiaomi MIUI/HyperOS, Oppo/OnePlus ColorOS, and Vivo FuntouchOS.
  - Displays a dark glass system overlay (`ShieldOverlayManager`) requiring device lock verification before access is permitted.
  - Isolates the Compose UI in a separate `:ui` process (`excludeFromRecents="true"`, `singleTask`) and promotes the bound shield with `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` so swiping away the UI card does not tear down active protection.

- **Offline SMS Location Responder**
  - Manifest-declared `BroadcastReceiver` (`SmsCommandReceiver`) ignores untrusted messages immediately.
  - Supports unlimited trusted contacts with an all-country dial-code picker and a privacy-preserving `ACTION_PICK` contact selector (no `READ_CONTACTS` permission required).
  - Masked, case-insensitive location command fetches a single offline satellite GPS fix (`LocationManager.GPS_PROVIDER`) with a 15-second fallback to last-known GPS/Network coordinates, then replies over SMS (with dual-SIM subscription fallback) containing a Google Maps link, accuracy in meters, and battery percentage.

- **Fail-Safe Remote Siren**
  - Separate masked, case-insensitive SMS siren keyword.
  - Overrides Do Not Disturb (when `ACCESS_NOTIFICATION_POLICY` is granted), silent/vibrate ringer mode, and `STREAM_ALARM` mute/volume, then plays a 30-second alarm using `MediaPlayer` with a `ToneGenerator` fallback.
  - Stops automatically after 30 seconds or immediately upon device unlock (`ACTION_USER_PRESENT`), restoring previous volume, ringer mode, and DND settings.

- **Low-Battery Last Ping**
  - Listens for `Intent.ACTION_BATTERY_LOW` and sends a single last-known/GPS location SMS to trusted contacts once per charge cycle.

- **Failed-Unlock Intruder Photo & Anti-Uninstall**
  - Uses `DeviceAdminReceiver` (`watch-login`) to deter casual uninstallation and count consecutive failed unlock attempts.
  - After 3 consecutive failed unlocks, captures a single low-resolution front-camera photo via Camera2 (`IntruderCameraCapture`) and stores it in app-private storage (with an optional toggle to save copies to `Pictures/SafalGuard`).
  - Intruder photos can only be viewed after passing the device screen lock.

---

## Privacy & Architecture

- **Offline by design:** Declares no `INTERNET` permission. All data stays on-device.
- **Event-driven:** No continuous GPS polling, no Firebase/analytics, and no background timers when idle. Short-lived wake locks run only inside `AntiTheftTaskService` during an active SMS, low-battery, or intruder-photo event.
- **Cross-process state sync:** `SafalGuardStateProvider` (a non-exported `ContentProvider`) syncs configuration safely between `:ui` (`MainActivity`) and the background guard process.

---

## Compatibility

- **Minimum SDK:** Android 8.0 (API 26)
- **Target SDK:** Android 15 (API 35)
- **Compile SDK:** Android 16 (API 36)
- **Hardware:** Telephonic, camera, GPS, and biometric features are marked `android:required="false"` so devices without specific hardware degrade cleanly.

---

## Building from Source

### Prerequisites

- JDK 17
- Android SDK Platform 36 & Build Tools 35+

### Commands

Run unit tests, release lint, and build an APK:

```bash
./gradlew testDebugUnitTest lintRelease assembleRelease
```

### Signed Release Builds

Release signing is automatically enabled when `keystore.properties` exists in the project root, and skipped (producing an unsigned release APK) when absent:

1. Copy `keystore.properties.example` to `keystore.properties`.
2. Set `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.
3. Run:
   ```bash
   ./gradlew assembleRelease
   ```

> **Note:** Keep `keystore.properties`, `*.jks`, `*.keystore`, and `local.properties` untracked. All four are ignored in `.gitignore`.

---

## Contributing & Security

- See [CONTRIBUTING.md](CONTRIBUTING.md) for setup and pull request guidelines.
- See [SECURITY.md](SECURITY.md) for responsible vulnerability reporting.
- Released under the [MIT License](LICENSE).
