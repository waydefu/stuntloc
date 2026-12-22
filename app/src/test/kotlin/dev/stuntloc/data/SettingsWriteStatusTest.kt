package dev.stuntloc.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsWriteStatusTest {
    @Test
    fun `success for one setting cannot erase another field failure`() {
        var state = SettingsWriteStatus().begin(SettingsField.Radius, "s:1")
        state = state.complete(SettingsField.Radius, "s:1", false)
        state = state.begin(SettingsField.MapStyle, "s:2")
        state = state.complete(SettingsField.MapStyle, "s:2", true)
        assertEquals(setOf(SettingsField.Radius), state.failures)
    }

    @Test
    fun `older result cannot change latest request outcome and repeated failure has its own token`() {
        var state = SettingsWriteStatus().begin(SettingsField.MapStyle, "s:1")
        state = state.begin(SettingsField.MapStyle, "s:2").complete(SettingsField.MapStyle, "s:2", false)
        assertEquals(state, state.complete(SettingsField.MapStyle, "s:1", true))
        state = state.begin(SettingsField.MapStyle, "s:3")
        assertEquals(WritePhase.Pending, state[SettingsField.MapStyle]?.phase)
        state = state.complete(SettingsField.MapStyle, "s:3", false)
        assertEquals(SettingsWrite("s:3", WritePhase.Failed), state[SettingsField.MapStyle])
        state = state.begin(SettingsField.MapStyle, "s:4").complete(SettingsField.MapStyle, "s:4", true)
        assertTrue(state.failures.isEmpty())
    }

    @Test
    fun `delayed observation is not abandonment but newer request or new process is`() {
        assertFalse(isObsoleteWrite("s:2", "s", null))
        assertFalse(isObsoleteWrite("s:2", "s", SettingsWrite("s:1", WritePhase.Failed)))
        assertFalse(isObsoleteWrite("s:2", "s", SettingsWrite("s:2", WritePhase.Saved)))
        assertTrue(isObsoleteWrite("s:2", "s", SettingsWrite("s:3", WritePhase.Pending)))
        assertTrue(isObsoleteWrite("s:2", "new", null))
    }

    @Test
    fun `writer serializes work coalesces same field only and observes failures independently`(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val writer = SettingsWriter(scope)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val writes = mutableListOf<String>()
        try {
            writer.submit(SettingsField.Radius) {
                writes.add("radius-first")
                entered.complete(Unit)
                release.await()
                Result.success(Unit)
            }
            withTimeout(5_000) { entered.await() }
            writer.submit(SettingsField.Radius) { writes.add("radius-obsolete"); Result.success(Unit) }
            val latest = writer.submit(SettingsField.Radius) { writes.add("radius-last"); Result.failure(IllegalStateException("test")) }
            val style = writer.submit(SettingsField.MapStyle) { writes.add("style"); Result.success(Unit) }
            assertEquals(SettingsWrite(latest, WritePhase.Pending), writer.status.value[SettingsField.Radius])
            release.complete(Unit)
            val result = withTimeout(5_000) {
                writer.status.first {
                    it[SettingsField.Radius] == SettingsWrite(latest, WritePhase.Failed) &&
                        it[SettingsField.MapStyle] == SettingsWrite(style, WritePhase.Saved)
                }
            }
            assertEquals(listOf("radius-first", "radius-last", "style"), writes)
            assertEquals(setOf(SettingsField.Radius), result.failures)
        } finally {
            release.complete(Unit)
            scope.cancel()
        }
    }

    @Test
    fun `queued edits of the saved places all run, in order, and one failure is reported`(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val writer = SettingsWriter(scope)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val writes = mutableListOf<String>()
        try {
            writer.submit(SettingsField.Places) {
                entered.complete(Unit)
                release.await()
                Result.success(Unit)
            }
            withTimeout(5_000) { entered.await() }
            writer.submit(SettingsField.Places) { writes.add("save"); Result.failure(IllegalStateException("test")) }
            writer.submit(SettingsField.Places) { writes.add("rename"); Result.success(Unit) }
            val last = writer.submit(SettingsField.Places) { writes.add("clear"); Result.success(Unit) }
            release.complete(Unit)
            withTimeout(5_000) { writer.status.first { it[SettingsField.Places] == SettingsWrite(last, WritePhase.Failed) } }
            assertEquals(listOf("save", "rename", "clear"), writes)
        } finally {
            release.complete(Unit)
            scope.cancel()
        }
    }
}
