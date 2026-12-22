package dev.stuntloc.ui

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.destination
import kotlin.math.log2
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HomeCameraTest {
    private val taipei = LatLng(25.0339, 121.5645)
    private val other = LatLng(24.1477, 120.6736)
    private val area = DpSize(400.dp, 500.dp)

    @Test
    fun `another point keeps the zoom the user pinched to`() {
        assertEquals(other to 12.5, cameraFor(CameraGoal.Pin(other), CameraGoal.Pin(taipei), reset = false, zoom = 12.5, area = area))
        assertEquals(other to 12.5, cameraFor(CameraGoal.Pin(other), CameraGoal.Run(taipei), reset = false, zoom = 12.5, area = area))
    }

    @Test
    fun `a new map, the locate key and a view of something larger give the usual zoom back`() {
        val pin = CameraGoal.Pin(taipei)
        assertEquals(taipei to POINT_ZOOM, cameraFor(pin, null, reset = false, zoom = 3.0, area = area))
        assertEquals(taipei to POINT_ZOOM, cameraFor(pin, pin, reset = true, zoom = 3.0, area = area))
        assertEquals(taipei to POINT_ZOOM, cameraFor(pin, CameraGoal.Fence(taipei, 5000.0), reset = false, zoom = 11.0, area = area))
    }

    @Test
    fun `a geofence fits the narrower side of the free map`() {
        val (centre, zoom) = cameraFor(CameraGoal.Fence(taipei, 1000.0), null, reset = false, zoom = 16.0, area = area)
        assertEquals(taipei, centre)
        assertEquals(160.0, 1000 * dpPerMetre(taipei.lat, zoom), 0.01) // 80% of 400dp, half of it a side
        // Its centre moved: same size, same zoom as the user left it.
        assertEquals(11.0, cameraFor(CameraGoal.Fence(other, 1000.0), CameraGoal.Fence(taipei, 1000.0), false, 11.0, area).second)
        // Tiny ones stop where the map has no more detail.
        assertEquals(18.0, cameraFor(CameraGoal.Fence(taipei, 2.0), null, false, 16.0, area).second)
    }

    @Test
    fun `a route is shown whole, whatever its shape`() {
        val corner = destination(destination(taipei, 0.0, 3000.0), 90.0, 9000.0)
        val box = boxOf(listOf(taipei, corner))!!
        val (centre, zoom) = cameraFor(CameraGoal.Whole(box), CameraGoal.Pin(other), reset = false, zoom = 16.0, area = area)
        for (end in listOf(taipei, corner)) {
            val at = offsetOnMap(centre, zoom, end)
            assertTrue(at.x.value in -200.1f..200.1f && at.y.value in -250f..250f, "$at")
        }
        // The long side fills 80% of the map.
        assertEquals(320f, (offsetOnMap(centre, zoom, corner).x - offsetOnMap(centre, zoom, taipei).x).value, 0.5f)
        // A route that never moves is a point.
        assertEquals(18.0, cameraFor(CameraGoal.Whole(boxOf(listOf(taipei))!!), null, false, 3.0, area).second)
    }

    @Test
    fun `a run comes close enough to see it move, and no closer than the user wants`() {
        val whole = CameraGoal.Whole(boxOf(listOf(taipei, other))!!)
        assertEquals(other to 15.0, cameraFor(CameraGoal.Run(other), whole, reset = false, zoom = 8.0, area = area))
        assertEquals(other to 13.0, cameraFor(CameraGoal.Run(other), CameraGoal.Run(taipei), reset = false, zoom = 13.0, area = area))
        assertEquals(other to 15.0, cameraFor(CameraGoal.Run(other), CameraGoal.Run(other), reset = true, zoom = 13.0, area = area))
    }

    @Test
    fun `marks land where the map draws the place`() {
        // 100 m east at zoom 16: MapLibre's world is 512dp x 2^zoom wide.
        val east = offsetOnMap(taipei, 16.0, destination(taipei, 90.0, 100.0))
        assertEquals(100 * dpPerMetre(taipei.lat, 16.0), east.x.value.toDouble(), 0.3)
        assertEquals(0f, east.y.value, 0.01f)
        assertTrue(offsetOnMap(taipei, 16.0, destination(taipei, 0.0, 100.0)).y < 0.dp, "north is up")
        // One zoom level doubles it.
        assertEquals(1.0, log2(dpPerMetre(0.0, 11.0) / dpPerMetre(0.0, 10.0)), 1e-9)
        // Across the 180° meridian the short way.
        assertTrue(offsetOnMap(LatLng(0.0, 179.99), 10.0, LatLng(0.0, -179.99)).x.value in 1f..100f)
    }

    @Test
    fun `a nudge while zooming does not let go of the position`() {
        assertFalse(leavesPosition(offsetOnMap(taipei, 16.0, destination(taipei, 90.0, 20.0))))
        assertTrue(leavesPosition(offsetOnMap(taipei, 16.0, destination(taipei, 90.0, 200.0))))
    }
}
