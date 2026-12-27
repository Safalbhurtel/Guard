# Security Policy

## Scope

SafalGuard relies solely on standard Android platform security APIs (`BiometricPrompt`, `KeyguardManager`, `DevicePolicyManager`, `AccessibilityService`, `LocationManager`, `SmsManager`, and `Camera2`). It includes no network stack or `INTERNET` permission.

## Reporting a Vulnerability

If you discover a lock-screen bypass, authentication flaw, SMS authorization issue, or privilege/storage leak:

1. **Do not** open a public GitHub issue with exploit details.
2. Report it privately using **GitHub Security Advisories** ("Report a vulnerability" under the repository's **Security** tab) or contact the repository maintainer directly.
3. Include affected Android version, device/OEM, reproduction steps, and expected vs. actual behavior.
