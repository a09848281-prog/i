package jp.a09848281.locationcontroller

import org.junit.Assert.*
import org.junit.Test

class RouteMathTest {
    @Test fun acceptsValidCoordinates() {
        assertTrue(RouteMath.validCoordinate(35.0, 139.0))
        assertTrue(RouteMath.validCoordinate(-90.0, -180.0))
        assertTrue(RouteMath.validCoordinate(90.0, 180.0))
    }
    @Test fun rejectsInvalidAndNonFiniteCoordinates() {
        assertFalse(RouteMath.validCoordinate(90.1, 0.0))
        assertFalse(RouteMath.validCoordinate(0.0, 180.1))
        assertFalse(RouteMath.validCoordinate(Double.NaN, 0.0))
        assertFalse(RouteMath.validCoordinate(0.0, Double.POSITIVE_INFINITY))
    }
    @Test fun interpolatesAndClampsFraction() {
        assertEquals(Pair(5.0, 10.0), RouteMath.interpolate(0.0, 0.0, 10.0, 20.0, 0.5))
        assertEquals(Pair(0.0, 0.0), RouteMath.interpolate(0.0, 0.0, 10.0, 20.0, -1.0))
        assertEquals(Pair(10.0, 20.0), RouteMath.interpolate(0.0, 0.0, 10.0, 20.0, 2.0))
    }
    @Test fun distanceIsZeroForSamePointAndPositiveForDifferentPoints() {
        assertEquals(0.0, RouteMath.distanceKm(35.0, 139.0, 35.0, 139.0), 0.000001)
        assertTrue(RouteMath.distanceKm(35.0, 139.0, 36.0, 140.0) > 0.0)
    }
}
