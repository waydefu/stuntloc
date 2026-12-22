package dev.stuntloc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stuntloc.copy.SevenPoolDrawer
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.ActiveRunStopBanner
import dev.stuntloc.ui.components.SubpageBottomBar
import dev.stuntloc.ui.onboarding.AboutOverlay
import dev.stuntloc.ui.onboarding.AboutSessionController
import dev.stuntloc.ui.theme.StuntLocTheme
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConsoleNavigationAndStopTest {

    @get:Rule
    val compose = createComposeRule()

    private fun testActions(onStop: () -> Unit = {}) = StuntActions(
        startTarget = {},
        startPoints = { _, _, _, _, _ -> },
        startRoute = {},
        stop = onStop,
        requestPermission = {},
        openLocationSettings = {},
        openDevOptions = {},
        allowBackground = {},
        allowNotifications = {},
        setTarget = { _, _ -> "" },
        setRadius = { "" },
        setMapStyleUrl = { "" },
        setGlowLevel = {},
        setSpeedKmh = {},
        setLoopRoute = {},
        saveAboutCopyBag = {},
    )

    private fun dismissedAboutController(): AboutSessionController {
        val controller = AboutSessionController(SevenPoolDrawer(random = Random(1)))
        controller.onConsoleReady(MockState.Idle, persistedBagRaw = null)
        controller.dismiss()
        return controller
    }

    @Test
    fun homeDisplaysFourTilesAndNavigatesBetweenSubpagesAndHome() {
        val settings = SettingsDefaults.fallback().copy(
            mapStyleUrl = "http://invalid",
            acknowledgedNoticeVersion = SettingsDefaults.CURRENT_NOTICE_VERSION,
            warningRead = true,
        )
        compose.setContent {
            val controller = remember { dismissedAboutController() }
            StuntLocTheme {
                StuntApp(
                    state = MockState.Idle,
                    settings = settings,
                    backgroundRestricted = false,
                    notificationMissing = false,
                    actions = testActions(),
                    aboutController = controller,
                )
            }
        }

        for (tag in listOf("tile_picker", "tile_route", "tile_scenario", "tile_settings")) {
            compose.onNodeWithTag(tag).assertIsDisplayed()
        }
        compose.onNodeWithTag("subpage_home_button").assertDoesNotExist()

        compose.onNodeWithTag("tile_route").performClick()
        compose.onNodeWithTag("subpage_home_button").assertIsDisplayed().performClick()
        compose.onNodeWithTag("tile_route").assertIsDisplayed()
        compose.onNodeWithTag("subpage_home_button").assertDoesNotExist()

        compose.onNodeWithTag("tile_scenario").performClick()
        compose.onNodeWithTag("subpage_home_button").assertIsDisplayed().performClick()
        compose.onNodeWithTag("tile_scenario").assertIsDisplayed()

        compose.onNodeWithTag("tile_settings").performClick()
        compose.onNodeWithTag("subpage_home_button").assertIsDisplayed().performClick()
        compose.onNodeWithTag("tile_settings").assertIsDisplayed()
    }

    @Test
    fun stopButtonsWorkInStartingAndRunningAndDisableInStopping() {
        var stopCount by mutableIntStateOf(0)
        var mockState by mutableStateOf<MockState>(MockState.Starting)
        val runningState = MockState.Running(
            current = LatLng(25.0339, 121.5645),
            source = MockSource.Route,
            accuracyM = 4f,
            verified = true,
            pushCount = 3L,
            startedAtElapsedMs = 1_000L,
            lastPushElapsedMs = 1_000L,
            routeFraction = 0.5f,
        )

        compose.setContent {
            StuntLocTheme {
                Column {
                    ActiveRunStopBanner(state = mockState, onStop = { stopCount++ })
                    SubpageBottomBar(state = mockState, onHome = {}, onStop = { stopCount++ })
                }
            }
        }

        compose.onNodeWithTag("active_run_stop_button").assertIsDisplayed().assertIsEnabled().performClick()
        compose.onNodeWithTag("subpage_stop_button").assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(2, stopCount) }

        compose.runOnIdle { mockState = runningState }
        compose.onNodeWithTag("active_run_stop_button").assertIsDisplayed().assertIsEnabled().performClick()
        compose.onNodeWithTag("subpage_stop_button").assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(4, stopCount) }

        compose.runOnIdle { mockState = MockState.Stopping }
        compose.onNodeWithTag("active_run_stop_button").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithTag("subpage_stop_button").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun routeSubpageStopButtonAlsoWorksWhileRunning() {
        var stopClicks = 0
        var mockState by mutableStateOf<MockState>(MockState.Idle)
        val settings = SettingsDefaults.fallback().copy(
            mapStyleUrl = "http://invalid",
            acknowledgedNoticeVersion = SettingsDefaults.CURRENT_NOTICE_VERSION,
            warningRead = true,
        )
        val runningState = MockState.Running(
            current = LatLng(25.0339, 121.5645),
            source = MockSource.Route,
            accuracyM = 5f,
            verified = true,
            pushCount = 7L,
            startedAtElapsedMs = 1_000L,
            lastPushElapsedMs = 1_000L,
            routeFraction = 0.25f,
        )

        compose.setContent {
            val controller = remember { dismissedAboutController() }
            StuntLocTheme {
                StuntApp(
                    state = mockState,
                    settings = settings,
                    backgroundRestricted = false,
                    notificationMissing = false,
                    actions = testActions(onStop = { stopClicks++ }),
                    aboutController = controller,
                )
            }
        }

        compose.onNodeWithTag("tile_route").performClick()
        compose.onNodeWithTag("subpage_home_button").assertIsDisplayed()

        compose.runOnIdle { mockState = runningState }
        compose.onNodeWithTag("subpage_stop_button").assertIsDisplayed().assertIsEnabled().performClick()
        compose.onNodeWithTag("route_stop_button").assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(2, stopClicks) }

        compose.runOnIdle { mockState = MockState.Stopping }
        compose.onNodeWithTag("subpage_stop_button").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun aboutOverlayBlocksTouchPassThroughToUnderlyingSurface() {
        var behindClicks = 0
        val draw = SevenPoolDrawer(random = Random(3)).draw()

        compose.setContent {
            StuntLocTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().clickable { behindClicks++ })
                    AboutOverlay(
                        draw = draw,
                        persistFailed = false,
                        onDismiss = {},
                        onOpenFullNotice = {},
                        onOpenTech = {},
                        onOpenLicense = {},
                    )
                }
            }
        }

        // Tap the non-interactive upper hero area of AboutOverlay; blockOverlayTouch() must absorb it
        // rather than letting the click fall through to the full-screen clickable surface underneath.
        compose.onNodeWithTag("about_overlay")
            .assertIsDisplayed()
            .performTouchInput { click(Offset(width * 0.5f, height * 0.14f)) }
        compose.runOnIdle { assertEquals(0, behindClicks) }
    }

    @Test
    fun aboutOverlayHidesUnderlyingAccessibilityUntilDismissed() {
        val settings = SettingsDefaults.fallback().copy(
            mapStyleUrl = "http://invalid",
            acknowledgedNoticeVersion = SettingsDefaults.CURRENT_NOTICE_VERSION,
            warningRead = true,
        )
        val hiddenMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility)

        compose.setContent {
            val controller = remember { AboutSessionController(SevenPoolDrawer(random = Random(1))) }
            StuntLocTheme {
                StuntApp(
                    state = MockState.Idle,
                    settings = settings,
                    backgroundRestricted = false,
                    notificationMissing = false,
                    actions = testActions(),
                    aboutController = controller,
                )
            }
        }

        compose.onNodeWithTag("about_overlay").assertIsDisplayed()
        compose.onAllNodes(hiddenMatcher).fetchSemanticsNodes().let { nodes ->
            check(nodes.isNotEmpty()) { "Expected underlying content to have HideFromAccessibility while AboutOverlay is open" }
        }

        // Tapping the non-interactive upper area of AboutOverlay keeps the overlay open and blocks navigation.
        compose.onNodeWithTag("about_overlay").performTouchInput { click(Offset(width * 0.5f, height * 0.14f)) }
        compose.onNodeWithTag("about_overlay").assertIsDisplayed()
        compose.onNodeWithTag("subpage_home_button").assertDoesNotExist()

        compose.onNodeWithTag("about_close_button").performClick()
        compose.onNodeWithTag("about_overlay").assertDoesNotExist()
        compose.onNode(hiddenMatcher).assertDoesNotExist()
        compose.onNodeWithTag("tile_route").assertIsDisplayed().performClick()
        compose.onNodeWithTag("subpage_home_button").assertIsDisplayed()
        compose.onNodeWithText("匯入 GPX").assertIsDisplayed()
    }
}
