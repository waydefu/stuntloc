package dev.stuntloc.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsWriteStatusTest {
    @Test
    fun `success for one setting cannot erase another field failure`() {
        var state = SettingsWriteStatus().begin(SettingsField.Radius)
        state = state.complete(SettingsField.Radius, state.generation(SettingsField.Radius), false)
        state = state.begin(SettingsField.MapStyle)
        state = state.complete(SettingsField.MapStyle, state.generation(SettingsField.MapStyle), true)
        assertEquals(setOf(SettingsField.Radius), state.failures)
    }

    @Test
    fun `older result cannot change latest request outcome`() {
        var state = SettingsWriteStatus().begin(SettingsField.MapStyle)
        val old = state.generation(SettingsField.MapStyle)
        state = state.begin(SettingsField.MapStyle)
        val current = state.generation(SettingsField.MapStyle)
        state = state.complete(SettingsField.MapStyle, current, false)
        assertEquals(state, state.complete(SettingsField.MapStyle, old, true))
        state = state.begin(SettingsField.MapStyle)
        state = state.complete(SettingsField.MapStyle, state.generation(SettingsField.MapStyle), true)
        assertTrue(state.failures.isEmpty())
    }
}
