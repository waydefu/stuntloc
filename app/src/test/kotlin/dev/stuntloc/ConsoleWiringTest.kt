package dev.stuntloc

import dev.stuntloc.data.Requested
import dev.stuntloc.data.RequestedSettings
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.data.SettingsField
import dev.stuntloc.data.SettingsWrite
import dev.stuntloc.data.SettingsWriteStatus
import dev.stuntloc.data.WritePhase
import dev.stuntloc.data.retryable
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.ui.routePlayback
import dev.stuntloc.ui.theme.GlowLevel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

/** Issue #53: what the console's actions actually push, and when a retry has something to resubmit. */
class ConsoleWiringTest {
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
    fun `start pushes the requested target while its write is pending, the stored one once it failed`() {
        val requested = RequestedSettings(target = Requested(b, "s:1"))
        val pending = consoleSettings(stored, requested, status(SettingsField.Target to SettingsWrite("s:1", WritePhase.Pending)))!!
        assertEquals(listOf(b), startTargetRequest(pending).points)
        val failed = consoleSettings(stored, requested, status(SettingsField.Target to SettingsWrite("s:1", WritePhase.Failed)))!!
        assertEquals(PushRequest(listOf(a), MockSource.Fixed, followsTarget = true), startTargetRequest(failed))
        assertNull(consoleSettings(null, requested, status()))
    }

    @Test
    fun `a route starts with the requested speed and loop`() {
        val requested = RequestedSettings(speedKmh = Requested(36.0, "s:2"), loopRoute = Requested(true, "s:3"))
        val s = consoleSettings(
            stored,
            requested,
            status(
                SettingsField.Speed to SettingsWrite("s:2", WritePhase.Pending),
                SettingsField.Loop to SettingsWrite("s:3", WritePhase.Saved),
            ),
        )!!
        assertEquals(10.0 to true, routePlayback(s))
    }

    @Test
    fun `only failures this activity asked for are retryable`() {
        val failedTarget = status(SettingsField.Target to SettingsWrite("s:1", WritePhase.Failed))
        // Recreated without saved state: the process-wide status still shows the failure, nothing to resubmit.
        assertEquals(emptySet<SettingsField>(), RequestedSettings().retryable(failedTarget))
        assertEquals(setOf(SettingsField.Target), RequestedSettings(target = Requested(b, "s:1")).retryable(failedTarget))
        // A newer write replaced the failed request: not this request's failure.
        assertEquals(emptySet<SettingsField>(), RequestedSettings(target = Requested(b, "s:0")).retryable(failedTarget))
        val both = status(
            SettingsField.Speed to SettingsWrite("s:2", WritePhase.Failed),
            SettingsField.Loop to SettingsWrite("s:3", WritePhase.Pending),
        )
        val r = RequestedSettings(speedKmh = Requested(36.0, "s:2"), loopRoute = Requested(true, "s:3"))
        assertEquals(setOf(SettingsField.Speed), r.retryable(both))
    }

    @Test
    fun `a target push waiting at a gate takes the target the console shows when it resumes`() {
        val requested = RequestedSettings(target = Requested(b, "s:1"))
        val waiting = startTargetRequest(consoleSettings(stored, requested, status(SettingsField.Target to SettingsWrite("s:1", WritePhase.Pending)))!!)
        assertEquals(listOf(b), waiting.points)
        // B failed while it waited: the notice says A, and A is pushed.
        val failed = consoleSettings(stored, requested, status(SettingsField.Target to SettingsWrite("s:1", WritePhase.Failed)))
        assertEquals(listOf(a), waiting.resolvedAgainst(failed).points)
        // Then 重試儲存 saved B (a new token): B is shown, and B is pushed (PR #71 review).
        val retried = RequestedSettings(target = Requested(b, "s:4"))
        val saved = consoleSettings(stored, retried, status(SettingsField.Target to SettingsWrite("s:4", WritePhase.Saved)))
        assertEquals(listOf(b), waiting.resolvedAgainst(saved).points)
        assertEquals(waiting, waiting.resolvedAgainst(null))
    }

    @Test
    fun `other pushes resume as asked`() {
        val failed = consoleSettings(stored, RequestedSettings(), status())
        for (req in listOf(
            PushRequest(listOf(b, a), MockSource.Route, 2.0, true, "x"),
            PushRequest(listOf(b), MockSource.Scenario),
            PushRequest(listOf(b), MockSource.Fixed),
        )) {
            assertSame(req, req.resolvedAgainst(failed))
        }
    }
}
