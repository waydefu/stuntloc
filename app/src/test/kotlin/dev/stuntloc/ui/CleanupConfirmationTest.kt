package dev.stuntloc.ui

import dev.stuntloc.mock.MockState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The confirmation after a cleanup retry, which also keeps the main key from turning into 開始 under the thumb. */
class CleanupConfirmationTest {
    private val at = 10_000L

    @Test
    fun `the key waits first, then the notice stays, then both are gone`() {
        assertEquals(CleanupConfirmation.Locked, cleanupConfirmation(MockState.Idle, at, at))
        assertEquals(CleanupConfirmation.Locked, cleanupConfirmation(MockState.Idle, at, at + CLEANUP_CONFIRMED_LOCK_MS - 1))
        assertEquals(CleanupConfirmation.Shown, cleanupConfirmation(MockState.Idle, at, at + CLEANUP_CONFIRMED_LOCK_MS))
        assertEquals(CleanupConfirmation.Shown, cleanupConfirmation(MockState.Idle, at, at + CLEANUP_CONFIRMED_SHOW_MS - 1))
        assertNull(cleanupConfirmation(MockState.Idle, at, at + CLEANUP_CONFIRMED_SHOW_MS))
    }

    @Test
    fun `nothing before any confirmation or before its time`() {
        assertNull(cleanupConfirmation(MockState.Idle, 0L, at))
        assertNull(cleanupConfirmation(MockState.Idle, at, at - 1))
    }

    @Test
    fun `only the idle screen shows it`() {
        assertNull(cleanupConfirmation(MockState.Starting, at, at))
        assertNull(cleanupConfirmation(MockState.NeedDevOptionsSelection, at, at))
        assertNull(cleanupConfirmation(MockState.Failed("x", needsCleanup = true), at, at))
    }
}
