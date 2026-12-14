# Advanced Location Controller Pro

Android location diagnostics and local-only route simulation app.

## Features
- Runtime location permission and provider diagnostics.
- Last-known location and accuracy display.
- GNSS satellite status when exposed by the device.
- Route interpolation preview inside this app.
- Optional Shizuku connection and permission status.

## Safety boundary
The route simulator only calculates and displays coordinates inside this app. It does not inject coordinates into Android or other apps. This project does not spoof location for Bump or other third-party services, bypass mock-location detection, modify another app, or defeat server-side location validation. Android mock locations are explicitly marked as mock and may be rejected by other apps.

## Target
- Android 8.0+ (minSdk 26), target Android 13+ devices.
- Kotlin, Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17.
- Root is not required. Shizuku is optional and is only used for connection/permission status in this release.

## Build
Open the repository in Android Studio and sync Gradle. GitHub Actions builds a debug APK on pushes to main and pull requests. Download the APK from the workflow run Artifacts section.

## Permissions
Only foreground coarse/fine location permissions are requested. Background location, accessibility, notification listener, usage access, and device-owner privileges are not requested because the current feature set does not need them.
