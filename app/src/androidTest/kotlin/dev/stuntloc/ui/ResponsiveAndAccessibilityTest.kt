package dev.stuntloc.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.SevenPoolDrawer
import dev.stuntloc.data.SavedPlaces
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.onboarding.AboutOverlay
import dev.stuntloc.ui.onboarding.UsageNoticeScreen
import dev.stuntloc.ui.theme.StuntLocTheme
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ResponsiveAndAccessibilityTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun homeScreenRemainsUsableAtCompactHeightAndDoubleFontScale() {
        var starts = 0
        var settingsClicks = 0
        compose.setContent {
            Screen(360, 520, 2f) {
                HomeScreen(
                    state = MockState.Idle,
                    settings = testSettings(),
                    actions = testActions(startTarget = { _, _ -> starts++ }),
                    ui = remember { HomeUi() },
                    placeSearch = noPlaces,
                    onOpenSettings = { settingsClicks++ },
                    backgroundRestricted = true,
                    notificationMissing = true,
                )
            }
        }

        // No scrolling for these: what starts and stops, and the way to the settings, never leave the screen.
        compose.onNodeWithTag("home_main_key").assertIsDisplayed().performClick()
        compose.onNodeWithTag("home_settings").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("home_search").assertIsDisplayed()
        for (tab in listOf("tab_route", "tab_fence", "tab_point")) {
            compose.onNodeWithTag(tab).performScrollTo().assertHeightIsAtLeast(48.dp).performClick().assertIsSelected()
        }
        compose.onNodeWithTag("home_point", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        compose.runOnIdle {
            assertEquals(1, starts)
            assertEquals(1, settingsClicks)
        }
    }

    /** The most that can be over the map at once on a small phone: chips, both alerts and the tallest tab. */
    @Test
    fun someMapStaysOnASmallPhoneWithEveryAlertUp() {
        compose.setContent {
            Screen(360, 592) {
                HomeScreen(
                    state = MockState.Idle,
                    settings = testSettings().copy(places = SavedPlaces().withRecent(LatLng(25.0, 121.0), "家")),
                    actions = testActions(),
                    ui = remember { HomeUi(tab = HomeTab.Fence) },
                    placeSearch = noPlaces,
                    onOpenSettings = {},
                    backgroundRestricted = true,
                    notificationMissing = true,
                )
            }
        }
        compose.onNodeWithTag("home_map").assertHeightIsAtLeast(95.dp)
        compose.onNodeWithTag("home_main_key").assertIsDisplayed()
    }

    /** Issue #20: on its side, start / stop used to be below the fold. No performScrollTo here, that is the point. */
    @Test
    fun mainKeyStaysOnScreenOnAPhoneOnItsSide() {
        val state = mutableStateOf<MockState>(MockState.Idle)
        val fontScale = mutableFloatStateOf(1f)
        var starts = 0
        var stops = 0

        compose.setContent {
            Screen(760, 336, fontScale.floatValue) {
                HomeScreen(
                    state = state.value,
                    settings = testSettings(),
                    actions = testActions(startTarget = { _, _ -> starts++ }, stop = { stops++ }),
                    ui = remember { HomeUi() },
                    placeSearch = noPlaces,
                    onOpenSettings = {},
                    backgroundRestricted = true,
                    notificationMissing = true,
                )
            }
        }

        for (tag in listOf("tab_point", "tab_route", "tab_fence", "home_search", "home_settings")) {
            compose.onNodeWithTag(tag).assertIsDisplayed()
        }
        compose.onNodeWithText(context.getString(R.string.band_start)).assertIsDisplayed().performClick()
        compose.runOnIdle {
            state.value = MockState.Starting // stoppable
            fontScale.floatValue = 2f
        }
        compose.onNodeWithText(context.getString(R.string.band_stop)).assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, starts)
            assertEquals(1, stops)
        }
    }

    @Test
    fun aboutOverlayKeepsCloseTargetAndScrollableSevenLinesAtDoubleFontScale() {
        val draw = SevenPoolDrawer(random = Random(7)).draw()
        var dismissed = 0

        compose.setContent {
            val baseDensity = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(baseDensity, fontScale = 2.0f)) {
                StuntLocTheme {
                    Box(Modifier.width(360.dp).height(520.dp)) {
                        AboutOverlay(
                            draw = draw,
                            persistFailed = false,
                            onDismiss = { dismissed++ },
                            onOpenFullNotice = {},
                            onOpenTech = {},
                            onOpenLicense = {},
                        )
                    }
                }
            }
        }

        for (i in 0 until 7) {
            compose.onNodeWithTag("about_line_$i").performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithTag("about_close_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()

        compose.runOnIdle { assertEquals(1, dismissed) }
    }

    @Test
    fun usageNoticeAcceptButtonRemainsReachableAtCompactHeightAndDoubleFontScale() {
        var accepted = 0

        compose.setContent {
            val baseDensity = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(baseDensity, fontScale = 2.0f)) {
                StuntLocTheme {
                    Box(Modifier.width(360.dp).height(520.dp)) {
                        UsageNoticeScreen(
                            onAccept = { accepted++ },
                            onOpenFullNotice = {},
                            onOpenTech = {},
                        )
                    }
                }
            }
        }

        compose.onNodeWithText(CopyCatalog.fixedNotice("N02").text)
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(56.dp)
            .performClick()

        compose.runOnIdle { assertEquals(1, accepted) }
    }
}
