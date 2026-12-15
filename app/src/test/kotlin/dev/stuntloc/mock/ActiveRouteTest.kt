package dev.stuntloc.mock

import dev.stuntloc.geo.LatLng
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** Issue #42: the playing route belongs to its run, not to the route page's draft, and never outlives the run. */
class ActiveRouteTest {
    private val a = ActiveRoute(listOf(LatLng(25.0, 121.0), LatLng(25.01, 121.0)), "a.gpx · loop", 1.4, true)
    private val running = MockState.Running(
        current = LatLng(25.0, 121.0),
        source = MockSource.Route,
        accuracyM = 5f,
        verified = true,
        pushCount = 1,
        startedAtElapsedMs = 0,
        routeFraction = 0f,
    )

    @BeforeEach
    @AfterEach
    fun reset() {
        MockStateHolder.set(MockState.Idle)
    }

    private fun startRun(): Long {
        assertTrue(MockStateHolder.tryStart())
        return MockStateHolder.adoptRun()
    }

    @Test
    fun `the run's route is kept while it plays, across publishes`() {
        val token = startRun()
        assertTrue(MockStateHolder.publishRoute(token, a))
        assertTrue(MockStateHolder.publish(token, running))
        assertTrue(MockStateHolder.publish(token, running.copy(pushCount = 2, routeFraction = 0.5f)))
        assertSame(a, MockStateHolder.activeRoute.value)
    }

    @Test
    fun `stop clears it`() {
        val token = startRun()
        MockStateHolder.publishRoute(token, a)
        MockStateHolder.publish(token, running)
        assertTrue(MockStateHolder.tryStop())
        assertNull(MockStateHolder.activeRoute.value)
    }

    @Test
    fun `a new start clears it before the new run says what it plays`() {
        val token = startRun()
        MockStateHolder.publishRoute(token, a)
        MockStateHolder.publish(token, running)
        assertTrue(MockStateHolder.tryStart())
        assertNull(MockStateHolder.activeRoute.value)
    }

    @Test
    fun `a superseded run cannot set its route over the newer run`() {
        val old = startRun()
        MockStateHolder.publish(old, running)
        val newer = startRun()
        assertFalse(MockStateHolder.publishRoute(old, a))
        assertNull(MockStateHolder.activeRoute.value)
        assertTrue(MockStateHolder.publishRoute(newer, a))
    }

    @Test
    fun `a failure or gate ends it`() {
        val token = startRun()
        MockStateHolder.publishRoute(token, a)
        MockStateHolder.publish(token, MockState.Failed("x"))
        assertNull(MockStateHolder.activeRoute.value)

        val again = startRun()
        MockStateHolder.publishRoute(again, a)
        MockStateHolder.set(MockState.NeedLocationPermission)
        assertNull(MockStateHolder.activeRoute.value)
    }
}
