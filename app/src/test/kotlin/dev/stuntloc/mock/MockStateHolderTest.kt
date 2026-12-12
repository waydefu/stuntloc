package dev.stuntloc.mock

import dev.stuntloc.geo.LatLng
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class MockStateHolderTest {

    private val sampleRunning = MockState.Running(
        current = LatLng(25.0330, 121.5654),
        source = MockSource.Fixed,
        accuracyM = 5.0f,
        verified = true,
        pushCount = 3L,
        startedAtElapsedMs = 100L,
    )

    @BeforeEach
    fun resetBefore() {
        MockStateHolder.set(MockState.Idle)
    }

    @AfterEach
    fun resetAfter() {
        MockStateHolder.set(MockState.Idle)
    }

    @Test
    fun `STL-07 tryStart transitions to Starting from Idle, Running, Failed, and Need states`() {
        val startableStates = listOf(
            MockState.Idle,
            sampleRunning,
            MockState.Failed("previous failure"),
            MockState.NeedLocationPermission,
            MockState.NeedLocationEnabled,
            MockState.NeedDevOptionsSelection,
        )

        for (initial in startableStates) {
            MockStateHolder.set(initial)
            assertTrue(MockStateHolder.tryStart(), "tryStart should succeed from $initial")
            assertEquals(MockState.Starting, MockStateHolder.state.value)
        }
    }

    @Test
    fun `STL-07 tryStart rejects re-entry when already Starting or Stopping`() {
        MockStateHolder.set(MockState.Starting)
        assertFalse(MockStateHolder.tryStart())
        assertEquals(MockState.Starting, MockStateHolder.state.value)

        MockStateHolder.set(MockState.Stopping)
        assertFalse(MockStateHolder.tryStart())
        assertEquals(MockState.Stopping, MockStateHolder.state.value)
    }

    @Test
    fun `STL-08 tryStop succeeds only from Starting and Running`() {
        MockStateHolder.set(MockState.Starting)
        assertTrue(MockStateHolder.tryStop())
        assertEquals(MockState.Stopping, MockStateHolder.state.value)

        MockStateHolder.set(sampleRunning)
        assertTrue(MockStateHolder.tryStop())
        assertEquals(MockState.Stopping, MockStateHolder.state.value)

        val nonStoppableStates = listOf(
            MockState.Idle,
            MockState.Stopping,
            MockState.Failed("err"),
            MockState.NeedLocationPermission,
            MockState.NeedLocationEnabled,
            MockState.NeedDevOptionsSelection,
        )

        for (initial in nonStoppableStates) {
            MockStateHolder.set(initial)
            assertFalse(MockStateHolder.tryStop(), "tryStop should reject from $initial")
            assertEquals(initial, MockStateHolder.state.value)
        }
    }

    @Test
    fun `STL-07 STL-08 concurrent tryStart and tryStop allow at most one winner`() {
        val threads = 8
        val pool = Executors.newFixedThreadPool(threads)
        try {
            repeat(20) {
                MockStateHolder.set(MockState.Idle)
                val gate = CountDownLatch(1)
                val startWinners = AtomicInteger(0)
                val startFutures = (1..threads).map {
                    pool.submit {
                        gate.await(5, TimeUnit.SECONDS)
                        if (MockStateHolder.tryStart()) startWinners.incrementAndGet()
                    }
                }
                gate.countDown()
                startFutures.forEach { it.get(5, TimeUnit.SECONDS) }
                assertEquals(1, startWinners.get())
                assertEquals(MockState.Starting, MockStateHolder.state.value)

                val stopGate = CountDownLatch(1)
                val stopWinners = AtomicInteger(0)
                val stopFutures = (1..threads).map {
                    pool.submit {
                        stopGate.await(5, TimeUnit.SECONDS)
                        if (MockStateHolder.tryStop()) stopWinners.incrementAndGet()
                    }
                }
                stopGate.countDown()
                stopFutures.forEach { it.get(5, TimeUnit.SECONDS) }
                assertEquals(1, stopWinners.get())
                assertEquals(MockState.Stopping, MockStateHolder.state.value)
            }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `issue 45 a superseded run cannot publish Running over an accepted restart`() {
        assertTrue(MockStateHolder.tryStart())
        val old = MockStateHolder.adoptRun()
        assertTrue(MockStateHolder.publish(old, sampleRunning))

        // The activity accepts a restart; the service has not reached onStartCommand yet.
        assertTrue(MockStateHolder.tryStart())
        assertFalse(MockStateHolder.publish(old, sampleRunning.copy(pushCount = 4L)))
        assertEquals(MockState.Starting, MockStateHolder.state.value)

        // The new session adopts the run tryStart opened, and its first Running is published.
        val next = MockStateHolder.adoptRun()
        val first = sampleRunning.copy(pushCount = 1L)
        assertTrue(MockStateHolder.publish(next, first))
        assertEquals(first, MockStateHolder.state.value)
        assertFalse(MockStateHolder.publish(old, sampleRunning.copy(pushCount = 5L)))
        assertEquals(first, MockStateHolder.state.value)
    }

    @Test
    fun `issue 45 a superseded run cannot publish Running or its own failure over an accepted stop`() {
        assertTrue(MockStateHolder.tryStart())
        val old = MockStateHolder.adoptRun()
        assertTrue(MockStateHolder.publish(old, sampleRunning))

        assertTrue(MockStateHolder.tryStop())
        assertFalse(MockStateHolder.publish(old, sampleRunning.copy(pushCount = 4L)))
        assertFalse(MockStateHolder.publish(old, MockState.Failed("late failure")))
        assertEquals(MockState.Stopping, MockStateHolder.state.value)
    }

    @Test
    fun `issue 45 adoptRun keeps the run tryStart opened and opens one when the service starts unannounced`() {
        assertTrue(MockStateHolder.tryStart())
        val announced = MockStateHolder.adoptRun()
        assertEquals(announced, MockStateHolder.adoptRun())
        assertTrue(MockStateHolder.publish(announced, sampleRunning))

        // No tryStart this time: the state is Running, so the service opens a run of its own.
        val unannounced = MockStateHolder.adoptRun()
        assertEquals(MockState.Starting, MockStateHolder.state.value)
        assertFalse(MockStateHolder.publish(announced, sampleRunning.copy(pushCount = 4L)))
        assertTrue(MockStateHolder.publish(unannounced, sampleRunning))
    }

    @Test
    fun `issue 45 racing publishes from a superseded run never land after tryStop returns`() {
        val pool = Executors.newFixedThreadPool(4)
        try {
            repeat(200) {
                MockStateHolder.set(MockState.Idle)
                assertTrue(MockStateHolder.tryStart())
                val old = MockStateHolder.adoptRun()
                assertTrue(MockStateHolder.publish(old, sampleRunning))
                val go = CountDownLatch(1)
                val publishers = (1..3).map {
                    pool.submit {
                        go.await(5, TimeUnit.SECONDS)
                        repeat(50) { n -> MockStateHolder.publish(old, sampleRunning.copy(pushCount = n.toLong())) }
                    }
                }
                go.countDown()
                assertTrue(MockStateHolder.tryStop())
                // Checked while the publishers may still be running: none of them may undo the accepted stop.
                assertEquals(MockState.Stopping, MockStateHolder.state.value)
                publishers.forEach { it.get(5, TimeUnit.SECONDS) }
                assertEquals(MockState.Stopping, MockStateHolder.state.value)
            }
        } finally {
            pool.shutdownNow()
        }
    }
}
