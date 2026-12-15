package dev.stuntloc.data

import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.theme.GlowLevel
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

/** Issue #41: what a push reads is what the user last asked for, not what the store has re-emitted so far. */
class RequestedSettingsTest {
    private val a = LatLng(25.0, 121.0)
    private val b = LatLng(25.1, 121.1)
    private val stored = Settings(
        target = a,
        radiusM = SettingsDefaults.RADIUS_M,
        warningRead = true,
        mapStyleUrl = "https://example.invalid/style.json",
        speedKmh = 5.0,
        loopRoute = false,
        glowLevel = GlowLevel.Standard,
    )

    private fun status(vararg writes: Pair<SettingsField, SettingsWrite>) = SettingsWriteStatus(writes.toMap(), "s")

    @Test
    fun `a pending or saved request counts before the store re-emits it`() {
        val requested = RequestedSettings(
            target = Requested(b, "s:1"),
            speedKmh = Requested(50.0, "s:2"),
            loopRoute = Requested(true, "s:3"),
        )
        val pending = stored.withRequested(
            requested,
            status(
                SettingsField.Target to SettingsWrite("s:1", WritePhase.Pending),
                SettingsField.Speed to SettingsWrite("s:2", WritePhase.Pending),
                SettingsField.Loop to SettingsWrite("s:3", WritePhase.Saved),
            ),
        )
        assertEquals(b, pending.target)
        assertEquals(50.0, pending.speedKmh)
        assertEquals(true, pending.loopRoute)
    }

    @Test
    fun `a failed write falls back to the stored value`() {
        val requested = RequestedSettings(target = Requested(b, "s:1"), speedKmh = Requested(50.0, "s:2"))
        val failed = stored.withRequested(
            requested,
            status(
                SettingsField.Target to SettingsWrite("s:1", WritePhase.Failed),
                SettingsField.Speed to SettingsWrite("s:2", WritePhase.Failed),
            ),
        )
        assertEquals(a, failed.target)
        assertEquals(5.0, failed.speedKmh)
    }

    @Test
    fun `a request whose write is not the field's latest does not count`() {
        val requested = RequestedSettings(target = Requested(b, "s:1"))
        assertEquals(a, stored.withRequested(requested, status(SettingsField.Target to SettingsWrite("s:2", WritePhase.Saved))).target)
        assertEquals(a, stored.withRequested(requested, status()).target)
    }

    @Test
    fun `nothing requested leaves every field as stored`() {
        assertEquals(stored, stored.withRequested(RequestedSettings(), status()))
    }

    @Test
    fun `only a request whose own write failed is retried`() {
        val r = Requested(b, "s:1")
        assertTrue(r.failed(SettingsWrite("s:1", WritePhase.Failed)))
        assertFalse(r.failed(SettingsWrite("s:1", WritePhase.Pending)))
        assertFalse(r.failed(SettingsWrite("s:2", WritePhase.Failed)))
        assertFalse((null as Requested<LatLng>?).failed(SettingsWrite("s:1", WritePhase.Failed)))
    }

    @Test
    fun `a request survives Activity recreation and a malformed bundle is ignored`() {
        val full = RequestedSettings(Requested(b, "s:1"), Requested(50.0, "s:2"), Requested(true, "s:3"))
        assertEquals(full, requestedFromSaved(full.toSaved()))
        assertEquals(RequestedSettings(), requestedFromSaved(RequestedSettings().toSaved()))
        assertEquals(RequestedSettings(), requestedFromSaved(listOf(1, 2)))
        assertEquals(RequestedSettings(), requestedFromSaved(listOf(999.0, 0.0, "s:1", null, null, null, null)))
    }

    @Test
    fun `through the real writer, the new target counts while held and the old one once the write fails`(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val writer = SettingsWriter(scope)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        try {
            val token = writer.submit(SettingsField.Target) {
                entered.complete(Unit)
                release.await()
                Result.failure(IllegalStateException("disk full"))
            }
            val requested = RequestedSettings(target = Requested(b, token))
            withTimeout(5_000) { entered.await() }
            assertEquals(b, stored.withRequested(requested, writer.status.value).target)
            release.complete(Unit)
            val done = withTimeout(5_000) { writer.status.first { it[SettingsField.Target]?.phase == WritePhase.Failed } }
            assertEquals(a, stored.withRequested(requested, done).target)
        } finally {
            release.complete(Unit)
            scope.cancel()
        }
    }
}
