package dev.stuntloc.ui

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.ActiveRoute
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.route.GpxPoint
import dev.stuntloc.route.GpxTrack
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Issue #42: while route A plays, Home names A with A's own speed and loop; the draft B is what the next start plays. */
@RunWith(AndroidJUnit4::class)
class RoutePlayingVsDraftTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun clearDraft() {
        RouteDraftStore.set(RouteDraftState())
    }

    @Test
    fun playingRouteIsLabelledApartFromTheDraft() {
        val b = GpxTrack("B track", listOf(GpxPoint(LatLng(25.0, 121.0)), GpxPoint(LatLng(25.001, 121.0))))
        RouteDraftStore.set(RouteDraftState(listOf(TrackSummary(b, 111.0)), selectedIndex = 0, loadedFileName = "b.gpx"))
        val a = ActiveRoute(listOf(LatLng(24.0, 120.0), LatLng(24.01, 120.0)), "a.gpx · A track", 20 / 3.6, false)
        val running = MockState.Running(
            current = LatLng(24.0, 120.0),
            source = MockSource.Route,
            accuracyM = 5f,
            verified = true,
            pushCount = 4,
            startedAtElapsedMs = 0,
            routeFraction = 0.25f,
        )
        val settings = testSettings().copy(speedKmh = 100.0, loopRoute = true)
        var state: MockState by mutableStateOf(running)
        var started: Triple<Double, Boolean, String?>? = null
        var stops = 0
        compose.setContent {
            Screen(400, 860) {
                HomeScreen(
                    state = state,
                    settings = settings,
                    actions = testActions(startRoute = { started = Triple(it.speedMps, it.loop, it.label) }, stop = { stops++ }),
                    ui = remember { HomeUi(tab = HomeTab.Route) },
                    placeSearch = noPlaces,
                    onOpenSettings = {},
                    activeRoute = a,
                )
            }
        }

        compose.onNodeWithTag("route_now_playing_label", useUnmergedTree = true).assertTextEquals("a.gpx · A track")
        compose.onNodeWithTag("route_progress").assertTextContains("25%", substring = true)
        compose.onNodeWithTag("home_details").performClick()
        compose.onNodeWithTag("route_now_playing_rate", useUnmergedTree = true)
            .assertTextEquals("20 km/h · " + context.getString(R.string.route_loop_off))
        compose.onNodeWithText("b.gpx").assertDoesNotExist()
        compose.onNodeWithTag("home_main_key").performClick()

        compose.runOnIdle { state = MockState.Idle }
        compose.onNodeWithTag("route_file", useUnmergedTree = true).assertTextEquals("b.gpx")
        compose.onNodeWithTag("home_main_key").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(1, stops)
            assertEquals(Triple(100.0 / 3.6, true, "b.gpx · 01 · B track"), started)
        }
    }

    /** The service hands back its own copy of the points: an equal list, but not the same one. */
    @Test
    fun theLineStaysWhenTheRunReplacesTheChosenRouteWithItsCopy() {
        val chosen = listOf(LatLng(24.0, 120.0), LatLng(24.01, 120.0))
        var points by mutableStateOf(chosen, referentialEqualityPolicy())
        var shape: RouteShape? = null
        var gone = false
        compose.setContent {
            shape = rememberRouteShape(points)
            if (shape == null && points !== chosen) gone = true
        }
        compose.waitUntil(timeoutMillis = 10_000) { shape?.points === chosen }
        val copy = chosen.toList()
        compose.runOnIdle { points = copy }
        compose.waitUntil(timeoutMillis = 10_000) { shape?.points === copy }
        assertFalse(gone)
    }
}
