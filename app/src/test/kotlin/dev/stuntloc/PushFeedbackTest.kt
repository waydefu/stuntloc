package dev.stuntloc

import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PushFeedbackTest {
    private val running = MockState.Running(
        current = LatLng(25.0339, 121.5645),
        source = MockSource.Fixed,
        accuracyM = 5f,
        verified = true,
        pushCount = 1L,
        startedAtElapsedMs = 1_000L,
    )
    private val gates = listOf(
        MockState.NeedLocationPermission,
        MockState.NeedLocationEnabled,
        MockState.NeedDevOptionsSelection,
    )

    @Test
    fun `a pressed start is felt once it runs or fails, not before`() {
        assertEquals(PushFeedback.Started, pushFeedback(Press.Start, running))
        assertEquals(PushFeedback.Refused, pushFeedback(Press.Start, MockState.Failed("x")))
        assertNull(pushFeedback(Press.Start, MockState.Starting))
        assertNull(pushFeedback(Press.Start, MockState.Stopping))
        assertNull(pushFeedback(Press.Start, MockState.Idle))
    }

    @Test
    fun `a gate leaves the start open`() {
        for (gate in gates) assertNull(pushFeedback(Press.Start, gate), "$gate")
    }

    @Test
    fun `a pressed stop is felt when the run is gone`() {
        assertEquals(PushFeedback.Stopped, pushFeedback(Press.Stop, MockState.Idle))
        assertNull(pushFeedback(Press.Stop, running))
        assertNull(pushFeedback(Press.Stop, MockState.Stopping))
        // Stopped, but the location may not be back: not the all-clear.
        assertEquals(PushFeedback.Refused, pushFeedback(Press.Stop, MockState.Failed("x", needsCleanup = true)))
    }

    @Test
    fun `nothing is felt without a press`() {
        val states = gates + listOf(MockState.Idle, MockState.Starting, MockState.Stopping, running, MockState.Failed("x"))
        for (state in states) assertNull(pushFeedback(null, state), "$state")
    }

    @Test
    fun `the three outcomes feel different`() {
        assertEquals(3, PushFeedback.entries.map { it.constant }.toSet().size)
    }
}
