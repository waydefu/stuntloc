package dev.stuntloc.mock

import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockService.Companion.routeProgress
import dev.stuntloc.mock.MockService.RouteProgress
import dev.stuntloc.route.GpxPoint
import dev.stuntloc.route.RoutePlayer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RouteProgressTest {

    @Test
    fun `only a route has a bar`() {
        for (source in listOf(MockSource.Fixed, MockSource.Scenario, MockSource.Joystick)) {
            assertNull(routeProgress(source, 0.5), "$source")
            assertNull(routeProgress(source, 1.0, completed = true), "$source")
        }
        assertEquals(RouteProgress(50, live = true), routeProgress(MockSource.Route, 0.5))
    }

    @Test
    fun `percent rounds down, so 100 means arrived`() {
        assertEquals(RouteProgress(0, live = true), routeProgress(MockSource.Route, 0.0))
        assertEquals(RouteProgress(0, live = true), routeProgress(MockSource.Route, 0.0099))
        assertEquals(RouteProgress(99, live = true), routeProgress(MockSource.Route, 0.9999))
        assertEquals(RouteProgress(100, live = false), routeProgress(MockSource.Route, 1.0, completed = true))
    }

    @Test
    fun `a dismissed live update keeps its bar but is not promoted again`() {
        assertEquals(RouteProgress(50, live = false), routeProgress(MockSource.Route, 0.5, dismissed = true))
    }

    @Test
    fun `a route without length shows no bar`() {
        assertNull(routeProgress(MockSource.Route, 1.0, hasLength = false))
        assertNull(routeProgress(MockSource.Route, 1.0, completed = true, hasLength = false))
    }

    @Test
    fun `a recording that rests at its end keeps the bar until it is over`() {
        val a = LatLng(25.0, 121.0)
        val b = LatLng(25.001, 121.0)
        val player = RoutePlayer(
            listOf(GpxPoint(a, timeMs = 0L), GpxPoint(b, timeMs = 10_000L), GpxPoint(b, timeMs = 60_000L)),
            speedMps = 1.0,
            loop = false,
            recordedPace = true,
        )
        fun progressAt(ms: Long) = player.fixAt(ms).let { routeProgress(MockSource.Route, it.fraction, it.completed) }
        assertEquals(RouteProgress(50, live = true), progressAt(5_000L))
        assertEquals(RouteProgress(100, live = true), progressAt(30_000L))
        assertEquals(RouteProgress(100, live = false), progressAt(60_000L))
    }

    @Test
    fun `a loop starts over each lap`() {
        val a = GpxPoint(LatLng(25.0, 121.0))
        val b = GpxPoint(LatLng(25.001, 121.0)) // about 111 m
        val lap = RoutePlayer(listOf(a, b), speedMps = 10.0, loop = true)
        fun percentAt(ms: Long) = lap.fixAt(ms).let { routeProgress(MockSource.Route, it.fraction, it.completed)?.percent }
        assertEquals(89, percentAt(10_000L))
        assertEquals(7, percentAt(12_000L))
    }
}
