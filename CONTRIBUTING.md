# Contributing to SafalGuard

Thank you for helping improve SafalGuard!

## Development Setup

1. Install **Android Studio** (or Android SDK Platform 36, Build Tools 35+, and JDK 17).
2. Clone the repository:
   ```bash
   git clone https://github.com/Safalbhurtel/Guard.git
   cd Guard
   ```
3. Run unit tests, lint, and a debug build:
   ```bash
   ./gradlew testDebugUnitTest lintRelease assembleDebug
   ```

## Signing a Release APK Locally

Release builds sign automatically when `keystore.properties` is present in the project root. When absent, Gradle produces an unsigned release APK.

1. Copy `keystore.properties.example` to `keystore.properties`.
2. Generate or point `storeFile` to your `.jks` keystore.
3. Run:
   ```bash
   ./gradlew assembleRelease
   ```

Never commit `keystore.properties`, `.jks`, `.keystore`, or `local.properties`.

## Code Guidelines

- Target **Android 8.0+ (API 26–36)** universally without hardcoding vendor-only workarounds that break standard AOSP behavior.
- Avoid `INTERNET` permissions, analytics SDKs, or continuous background polling.
- Add or update unit tests in `app/src/test` when changing window inspection, SMS command matching, or session/auth state logic.
- Verify `./gradlew testDebugUnitTest lintRelease assembleRelease` passes before opening a pull request.
