package dev.stuntloc.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ScenarioRadiusInputTest {

    @Test
    fun `rapid typing ignores delayed intermediate settings emissions`() {
        var state = ScenarioRadiusInputState(
            radiusText = "50",
            pendingSubmittedRadius = null,
            lastObservedSettingsRadius = 50.0,
        )

        val (after10, emitted10) = state.onUserInput("10")
        assertEquals(10.0, emitted10)
        val (after100, emitted100) = after10.onUserInput("100")
        assertEquals(100.0, emitted100)
        state = after100

        // Delayed DataStore emission for 10.0 arrives while user already typed "100".
        state = reconcileRadiusFromSettings(state, 10.0)
        assertEquals("100", state.radiusText)
        assertEquals(100.0, state.pendingSubmittedRadius)

        // Matching 100.0 arrives: clears pending without overwriting user text.
        state = reconcileRadiusFromSettings(state, 100.0)
        assertEquals("100", state.radiusText)
        assertNull(state.pendingSubmittedRadius)
    }

    @Test
    fun `backspacing to empty preserves empty field when delayed emission arrives`() {
        var state = ScenarioRadiusInputState(
            radiusText = "50",
            pendingSubmittedRadius = null,
            lastObservedSettingsRadius = 50.0,
        )

        val (after5, emitted5) = state.onUserInput("5")
        assertEquals(5.0, emitted5)
        val (afterEmpty, emittedEmpty) = after5.onUserInput("")
        assertNull(emittedEmpty)
        state = afterEmpty

        state = reconcileRadiusFromSettings(state, 5.0)
        assertEquals("", state.radiusText)
        assertNull(state.pendingSubmittedRadius)
    }

    @Test
    fun `external settings change syncs text when no pending write exists`() {
        var state = ScenarioRadiusInputState(
            radiusText = "100",
            pendingSubmittedRadius = null,
            lastObservedSettingsRadius = 100.0,
        )

        state = reconcileRadiusFromSettings(state, 50.0)
        assertEquals("50", state.radiusText)
        assertEquals(50.0, state.lastObservedSettingsRadius)
    }

    @Test
    fun `trailing decimal formatting is preserved when pending matches`() {
        var state = ScenarioRadiusInputState(
            radiusText = "50",
            pendingSubmittedRadius = null,
            lastObservedSettingsRadius = 50.0,
        )
        val (afterTyped, emitted) = state.onUserInput("100.0")
        assertEquals(100.0, emitted)
        state = reconcileRadiusFromSettings(afterTyped, 100.0)
        assertEquals("100.0", state.radiusText)
        assertNull(state.pendingSubmittedRadius)
    }

    @Test
    fun `same-value re-entry clears pending without emitting redundant write`() {
        val initial = ScenarioRadiusInputState(
            radiusText = "50",
            pendingSubmittedRadius = null,
            lastObservedSettingsRadius = 50.0,
        )
        val (sameValueState, emittedSame) = initial.onUserInput("50.0")
        assertNull(emittedSame)
        assertEquals("50.0", sameValueState.radiusText)
        assertNull(sameValueState.pendingSubmittedRadius)

        // Rapid revert while another write (10.0) is in flight still submits 50.0 so delayed 10.0 is ignored.
        val (after10, emitted10) = initial.onUserInput("10")
        assertEquals(10.0, emitted10)
        val (reverted, emitted50) = after10.onUserInput("50")
        assertEquals(50.0, emitted50)
        assertEquals(50.0, reverted.pendingSubmittedRadius)
    }

    @Test
    fun `clearPendingOnWriteError allows subsequent external settings updates`() {
        val initial = ScenarioRadiusInputState(
            radiusText = "50",
            pendingSubmittedRadius = null,
            lastObservedSettingsRadius = 50.0,
        )
        val (after120, emitted120) = initial.onUserInput("120")
        assertEquals(120.0, emitted120)
        assertEquals(120.0, after120.pendingSubmittedRadius)

        val cleared = clearPendingOnWriteError(after120)
        assertNull(cleared.pendingSubmittedRadius)

        val synced = reconcileRadiusFromSettings(cleared, 80.0)
        assertEquals("80", synced.radiusText)
        assertEquals(80.0, synced.lastObservedSettingsRadius)
    }
}
