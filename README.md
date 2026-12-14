# Advanced Location Controller Pro

Android location diagnostics, OpenStreetMap view, and local route planner.

- Runtime coarse/fine location permission and GPS/network provider diagnostics.
- Live location updates while the Activity is active; last fix, accuracy, provider, timestamp, and mock-provider flag.
- GNSS satellite count and satellites used in fix when supported by the device.
- OpenStreetMap map, current-position marker, and route polyline. Internet is required for map tiles and Leaflet CDN.
- Coordinate validation, local route preview, and locally saved route history.
- Shizuku connection/permission status only; no arbitrary shell execution.

## Safety and privacy
Route preview calculates coordinates only inside this app. It does not inject locations into Android or other apps, bypass mock-location detection, modify third-party apps, or defeat server-side checks. Use Android Developer Options mock-location provider only for apps and test environments you own or are authorized to test. Location updates stop when the Activity is destroyed. Saved routes remain in app-private storage until cleared or the app is uninstalled.

## Build
GitHub Actions runs `gradle assembleDebug` on pushes and pull requests. Download the `advanced-location-controller-debug` artifact from a successful run. JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, compile SDK 35.

## Permissions
INTERNET, ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION. No background tracking, accessibility, notification listener, device-owner, or root privileges are requested.
