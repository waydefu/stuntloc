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
    fun unconfirmedCleanupBlocksStartingAnotherRun() {
        val cleanup = MockState.Failed("Location recovery unconfirmed", needsCleanup = true)
        MockStateHolder.set(cleanup)

        assertFalse(MockStateHolder.tryStart())
        assertEquals(cleanup, MockStateHolder.state.value)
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
}
