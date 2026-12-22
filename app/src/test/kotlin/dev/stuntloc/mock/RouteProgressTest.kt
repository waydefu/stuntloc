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
    fun `a loop starts over each lap and one without length shows no bar`() {
        val a = GpxPoint(LatLng(25.0, 121.0))
        val b = GpxPoint(LatLng(25.001, 121.0)) // about 111 m
        val lap = RoutePlayer(listOf(a, b), speedMps = 10.0, loop = true)
        fun percentAt(ms: Long) = lap.fixAt(ms).let { routeProgress(MockSource.Route, it.fraction, it.completed)?.percent }
        assertEquals(89, percentAt(10_000L))
        assertEquals(7, percentAt(12_000L))

        val still = RoutePlayer(listOf(a, a), speedMps = 10.0, loop = true).fixAt(5_000L)
        assertNull(routeProgress(MockSource.Route, still.fraction, still.completed))
    }
}
