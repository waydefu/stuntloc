package dev.stuntloc.route

import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.bearingDegrees
import dev.stuntloc.geo.destination
import dev.stuntloc.geo.distanceMetres
import kotlin.math.cos
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RoutePlayerTest {

    private val start = LatLng(25.0, 121.0)
    private val corner = destination(start, 90.0, 100.0)
    private val end = destination(corner, 0.0, 100.0)

    /** 100 m east in 50 s, 60 s standing at the corner, then 100 m north in 10 s; climbing 0 -> 10 -> 30 m. */
    private val recorded = listOf(
        GpxPoint(start, 0.0, 0L),
        GpxPoint(corner, 10.0, 50_000L),
        GpxPoint(corner, 10.0, 110_000L),
        GpxPoint(end, 30.0, 120_000L),
    )

    @Test
    fun `constant speed reports speed, heading and interpolated elevation`() {
        val player = RoutePlayer(recorded, speedMps = 10.0, loop = false)
        val east = player.fixAt(5_000)
        assertEquals(50.0, distanceMetres(start, east.position), 0.01)
        assertEquals(10.0, east.speedMps)
        assertEquals(90.0, east.bearingDeg!!, 0.01)
        assertEquals(5.0, east.elevationM!!, 0.001)
        assertEquals(0.25, east.fraction, 0.0001)

        val north = player.fixAt(15_000)
        // Due north may come out a hair west of it, i.e. just under 360.
        assertEquals(1.0, cos(Math.toRadians(north.bearingDeg!!)), 1e-6)
        assertEquals(20.0, north.elevationM!!, 0.01)
        assertFalse(north.completed)
    }

    @Test
    fun `the end is held at standstill, with no heading`() {
        for (player in listOf(
            RoutePlayer(recorded, speedMps = 10.0, loop = false),
            RoutePlayer(recorded, speedMps = 10.0, loop = false, recordedPace = true),
        )) {
            val done = player.fixAt(500_000)
            assertEquals(end, done.position)
            assertEquals(0.0, done.speedMps)
            assertNull(done.bearingDeg)
            assertEquals(30.0, done.elevationM)
            assertEquals(1.0, done.fraction)
            assertTrue(done.completed)
        }
    }

    @Test
    fun `recorded pace follows the file, stop included`() {
        val player = RoutePlayer(recorded, speedMps = 99.0, loop = false, recordedPace = true)
        val slow = player.fixAt(25_000)
        assertEquals(2.0, slow.speedMps, 0.001)
        assertEquals(50.0, distanceMetres(start, slow.position), 0.01)

        val standing = player.fixAt(80_000)
        assertEquals(corner, standing.position)
        assertEquals(0.0, standing.speedMps)
        assertNull(standing.bearingDeg)
        assertFalse(standing.completed)

        val fast = player.fixAt(115_000)
        assertEquals(10.0, fast.speedMps, 0.001)
        assertEquals(20.0, fast.elevationM!!, 0.001)
        assertEquals(0.75, fast.fraction, 0.0001)
    }

    @Test
    fun `a loop starts over and never completes`() {
        val constant = RoutePlayer(recorded, speedMps = 10.0, loop = true).fixAt(25_000)
        assertEquals(50.0, distanceMetres(start, constant.position), 0.01)
        assertFalse(constant.completed)

        val timed = RoutePlayer(recorded, speedMps = 10.0, loop = true, recordedPace = true).fixAt(145_000)
        assertEquals(50.0, distanceMetres(start, timed.position), 0.01)
        assertFalse(timed.completed)
    }

    @Test
    fun `points sharing one time are passed at once`() {
        val points = listOf(GpxPoint(start, timeMs = 0L), GpxPoint(corner, timeMs = 0L), GpxPoint(end, timeMs = 10_000L))
        val fix = RoutePlayer(points, 1.0, loop = false, recordedPace = true).fixAt(5_000)
        assertEquals(50.0, distanceMetres(corner, fix.position), 0.01)
        assertEquals(10.0, fix.speedMps, 0.001)
    }

    @Test
    fun `without usable times the recorded pace falls back to the constant speed`() {
        val points = recorded.map { it.copy(timeMs = null) }
        assertEquals(10.0, RoutePlayer(points, 10.0, loop = false, recordedPace = true).fixAt(1_000).speedMps)
    }

    @Test
    fun `elevation is unknown between points unless both have one`() {
        val points = listOf(GpxPoint(start, 5.0), GpxPoint(corner))
        val player = RoutePlayer(points, 10.0, loop = false)
        assertEquals(5.0, player.fixAt(0).elevationM)
        assertNull(player.fixAt(5_000).elevationM)
    }

    @Test
    fun `a single point stands still`() {
        val fix = RoutePlayer(listOf(GpxPoint(start)), speedMps = 0.0, loop = false).fixAt(60_000)
        assertEquals(start, fix.position)
        assertEquals(0.0, fix.speedMps)
        assertNull(fix.bearingDeg)
        assertTrue(fix.completed)
        assertFalse(RoutePlayer(listOf(GpxPoint(start)), speedMps = 5.0, loop = true).fixAt(60_000).completed)
    }

    @Test
    fun `bearings cover the compass and the antimeridian`() {
        assertEquals(180.0, bearingDegrees(end, corner)!!, 0.01)
        assertEquals(270.0, bearingDegrees(corner, start)!!, 0.01)
        assertEquals(90.0, bearingDegrees(LatLng(0.0, 179.9), LatLng(0.0, -179.9))!!, 0.0001)
        assertNull(bearingDegrees(start, start))
    }
}
