package dev.stuntloc.mock

import dev.stuntloc.geo.LatLng
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MockRoutePayloadAndStateTest {

    private val origin = LatLng(25.0339, 121.5645)

    @AfterEach
    fun tearDown() {
        RoutePayloadStore.clearForTest()
    }

    @Test
    fun `put and take transfer points once and release entry`() {
        val route = listOf(LatLng(25.0, 121.0), LatLng(25.1, 121.1))
        val token = RoutePayloadStore.put(route)
        assertNotNull(token)
        assertTrue(token!! > 0L)

        assertEquals(route, RoutePayloadStore.take(token))
        assertNull(RoutePayloadStore.take(token))
    }

    @Test
    fun `put snapshots caller list against later mutation`() {
        val mutable = mutableListOf(LatLng(25.0, 121.0), LatLng(25.1, 121.1))
        val token = RoutePayloadStore.put(mutable)!!
        mutable.clear()
        assertEquals(2, RoutePayloadStore.take(token)?.size)
    }

    @Test
    fun `put rejects empty and over-limit routes while accepting MAX_ROUTE_POINTS`() {
        assertNull(RoutePayloadStore.put(emptyList()))

        val atLimit = List(RoutePayloadStore.MAX_ROUTE_POINTS) { origin }
        val limitToken = RoutePayloadStore.put(atLimit)
        assertNotNull(limitToken)
        assertEquals(RoutePayloadStore.MAX_ROUTE_POINTS, RoutePayloadStore.take(limitToken!!)?.size)

        val overLimit = List(RoutePayloadStore.MAX_ROUTE_POINTS + 1) { origin }
        assertNull(RoutePayloadStore.put(overLimit))
    }

    @Test
    fun `remove drops unconsumed payload`() {
        val token = RoutePayloadStore.put(listOf(origin))!!
        RoutePayloadStore.remove(token)
        assertNull(RoutePayloadStore.take(token))
    }

    @Test
    fun `single-slot store overwrites prior unconsumed payload and guards remove against stale tokens`() {
        val firstRoute = listOf(LatLng(25.0, 121.0))
        val secondRoute = listOf(LatLng(25.1, 121.1), LatLng(25.2, 121.2))
        val firstToken = RoutePayloadStore.put(firstRoute)!!
        val secondToken = RoutePayloadStore.put(secondRoute)!!

        assertNull(RoutePayloadStore.take(firstToken))

        RoutePayloadStore.remove(firstToken)
        assertEquals(secondRoute, RoutePayloadStore.take(secondToken))
    }

    @Test
    fun requestIdentitySurvivesTakeAndIsInvalidatedAtAcceptanceOfReplacement() {
        val first = RoutePayloadStore.put(listOf(origin))!!
        assertEquals(listOf(origin), RoutePayloadStore.take(first))
        assertTrue(RoutePayloadStore.isCurrent(first))

        val second = RoutePayloadStore.put(listOf(origin))!!
        assertFalse(RoutePayloadStore.isCurrent(first))
        // A late callback or old service teardown must leave the replacement in place.
        RoutePayloadStore.remove(first)
        assertTrue(RoutePayloadStore.isCurrent(second))
        assertEquals(listOf(origin), RoutePayloadStore.take(second))

        RoutePayloadStore.clear()
        assertFalse(RoutePayloadStore.isCurrent(second))
    }

    @Test
    fun `clear discards any unconsumed payload`() {
        val token = RoutePayloadStore.put(listOf(origin))!!
        RoutePayloadStore.clear()
        assertNull(RoutePayloadStore.take(token))
    }

    @Test
    fun `concurrent put produces distinct tokens`() {
        val threads = 8
        val perThread = 50
        val pool = Executors.newFixedThreadPool(threads)
        val ready = CountDownLatch(threads)
        val tokens = Collections.synchronizedSet(mutableSetOf<Long>())
        try {
            val futures = (0 until threads).map {
                pool.submit {
                    ready.countDown()
                    ready.await(5, TimeUnit.SECONDS)
                    repeat(perThread) {
                        val token = RoutePayloadStore.put(listOf(origin))!!
                        tokens.add(token)
                        RoutePayloadStore.remove(token)
                    }
                }
            }
            futures.forEach { it.get(10, TimeUnit.SECONDS) }
            assertEquals(threads * perThread, tokens.size)
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `running state defaults routeCompleted to false and supports completed true`() {
        val running = MockState.Running(
            current = origin,
            source = MockSource.Route,
            accuracyM = 5f,
            verified = true,
            pushCount = 10L,
            startedAtElapsedMs = 1_000L,
            routeFraction = 0.5f,
        )
        assertFalse(running.routeCompleted)

        val done = running.copy(routeFraction = 1.0f, routeCompleted = true)
        assertTrue(done.routeCompleted)
        assertEquals(1_000L, running.lastPushElapsedMs)

        val pushedLater = running.copy(lastPushElapsedMs = 4_500L)
        assertEquals(4_500L, pushedLater.lastPushElapsedMs)
    }

    @Test
    fun `isRouteCompleted only triggers for non-looping Route at or past end`() {
        assertFalse(MockService.isRouteCompleted(MockSource.Route, loopRoute = false, travelledMetres = 99.9, totalMetres = 100.0))
        assertTrue(MockService.isRouteCompleted(MockSource.Route, loopRoute = false, travelledMetres = 100.0, totalMetres = 100.0))
        assertTrue(MockService.isRouteCompleted(MockSource.Route, loopRoute = false, travelledMetres = 150.0, totalMetres = 100.0))
        assertTrue(MockService.isRouteCompleted(MockSource.Route, loopRoute = false, travelledMetres = 0.0, totalMetres = 0.0))

        assertFalse(MockService.isRouteCompleted(MockSource.Route, loopRoute = true, travelledMetres = 150.0, totalMetres = 100.0))
        assertFalse(MockService.isRouteCompleted(MockSource.Fixed, loopRoute = false, travelledMetres = 100.0, totalMetres = 0.0))
        assertFalse(MockService.isRouteCompleted(MockSource.Joystick, loopRoute = false, travelledMetres = 100.0, totalMetres = 100.0))
        assertFalse(MockService.isRouteCompleted(MockSource.Scenario, loopRoute = false, travelledMetres = 100.0, totalMetres = 0.0))
        assertFalse(MockService.isRouteCompleted(MockSource.Route, loopRoute = false, travelledMetres = Double.NaN, totalMetres = 100.0))
        assertFalse(MockService.isRouteCompleted(MockSource.Route, loopRoute = false, travelledMetres = Double.POSITIVE_INFINITY, totalMetres = 100.0))
    }
}
