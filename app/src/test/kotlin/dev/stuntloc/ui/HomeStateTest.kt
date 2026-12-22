package dev.stuntloc.ui

import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.route.GpxPoint
import dev.stuntloc.route.GpxTrack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** What Home starts, and what it takes for a point. */
class HomeStateTest {
    private val settings: Settings = SettingsDefaults.fallback().copy(speedKmh = 36.0, loopRoute = true)
    private val point = LatLng(24.1477, 120.6736)
    private val written = mutableListOf<Pair<LatLng, String>>()
    private val setTarget = { at: LatLng, name: String -> written += at to name; "token" }

    @Test
    fun `a chosen point waits for the start, and the stored target needs no pin`() {
        val ui = HomeUi()
        assertEquals(settings.target, ui.point(settings))
        ui.place(point, "咖啡店", MockState.Idle, settings, setTarget)
        assertEquals(point, ui.point(settings))
        assertEquals("咖啡店", ui.pinName)
        ui.place(settings.target, "", MockState.Idle, settings, setTarget)
        assertNull(ui.pin)
        assertEquals("", ui.pinName)
        assertTrue(written.isEmpty())
    }

    @Test
    fun `a point chosen while a push waits at a gate is the target at once`() {
        val ui = HomeUi()
        ui.place(point, "咖啡店", MockState.NeedDevOptionsSelection, settings, setTarget)
        assertEquals(listOf(point to "咖啡店"), written)
        assertNull(ui.pin)
    }

    @Test
    fun `only a run hides what chooses the next one`() {
        assertTrue(MockState.Starting.isRun())
        assertTrue(MockState.Stopping.isRun())
        assertTrue(MockState.Running(point, MockSource.Fixed, 5f, true, 1, 0).isRun())
        assertFalse(MockState.Idle.isRun())
        assertFalse(MockState.NeedDevOptionsSelection.isRun())
        assertFalse(MockState.Failed("x", needsCleanup = true).isRun())
    }

    private val track = GpxTrack("Morning", listOf(GpxPoint(point), GpxPoint(LatLng(24.15, 120.68))))
    private val draft = RouteDraftState(listOf(TrackSummary(track, 1000.0, recordedMs = 200_000)), selectedIndex = 0, loadedFileName = "a.gpx")

    @Test
    fun `the start plays the chosen track with the settings, or at its own pace`() {
        assertEquals(RouteStart(track, 10.0, true, "a.gpx · 01 · Morning", recordedPace = false), routeStartOf(draft, settings))
        val own = routeStartOf(draft.copy(recordedPace = true), settings)!!
        assertTrue(own.recordedPace)
        assertEquals(5.0, own.speedMps, 1e-9)
        // Asked for on another track: this one has no usable times.
        val untimed = draft.copy(tracks = listOf(TrackSummary(track, 1000.0)), recordedPace = true)
        assertEquals(10.0 to false, routeStartOf(untimed, settings)!!.let { it.speedMps to it.recordedPace })
    }

    @Test
    fun `without a track that can play there is nothing to start`() {
        assertNull(routeStartOf(RouteDraftState(), settings))
        assertNull(routeStartOf(draft.copy(importing = true), settings))
        assertNull(routeStartOf(draft.copy(tracks = listOf(TrackSummary(GpxTrack("empty", emptyList()), 0.0))), settings))
        val long = GpxTrack("long", List(200_001) { GpxPoint(point) })
        assertNull(routeStartOf(draft.copy(tracks = listOf(TrackSummary(long, 0.0))), settings))
    }

    @Test
    fun `the time left is the rest of the way at the run's speed`() {
        assertEquals(75.0, secondsLeft(1000.0, 0.25f, 10.0)!!, 1e-9)
        assertEquals(0.0, secondsLeft(1000.0, 1f, 10.0)!!, 1e-9)
        assertNull(secondsLeft(1000.0, 0.25f, 0.0))
    }

    @Test
    fun `pasted coordinates are read as they come`() {
        for (text in listOf("24.1477,120.6736", " 24.1477， 120.6736 ", "(24.1477, 120.6736)", "（24.1477，120.6736）")) {
            assertEquals(point, coordinatesIn(text), text)
            assertTrue(looksLikeCoordinates(text), text)
        }
        assertNull(coordinatesIn("125.0, 121.5"))
        assertTrue(looksLikeCoordinates("125.0, 121.5"))
        for (name in listOf("台北車站", "松高路 11", "101", "")) assertFalse(looksLikeCoordinates(name), name)
    }
}
