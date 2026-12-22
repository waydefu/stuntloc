package dev.stuntloc.mock

import dev.stuntloc.geo.LatLng
import dev.stuntloc.route.GpxPoint
import dev.stuntloc.route.GpxTrack
import dev.stuntloc.route.RouteFix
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
    fun `a track keeps its elevations and times through the store`() {
        val track = GpxTrack("t", listOf(GpxPoint(origin, 12.0, 1_000L), GpxPoint(LatLng(25.01, 121.0), 20.0, 2_000L)))
        val payload = RoutePayloadStore.takePayload(RoutePayloadStore.put(track.positions, track, recordedPace = true)!!)!!
        assertEquals(track, payload.track)
        assertTrue(payload.recordedPace)

        val plain = RoutePayloadStore.takePayload(RoutePayloadStore.put(listOf(origin))!!)!!
        assertNull(plain.track)
        assertFalse(plain.recordedPace)
    }

    @Test
    fun `only a route reports speed, bearing and altitude`() {
        val fix = RouteFix(origin, speedMps = 1.5, bearingDeg = 90.0, elevationM = 12.0, fraction = 0.5, completed = false)
        assertEquals(Motion(1.5f, 90f, 12.0), MockService.motionOf(MockSource.Route, fix))
        for (source in listOf(MockSource.Fixed, MockSource.Scenario, MockSource.Joystick)) {
            assertEquals(Motion(), MockService.motionOf(source, fix))
        }
        val held = fix.copy(speedMps = 0.0, bearingDeg = null, elevationM = null, completed = true)
        assertEquals(Motion(0f, null, null), MockService.motionOf(MockSource.Route, held))
    }
}
