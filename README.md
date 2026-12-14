# Advanced Location Controller Pro

Android location diagnostics and a local route-planning utility.

## Implemented
- Runtime coarse/fine permission flow and GPS/network provider diagnostics.
- Live updates from available GPS and network providers while the Activity is active.
- Last fix, accuracy, provider, timestamp, altitude, speed, bearing, and Android mock-provider flag.
- GNSS satellite count and satellites used in fix where supported by the device.
- OpenStreetMap view with current-location marker and route line (internet required).
- Coordinate validation, route interpolation preview, and straight-line distance calculation.
- Save and view local route history; copy current coordinates; share diagnostic text; export a route as GPX text.
- Shizuku binder and permission status/request only. No arbitrary shell commands are executed.

## Safety and privacy
Route preview is local to this app. This app does not inject location into Android or other apps, bypass mock-location detection, modify third-party apps, or defeat server-side checks. For location-provider testing, use Android Developer Options and a mock-location provider only with apps and environments you own or are authorized to test. Location updates stop when the Activity is destroyed. Saved routes are stored in app-private preferences until cleared or the app is uninstalled. No background tracking is implemented.

## Build and tests
GitHub Actions runs unit tests and assembles the debug APK. Download the `advanced-location-controller-debug` artifact from a successful workflow run. JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, compile SDK 35.

## Permissions
INTERNET, ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION. No background location, accessibility, notification listener, device-owner, or root privileges are requested.
