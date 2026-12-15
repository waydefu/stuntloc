package dev.stuntloc.mock

import android.location.LocationManager
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Issue #46: an unconfirmed provider removal is reported apart from "push stopped" and blocks a new start. */
class CleanupUnconfirmedTest {

    private val failed = CleanupResult.Failed(
        linkedMapOf(
            LocationManager.GPS_PROVIDER to SecurityException("denied"),
            LocationManager.NETWORK_PROVIDER to SecurityException("denied"),
        ),
    )

    private fun text(providers: String, retried: Boolean) = (if (retried) "RETRY " else "FIRST ") + providers

    @AfterEach
    fun reset() {
        MockStateHolder.set(MockState.Idle)
    }

    @Test
    fun `a user stop with unconfirmed cleanup reports only the cleanup notice`() {
        val state = MockService.cleanupUnconfirmed(MockState.Stopping, failed, ::text)
        assertTrue(state.needsCleanup)
        assertNull(state.cause)
        assertEquals("FIRST gps、network", state.reason)
    }

    @Test
    fun `the failure that ended the run stays visible ahead of the cleanup notice`() {
        val state = MockService.cleanupUnconfirmed(MockState.Failed("推送被拒：X"), failed, ::text)
        assertEquals("推送被拒：X", state.cause)
        assertEquals("推送被拒：X\nFIRST gps、network", state.reason)
    }

    @Test
    fun `a failed retry says so and keeps the original cause`() {
        val first = MockService.cleanupUnconfirmed(MockState.Failed("推送被拒：X"), failed, ::text)
        val retried = MockService.cleanupUnconfirmed(first, failed, ::text)
        assertEquals("推送被拒：X", retried.cause)
        assertEquals("推送被拒：X\nRETRY gps、network", retried.reason)
        assertTrue(retried.needsCleanup)
    }

    @Test
    fun `tryStart is refused while cleanup is unconfirmed but not after an ordinary failure`() {
        MockStateHolder.set(MockState.Failed("x", needsCleanup = true))
        assertFalse(MockStateHolder.tryStart())
        assertTrue(MockStateHolder.state.value.needsCleanup)

        MockStateHolder.set(MockState.Failed("x"))
        assertTrue(MockStateHolder.tryStart())
    }

    @Test
    fun `only an unconfirmed cleanup failure needs cleanup`() {
        assertFalse(MockState.Idle.needsCleanup)
        assertFalse(MockState.NeedDevOptionsSelection.needsCleanup)
        assertFalse(MockState.Failed("x").needsCleanup)
    }

    @Test
    fun `a confirmed cleanup is Confirmed whatever the obligation`() {
        for (obligation in listOf(true, false)) {
            assertEquals(
                CleanupOutcome.Confirmed,
                MockService.cleanupOutcome(CleanupResult.Cleaned, obligation, MockState.Stopping, ::text),
            )
        }
    }

    @Test
    fun `no obligation means no alarm - first run never granted, or startup without the marker`() {
        // onDestroy after a start refused at the AppOp check: providersStarted false, no marker.
        assertEquals(
            CleanupOutcome.NothingToClean,
            MockService.cleanupOutcome(failed, obligation = false, MockState.NeedDevOptionsSelection, ::text),
        )
        // Application.onCreate with no marker from an earlier run.
        assertEquals(
            CleanupOutcome.NothingToClean,
            MockService.cleanupOutcome(failed, obligation = false, MockState.Idle, ::text),
        )
    }

    @Test
    fun `an obligation turns an unconfirmed removal into the needsCleanup state`() {
        val outcome = MockService.cleanupOutcome(failed, obligation = true, MockState.NeedDevOptionsSelection, ::text)
        val state = assertInstanceOf(CleanupOutcome.Unconfirmed::class.java, outcome).state
        assertTrue(state.needsCleanup)
        assertEquals("FIRST gps、network", state.reason)
    }

    @Test
    fun `a retry that fails again reports a retried notice`() {
        val first = MockService.cleanupUnconfirmed(MockState.Stopping, failed, ::text)
        val outcome = MockService.cleanupOutcome(failed, obligation = true, first, ::text)
        assertEquals("RETRY gps、network", assertInstanceOf(CleanupOutcome.Unconfirmed::class.java, outcome).state.reason)
    }

    @Test
    fun `a start the service adopts replaces needsCleanup - the marker, not this state, keeps the obligation`() {
        MockStateHolder.set(MockState.Failed("x", needsCleanup = true))
        assertFalse(MockStateHolder.tryStart())
        MockStateHolder.adoptRun()
        assertEquals(MockState.Starting, MockStateHolder.state.value)
    }
}
