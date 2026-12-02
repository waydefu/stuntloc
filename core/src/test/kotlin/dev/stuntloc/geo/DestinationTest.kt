package dev.stuntloc.geo

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DestinationTest {

    private val taipei101 = LatLng(25.0339, 121.5645)

    @Test
    fun `zero distance stays put`() {
        val p = destination(taipei101, 123.0, 0.0)
        assertEquals(taipei101.lat, p.lat, 1e-12)
        assertEquals(taipei101.lon, p.lon, 1e-12)
    }

    @Test
    fun `due north keeps longitude`() {
        val p = destination(taipei101, 0.0, 1_000.0)
        assertEquals(taipei101.lon, p.lon, 1e-12)
        assertTrue(p.lat > taipei101.lat)
    }

    @Test
    fun `due east along the equator keeps latitude`() {
        val p = destination(LatLng(0.0, 10.0), 90.0, 50_000.0)
        assertEquals(0.0, p.lat, 1e-9)
        assertTrue(p.lon > 10.0)
    }

    @Test
    fun `haversine measures back exactly what was travelled`() {
        // The property the scenario screen depends on: edge minus one metre must measure as radius minus one.
        for (bearing in listOf(0.0, 45.0, 90.0, 137.0, 180.0, 270.0, 359.0)) {
            for (metres in listOf(1.0, 49.0, 51.0, 500.0, 50_000.0)) {
                val p = destination(taipei101, bearing, metres)
                assertEquals(metres, distanceMetres(taipei101, p), 1e-6, "bearing $bearing, $metres m")
            }
        }
    }

    @Test
    fun `geofence edge points land on the right side of the boundary`() {
        val radius = 50.0
        val inside = destination(taipei101, 0.0, radius - 1.0)
        val outside = destination(taipei101, 0.0, radius + 1.0)
        assertTrue(distanceMetres(taipei101, inside) < radius)
        assertTrue(distanceMetres(taipei101, outside) > radius)
    }

    @Test
    fun `crossing the antimeridian folds longitude back into range`() {
        val p = destination(LatLng(0.0, 179.9), 90.0, 50_000.0)
        assertTrue(p.lon in -180.0..180.0, "lon ${p.lon}")
        assertTrue(p.lon < 0, "should wrap to the western hemisphere, got ${p.lon}")
        assertEquals(50_000.0, distanceMetres(LatLng(0.0, 179.9), p), 1e-6)
    }

    @Test
    fun `travelling over the pole stays valid`() {
        val p = destination(LatLng(89.9, 0.0), 0.0, 50_000.0)
        assertTrue(abs(p.lat) <= 90.0 && p.lon in -180.0..180.0)
    }
}
