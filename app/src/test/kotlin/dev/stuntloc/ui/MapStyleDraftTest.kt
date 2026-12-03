package dev.stuntloc.ui

import dev.stuntloc.data.SettingsWrite
import dev.stuntloc.data.WritePhase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MapStyleDraftTest {
    @Test
    fun `submission requires matching durable result and observed value`() {
        val draft = MapStyleDraft("old").submitted("new", "s:2", StyleFeedback.Saved)
        assertEquals(draft, draft.reconcile("old", null, "s"))
        assertEquals(draft, draft.reconcile("old", SettingsWrite("s:1", WritePhase.Failed), "s"))
        assertEquals(draft, draft.reconcile("old", SettingsWrite("s:2", WritePhase.Saved), "s"))
        assertEquals(draft, draft.reconcile("new", SettingsWrite("s:2", WritePhase.Pending), "s"))
        val confirmed = draft.reconcile("new", SettingsWrite("s:2", WritePhase.Saved), "s")
        assertEquals(MapStyleDraft("new", feedback = StyleFeedback.Saved), confirmed)
    }

    @Test
    fun `edit survives stale persistence and old completion`() {
        val draft = MapStyleDraft("old").submitted("a", "s:1", StyleFeedback.Saved).edited("b")
        val after = draft.reconcile("a", SettingsWrite("s:1", WritePhase.Saved), "s")
        assertEquals("b", after.text)
        assertTrue(after.dirty)
        assertNull(after.feedback)
    }

    @Test
    fun `failed or process-restored pending draft is not a saved receipt`() {
        val draft = MapStyleDraft("old").submitted("new", "s:1", StyleFeedback.Reset)
        val failed = draft.reconcile("old", SettingsWrite("s:1", WritePhase.Failed), "s")
        val restarted = draft.reconcile("old", null, "new-session")
        for (result in listOf(failed, restarted)) {
            assertEquals("new", result.text)
            assertTrue(result.dirty)
            assertNull(result.pendingToken)
            assertNull(result.feedback)
        }
    }
}
