package dev.stuntloc.ui

import dev.stuntloc.geo.LatLng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RouteShapeTest {
    private fun ends(line: String) = Regex("""\[([\d.]+),([\d.]+)]""").findAll(line).map { it.value }.toList()

    @Test
    fun `a short route is one line through every point`() {
        val shape = RouteShape(listOf(LatLng(25.0, 121.0), LatLng(25.0, 121.01), LatLng(25.01, 121.01)))
        assertEquals(1, shape.parts.size)
        assertEquals(listOf("[121.0000000,25.0000000]", "[121.0100000,25.0000000]", "[121.0100000,25.0100000]"), ends(shape.parts[0]).distinct())
    }

    @Test
    fun `a long route is cut into parts that join, even between two points`() {
        val far = listOf(LatLng(25.0, 121.0), LatLng(25.0, 121.2)) // 20 km
        val parts = RouteShape(far).parts.map(::ends)
        assertEquals(5, parts.size)
        parts.zipWithNext { a, b -> assertEquals(a.last(), b.first()) }
        assertEquals("[121.0000000,25.0000000]", parts.first().first())
        assertEquals("[121.2000000,25.0000000]", parts.last().last())
    }

    @Test
    fun `a very long route does not fill the map with layers`() {
        assertEquals(16, RouteShape(listOf(LatLng(22.0, 120.0), LatLng(25.0, 121.0))).parts.size)
    }

    @Test
    fun `parts behind are bright, parts ahead dim, and one is in between`() {
        assertEquals(listOf(2f, 0.5f, 0f, 0f), List(4) { passedOfPart(it, 4, 0.375f) })
        assertTrue(List(4) { passedOfPart(it, 4, 1f) }.all { it > 1f })
        assertTrue(List(4) { passedOfPart(it, 4, 0f) }.all { it == 0f })
    }

    @Test
    fun `a single point is no line, and a route that stays in one place is no crash`() {
        assertEquals(emptyList<String>(), RouteShape(listOf(LatLng(25.0, 121.0))).parts)
        assertEquals(1, RouteShape(List(3) { LatLng(25.0, 121.0) }).parts.size)
    }
}
