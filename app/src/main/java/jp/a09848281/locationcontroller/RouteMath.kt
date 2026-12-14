package jp.a09848281.locationcontroller

import kotlin.math.*

object RouteMath {
    fun validCoordinate(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0

    fun interpolate(startLat: Double, startLon: Double, endLat: Double, endLon: Double, fraction: Double): Pair<Double, Double> {
        val t = fraction.coerceIn(0.0, 1.0)
        return Pair(startLat + (endLat - startLat) * t, startLon + (endLon - startLon) * t)
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val radius = 6371.0088
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * radius * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}
