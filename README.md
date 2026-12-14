# Advanced Location Controller Pro

Android 13+ Kotlin app for **consented location testing and diagnostics**.

## Scope

- User-selected mock locations for testing apps that the user owns or is authorized to test.
- Route simulation with explicit start/stop controls.
- Location permission, provider, GNSS, and update diagnostics.
- Optional Shizuku integration is planned for additional system diagnostics only.

This project does not attempt to bypass Bump or another third-party app's spoofing detection, server-side validation, or trust controls. A mock location is marked as mock by Android and may be rejected by apps or services.

## Target

- Android 13+ (minSdk 26 planned; targetSdk 35)
- Kotlin
- No root required
- No paid service required

## Build

Open this repository in Android Studio and let Gradle sync. The GitHub Actions workflow builds a debug APK on pushes and pull requests.

## Permissions

The app requests location permissions only when the corresponding feature is used. Background location and foreground-service behavior will be documented and requested separately where required by Android.
