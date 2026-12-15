package dev.stuntloc.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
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

/** Issue #38: with no base map, Home still reads out the target, then the latest pushed point, beside retry and stop. */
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
                        target = target,
                        mapState = null,
                        onOpenPicker = {},
                        onStart = {},
                        onStop = { stops++ },
                        onRequestPermission = {},
                        onOpenLocationSettings = {},
                        onOpenDevOptions = {},
                        backgroundRestricted = true,
                        onAllowBackground = {},
                        notificationMissing = true,
                        onAllowNotifications = {},
                        keys = emptyList(),
                        styleError = "HTTP 404",
                        onRetryStyle = { retries++ },
                    )
                }
            }
        }

        compose.onNodeWithTag("home_coord_tag", useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasCoords(target), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.band_target), useUnmergedTree = true).assertIsDisplayed()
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
}
