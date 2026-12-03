package dev.stuntloc.geo

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ScenariosTest {

    private val centre = LatLng(25.0339, 121.5645)

    @Test
    fun `four points in a fixed order`() {
        assertEquals(
            listOf(ScenarioKind.Centre, ScenarioKind.InsideEdge, ScenarioKind.OutsideEdge, ScenarioKind.Teleport),
            scenarios(centre, 50.0).map { it.kind },
        )
    }

    @Test
    fun `each point measures back to its intended distance`() {
        val r = 50.0
        val byKind = scenarios(centre, r).associate { it.kind to distanceMetres(centre, it.position) }
        assertEquals(0.0, byKind.getValue(ScenarioKind.Centre), 1e-9)
        assertEquals(r - 1.0, byKind.getValue(ScenarioKind.InsideEdge), 1e-6)
        assertEquals(r + 1.0, byKind.getValue(ScenarioKind.OutsideEdge), 1e-6)
        assertEquals(TELEPORT_METRES, byKind.getValue(ScenarioKind.Teleport), 1e-6)
    }

    @Test
    fun `edge points straddle the boundary for small and large fences`() {
        for (r in listOf(2.0, 10.0, 100.0, 5_000.0)) {
            val s = scenarios(centre, r).associateBy { it.kind }
            assertTrue(distanceMetres(centre, s.getValue(ScenarioKind.InsideEdge).position) < r, "inside, r=$r")
            assertTrue(distanceMetres(centre, s.getValue(ScenarioKind.OutsideEdge).position) > r, "outside, r=$r")
        }
    }

    @Test
    fun `a radius too small to have an inside edge is rejected`() {
        for (r in listOf(1.0, 0.5, 0.0, -10.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java, { scenarios(centre, r) }, "r=$r")
        }
    }

    @Test
    fun `accepts MAX_RADIUS_METRES and rejects anything larger`() {
        val maxScenarios = scenarios(centre, MAX_RADIUS_METRES).associateBy { it.kind }
        assertEquals(4, maxScenarios.size)
        assertTrue(distanceMetres(centre, maxScenarios.getValue(ScenarioKind.InsideEdge).position) < MAX_RADIUS_METRES)
        assertTrue(distanceMetres(centre, maxScenarios.getValue(ScenarioKind.OutsideEdge).position) > MAX_RADIUS_METRES)

        for (r in listOf(MAX_RADIUS_METRES + 1.0, 10_000_000.0, Double.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java, { scenarios(centre, r) }, "r=$r")
        }
    }
}
