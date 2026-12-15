package dev.stuntloc.ui

import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.ScenarioKind
import dev.stuntloc.geo.distanceMetres
import dev.stuntloc.geo.scenarios
import dev.stuntloc.mock.MockState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.junit.jupiter.api.Test

/** Issue #43: the card distances must tell the 1 m inside/outside points apart at every supported radius. */
class ScenarioDistanceLabelTest {

    private val centre = LatLng(25.033, 121.5654)

    private fun labels(radius: Double): Map<ScenarioKind, String> =
        scenarios(centre, radius).associate { it.kind to distanceLabel(distanceMetres(centre, it.position)) }

    @ParameterizedTest
    @ValueSource(doubles = [100.0, 2_000.0, 50_000.0, 1_000_000.0])
    fun `inside and outside edge labels differ and differ from the teleport label`(radius: Double) {
        val l = labels(radius)
        assertNotEquals(l[ScenarioKind.InsideEdge], l[ScenarioKind.OutsideEdge])
        assertNotEquals(l[ScenarioKind.InsideEdge], l[ScenarioKind.Teleport])
        assertNotEquals(l[ScenarioKind.OutsideEdge], l[ScenarioKind.Teleport])
    }

    @Test
    fun `labels at the reviewed radii`() {
        assertEquals("99.00 m", labels(100.0)[ScenarioKind.InsideEdge])
        assertEquals("101.00 m", labels(100.0)[ScenarioKind.OutsideEdge])
        assertEquals("1,999.0 m", labels(2_000.0)[ScenarioKind.InsideEdge])
        assertEquals("2,001.0 m", labels(2_000.0)[ScenarioKind.OutsideEdge])
        assertEquals("49,999.0 m", labels(50_000.0)[ScenarioKind.InsideEdge])
        assertEquals("50,001.0 m", labels(50_000.0)[ScenarioKind.OutsideEdge])
        assertEquals("50,000.0 m", labels(50_000.0)[ScenarioKind.Teleport])
        assertEquals("999,999.0 m", labels(1_000_000.0)[ScenarioKind.InsideEdge])
        assertEquals("1,000,001.0 m", labels(1_000_000.0)[ScenarioKind.OutsideEdge])
    }

    @Test
    fun `an invalid radius disables only the two edge cards`() {
        for (kind in ScenarioKind.entries) {
            val edge = kind == ScenarioKind.InsideEdge || kind == ScenarioKind.OutsideEdge
            assertEquals(!edge, isScenarioCardEnabled(kind, radiusValid = false, state = MockState.Idle), "$kind")
            assertTrue(isScenarioCardEnabled(kind, radiusValid = true, state = MockState.Idle), "$kind")
            assertFalse(isScenarioCardEnabled(kind, radiusValid = true, state = MockState.Stopping), "$kind")
            assertFalse(
                isScenarioCardEnabled(kind, radiusValid = true, state = MockState.Failed("x", needsCleanup = true)),
                "$kind",
            )
        }
    }
}
