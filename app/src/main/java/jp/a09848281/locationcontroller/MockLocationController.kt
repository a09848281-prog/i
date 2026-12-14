package jp.a09848281.locationcontroller

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock

/**
 * Android's transparent test-provider API.
 * The user must select this app under Developer options > Select mock location app.
 * Mock locations remain marked as mock by Android.
 */
class MockLocationController(context: Context) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val provider = LocationManager.GPS_PROVIDER
    var isRunning: Boolean = false
        private set

    fun start(latitude: Double, longitude: Double) {
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)

        if (!manager.getProvider(provider).let { it != null }) {
            // The test provider is registered below when the platform has no active test provider.
        }
        runCatching { manager.removeTestProvider(provider) }
        manager.addTestProvider(
            provider,
            false, false, false, false,
            true, true, true,
            android.location.Criteria.POWER_MEDIUM,
            android.location.Criteria.ACCURACY_FINE
        )
        manager.setTestProviderEnabled(provider, true)
        isRunning = true
        publish(latitude, longitude, 5f)
    }

    fun publish(latitude: Double, longitude: Double, accuracyMeters: Float = 5f) {
        check(isRunning) { "Mock location provider is not running" }
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)
        val now = System.currentTimeMillis()
        val location = Location(provider).apply {
            this.latitude = latitude
            this.longitude = longitude
            accuracy = accuracyMeters.coerceAtLeast(1f)
            time = now
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            altitude = 0.0
            speed = 0f
            bearing = 0f
        }
        manager.setTestProviderLocation(provider, location)
    }

    fun stop() {
        if (!isRunning) return
        runCatching { manager.setTestProviderEnabled(provider, false) }
        runCatching { manager.removeTestProvider(provider) }
        isRunning = false
    }
}
