package dev.stuntloc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.ActiveRoute
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.route.GpxPoint
import dev.stuntloc.route.GpxTrack
import dev.stuntloc.ui.theme.GlowLevel
import dev.stuntloc.ui.theme.StuntLocTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Issue #42: while route A plays, the page names A with A's own speed and loop; the draft B is only "next". */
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
        val settings = Settings(
            target = SettingsDefaults.TARGET,
            radiusM = SettingsDefaults.RADIUS_M,
            warningRead = true,
            mapStyleUrl = "https://example.invalid/style.json",
            speedKmh = 100.0,
            loopRoute = true,
            glowLevel = GlowLevel.Standard,
        )
        var started: Triple<Double, Boolean, String?>? = null
        var stops = 0
        compose.setContent {
            StuntLocTheme {
                Box(Modifier.width(400.dp).height(860.dp)) {
                    RouteScreen(
                        state = running,
                        settings = settings,
                        onSpeedChange = {},
                        onLoopChange = {},
                        onStart = { _, speedMps, loop, label -> started = Triple(speedMps, loop, label) },
                        onStop = { stops++ },
                        activeRoute = a,
                    )
                }
            }
        }

        compose.onNodeWithTag("route_now_playing_label", useUnmergedTree = true).assertTextEquals("a.gpx · A track")
        compose.onNodeWithTag("route_now_playing_rate", useUnmergedTree = true)
            .assertTextEquals("20 km/h · " + context.getString(R.string.route_loop_off))
        compose.onNodeWithText(context.getString(R.string.route_playback_next_title)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.route_loaded_file, "b.gpx")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("route_stop_button").performScrollTo().performClick()
        compose.onNodeWithTag("route_start_button").performScrollTo().assertIsDisplayed().performClick()

        compose.runOnIdle {
            assertEquals(1, stops)
            assertEquals(Triple(100.0 / 3.6, true, "b.gpx · 01 · B track"), started)
        }
        compose.onNodeWithText(context.getString(R.string.route_replace_start), useUnmergedTree = true).assertExists()
    }
}
