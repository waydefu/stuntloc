package dev.stuntloc.geo

import kotlin.math.PI
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Expected values are derived from the formula rather than hand-computed, so a
 * typo in the test cannot quietly agree with a typo in the implementation.
 */
class HaversineTest {

    private val oneDegree = EARTH_RADIUS_M * PI / 180.0

    @Test
    fun `same point is zero`() {
        val p = LatLng(25.033, 121.5654)
        assertEquals(0.0, distanceMetres(p, p), 1e-9)
    }

    @Test
    fun `one degree of latitude at the equator`() {
        assertEquals(oneDegree, distanceMetres(LatLng(0.0, 0.0), LatLng(1.0, 0.0)), 1e-6)
    }

    @Test
    fun `one degree of latitude is the same anywhere`() {
        // Meridians are great circles, so this holds at any longitude.
        assertEquals(oneDegree, distanceMetres(LatLng(60.0, 100.0), LatLng(61.0, 100.0)), 1e-6)
    }

    @Test
    fun `quarter of the equator`() {
        assertEquals(
            EARTH_RADIUS_M * PI / 2,
            distanceMetres(LatLng(0.0, 0.0), LatLng(0.0, 90.0)),
            1e-6,
        )
    }

    @Test
    fun `antipodal points are half the circumference`() {
        assertEquals(
            EARTH_RADIUS_M * PI,
            distanceMetres(LatLng(0.0, 0.0), LatLng(0.0, 180.0)),
            1e-3,
        )
    }

    @Test
    fun `pole to pole`() {
        assertEquals(
            EARTH_RADIUS_M * PI,
            distanceMetres(LatLng(90.0, 0.0), LatLng(-90.0, 0.0)),
            1e-3,
        )
    }

    @Test
    fun `crossing the antimeridian takes the short way`() {
        // 179E to 179W is two degrees apart, not 358.
        assertEquals(
            2 * oneDegree,
            distanceMetres(LatLng(0.0, 179.0), LatLng(0.0, -179.0)),
            1e-6,
        )
    }

    @Test
    fun `longitude degrees shrink towards the poles`() {
        val atEquator = distanceMetres(LatLng(0.0, 0.0), LatLng(0.0, 1.0))
        val atSixty = distanceMetres(LatLng(60.0, 0.0), LatLng(60.0, 1.0))
        // cos(60 degrees) is exactly 0.5.
        assertEquals(atEquator / 2, atSixty, 1.0)
    }

    @Test
    fun `is symmetric`() {
        val a = LatLng(25.0478, 121.5170)
        val b = LatLng(25.0339, 121.5645)
        assertEquals(distanceMetres(a, b), distanceMetres(b, a), 1e-9)
    }

    @Test
    fun `geofence boundary resolution is sub-metre`() {
        // The scenario list in the design doc needs "edge plus or minus one
        // metre" to be distinguishable, so the formula must resolve well
        // below a metre at city scale.
        val centre = LatLng(25.0339, 121.5645)
        val oneMetreNorth = LatLng(centre.lat + 1.0 / oneDegree, centre.lon)
        assertEquals(1.0, distanceMetres(centre, oneMetreNorth), 0.01)
    }

    @Test
    fun `never returns NaN for extreme input`() {
        val corners = listOf(
            LatLng(90.0, 180.0), LatLng(-90.0, -180.0),
            LatLng(0.0, 0.0), LatLng(90.0, -180.0),
        )
        for (a in corners) for (b in corners) {
            assertTrue(distanceMetres(a, b).isFinite(), "distance($a, $b) was not finite")
        }
    }
}
