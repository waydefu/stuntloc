package dev.stuntloc.geo

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InterpolateTest {

    private val taipeiStation = LatLng(25.0478, 121.5170)
    private val taipei101 = LatLng(25.0339, 121.5645)

    @Test
    fun `fraction zero and one return the ends exactly`() {
        assertEquals(taipeiStation, interpolate(taipeiStation, taipei101, 0.0))
        assertEquals(taipei101, interpolate(taipeiStation, taipei101, 1.0))
    }

    @Test
    fun `fraction outside the range is clamped`() {
        assertEquals(taipeiStation, interpolate(taipeiStation, taipei101, -5.0))
        assertEquals(taipei101, interpolate(taipeiStation, taipei101, 5.0))
    }

    @Test
    fun `midpoint along the equator`() {
        val mid = interpolate(LatLng(0.0, 0.0), LatLng(0.0, 90.0), 0.5)
        assertEquals(0.0, mid.lat, 1e-9)
        assertEquals(45.0, mid.lon, 1e-9)
    }

    @Test
    fun `midpoint along a meridian`() {
        val mid = interpolate(LatLng(0.0, 10.0), LatLng(60.0, 10.0), 0.5)
        assertEquals(30.0, mid.lat, 1e-9)
        assertEquals(10.0, mid.lon, 1e-9)
    }

    @Test
    fun `midpoint across the antimeridian lands on the antimeridian`() {
        // This is the case naive lat/lon blending gets wrong: it would give
        // longitude 0 and send the marker through Africa.
        val mid = interpolate(LatLng(0.0, 179.0), LatLng(0.0, -179.0), 0.5)
        assertEquals(0.0, mid.lat, 1e-9)
        assertEquals(180.0, abs(mid.lon), 1e-9)
    }

    @Test
    fun `identical points do not produce NaN`() {
        val p = LatLng(25.033, 121.5654)
        val mid = interpolate(p, p, 0.5)
        assertTrue(mid.lat.isFinite() && mid.lon.isFinite())
        assertEquals(p, mid)
    }

    @Test
    fun `points a hair apart do not produce NaN`() {
        val a = LatLng(25.033, 121.5654)
        val b = LatLng(25.033 + 1e-12, 121.5654)
        val mid = interpolate(a, b, 0.5)
        assertTrue(mid.lat.isFinite() && mid.lon.isFinite())
    }

    @Test
    fun `halfway is halfway by distance`() {
        val mid = interpolate(taipeiStation, taipei101, 0.5)
        val toStart = distanceMetres(taipeiStation, mid)
        val toEnd = distanceMetres(mid, taipei101)
        assertEquals(toStart, toEnd, 0.01)
    }

    @Test
    fun `antipodal points interpolate deterministically along a great circle without falling to 0,0`() {
        val cases = listOf(
            LatLng(0.0, 0.0) to LatLng(0.0, 180.0),
            LatLng(0.0, 90.0) to LatLng(0.0, -90.0),
            LatLng(45.0, 0.0) to LatLng(-45.0, 180.0),
            LatLng(90.0, 0.0) to LatLng(-90.0, 0.0),
        )
        val quarterTurn = Math.PI / 2.0 * EARTH_RADIUS_M
        for ((from, to) in cases) {
            for (f in listOf(0.1, 0.25, 0.5, 0.75, 0.9)) {
                val p = interpolate(from, to, f)
                assertTrue(p.lat.isFinite() && p.lon.isFinite(), "non-finite for $from -> $to @ $f")
                assertTrue(p != LatLng(0.0, 0.0), "collapsed to (0,0) for $from -> $to @ $f")
            }
            val mid = interpolate(from, to, 0.5)
            assertEquals(quarterTurn, distanceMetres(from, mid), 1.0, "from..mid for $from -> $to")
            assertEquals(quarterTurn, distanceMetres(mid, to), 1.0, "mid..to for $from -> $to")
        }
    }

    @Test
    fun `near-antipodal points stay finite and near halfway without collapsing`() {
        val from = LatLng(25.0339, 121.5645)
        val to = LatLng(-25.0339 + 1e-8, -58.4355)
        val mid = interpolate(from, to, 0.5)
        assertTrue(mid.lat.isFinite() && mid.lon.isFinite())
        assertTrue(mid != LatLng(0.0, 0.0))
        val quarterTurn = Math.PI / 2.0 * EARTH_RADIUS_M
        assertEquals(quarterTurn, distanceMetres(from, mid), 5.0)
        assertEquals(quarterTurn, distanceMetres(mid, to), 5.0)
    }

    @Test
    fun `non-finite fraction is rejected`() {
        for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) {
                interpolate(taipeiStation, taipei101, bad)
            }
        }
    }
}

class RouteWalkerTest {

    private val equatorLeg = listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0))

    @Test
    fun `empty route is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { RouteWalker(emptyList()) }
    }

    @Test
    fun `single point route has zero length and never moves`() {
        val p = LatLng(25.033, 121.5654)
        val walker = RouteWalker(listOf(p))
        assertEquals(0.0, walker.totalMetres)
        assertEquals(p, walker.positionAt(0.0))
        assertEquals(p, walker.positionAt(10_000.0))
        assertEquals(p, walker.positionAt(-10_000.0))
    }

    @Test
    fun `fraction runs from 0 to 1 and clamps past either end`() {
        val walker = RouteWalker(equatorLeg)
        val total = walker.totalMetres
        assertEquals(0.0, walker.fractionAt(0.0))
        assertEquals(0.58, walker.fractionAt(total * 0.58), 1e-9)
        assertEquals(1.0, walker.fractionAt(total * 3))
        assertEquals(0.0, walker.fractionAt(-1.0))
        assertEquals(1.0, RouteWalker(listOf(LatLng(1.0, 1.0))).fractionAt(0.0))
    }

    @Test
    fun `repeated identical points do not divide by zero`() {
        val p = LatLng(25.033, 121.5654)
        val walker = RouteWalker(listOf(p, p, p))
        assertEquals(0.0, walker.totalMetres)
        assertEquals(p, walker.positionAt(5.0))
    }

    @Test
    fun `total length is the sum of the legs`() {
        val walker = RouteWalker(
            listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(0.0, 2.0)),
        )
        val oneLeg = distanceMetres(LatLng(0.0, 0.0), LatLng(0.0, 1.0))
        assertEquals(2 * oneLeg, walker.totalMetres, 1e-6)
    }

    @Test
    fun `ends are exact`() {
        val walker = RouteWalker(equatorLeg)
        assertEquals(equatorLeg.first(), walker.positionAt(0.0))
        assertEquals(equatorLeg.last(), walker.positionAt(walker.totalMetres))
    }

    @Test
    fun `distance is clamped at both ends`() {
        val walker = RouteWalker(equatorLeg)
        assertEquals(equatorLeg.first(), walker.positionAt(-1.0))
        assertEquals(equatorLeg.last(), walker.positionAt(walker.totalMetres * 10))
    }

    @Test
    fun `on a single leg the sample is exactly the distance asked for`() {
        val walker = RouteWalker(equatorLeg)
        for (d in listOf(0.0, 100.0, 5_000.0, walker.totalMetres / 2)) {
            val at = walker.positionAt(d)
            assertEquals(d, distanceMetres(equatorLeg.first(), at), 0.01, "at $d m")
        }
    }

    @Test
    fun `sampling walks the whole route without skipping or backtracking`() {
        // Three legs with two right-angle bends: the case where a wrong
        // segment lookup would either skip a leg or jump backwards.
        val walker = RouteWalker(
            listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(1.0, 1.0), LatLng(1.0, 0.0)),
        )
        val samples = 500
        val step = walker.totalMetres / samples

        var previous = walker.positionAt(0.0)
        var travelled = 0.0
        repeat(samples) {
            val next = walker.positionAt((it + 1) * step)
            val hop = distanceMetres(previous, next)
            // Each hop is one step forward, never a jump. A skipped leg or a
            // backwards lookup would show up here before the total does.
            assertTrue(hop <= step * 1.5, "hop of $hop m at sample $it, step is $step m")
            travelled += hop
            previous = next
        }

        // Summing the chords recovers the route length. Chords cut the corner
        // at each bend, so the sum lands slightly short: the error is bounded
        // by about one step per bend, which at 500 samples is ~0.2%.
        assertEquals(walker.totalMetres, travelled, walker.totalMetres * 0.005)
        assertEquals(walker.points.last(), previous)
    }

    @Test
    fun `a looping pusher wraps without jumping`() {
        // The service loops with distance modulo total; check the wrap point
        // lands back at the start rather than somewhere arbitrary.
        val walker = RouteWalker(equatorLeg)
        val total = walker.totalMetres
        assertEquals(walker.positionAt(0.0), walker.positionAt(total % total))
        val justAfterWrap = walker.positionAt((total + 1.0) % total)
        assertTrue(distanceMetres(equatorLeg.first(), justAfterWrap) < 1.5)
    }

    @Test
    fun `non-finite distance is rejected by positionAt and fractionAt`() {
        val walker = RouteWalker(equatorLeg)
        for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { walker.positionAt(bad) }
            assertThrows(IllegalArgumentException::class.java) { walker.fractionAt(bad) }
        }
    }
}
