package dev.stuntloc.ui

import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.theme.StuntLocTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Issue #38: with no base map, Home still reads out the point, then the latest pushed point, beside retry and stop. */
@RunWith(AndroidJUnit4::class)
class HomeMapFailedTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val target = LatLng(25.083595, 121.545711)
    private val pushed = LatLng(25.101573, 121.545711)

    private fun hasCoords(point: LatLng) = hasContentDescription("${point.formatLat()}, ${point.formatLon()}")

    @Test
    fun coordinatesStayReadableAndRetryAndStopWorkWithoutTheMap() {
        var state: MockState by mutableStateOf(MockState.Idle)
        var retries = 0
        var stops = 0
        compose.setContent {
            StuntLocTheme {
                Box(Modifier.width(400.dp).height(860.dp)) {
                    HomeScreen(
                        state = state,
                        settings = testSettings().copy(target = target),
                        actions = testActions(stop = { stops++ }),
                        ui = remember { HomeUi() },
                        placeSearch = noPlaces,
                        onOpenSettings = {},
                        styleError = "HTTP 404",
                        onRetryStyle = { retries++ },
                        backgroundRestricted = true,
                        notificationMissing = true,
                    )
                }
            }
        }

        compose.onNodeWithTag("home_point", useUnmergedTree = true).assertIsDisplayed().assertTextEquals(target.format())
        compose.onNodeWithText(context.getString(R.string.picker_map_retry)).assertIsDisplayed().performClick()

        val now = SystemClock.elapsedRealtime()
        state = MockState.Running(
            current = pushed,
            source = MockSource.Route,
            accuracyM = 5f,
            verified = true,
            pushCount = 3,
            startedAtElapsedMs = now,
            lastPushElapsedMs = now,
            routeFraction = 0.2f,
        )
        compose.onNode(hasCoords(pushed), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.band_latest), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.picker_map_retry)).assertIsDisplayed().performClick()
        compose.onNodeWithTag("home_main_key").assertIsDisplayed().performClick()

        compose.runOnIdle {
            assertEquals(2, retries)
            assertEquals(1, stops)
        }
    }

    @Test
    fun aGeofenceCentreIsReadableWithoutTheMap() {
        compose.setContent {
            Screen(400, 860) {
                HomeScreen(
                    state = MockState.Idle,
                    settings = testSettings().copy(target = target),
                    actions = testActions(),
                    ui = remember { HomeUi(tab = HomeTab.Fence) },
                    placeSearch = noPlaces,
                    onOpenSettings = {},
                    styleError = "HTTP 404",
                )
            }
        }
        compose.onNodeWithTag("home_point").assertIsDisplayed().assertTextContains(target.format(), substring = true)
    }
}
