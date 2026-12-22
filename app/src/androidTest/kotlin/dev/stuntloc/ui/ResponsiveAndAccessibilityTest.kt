package dev.stuntloc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.SevenPoolDrawer
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.MenuTile
import dev.stuntloc.ui.components.TileIcon
import dev.stuntloc.ui.onboarding.AboutOverlay
import dev.stuntloc.ui.onboarding.UsageNoticeScreen
import dev.stuntloc.ui.theme.StuntLocTheme
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.platform.app.InstrumentationRegistry

@RunWith(AndroidJUnit4::class)
class ResponsiveAndAccessibilityTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun homeScreenRemainsUsableAtCompactHeightAndDoubleFontScale() {
        var startClicks = 0
        var pickerClicks = 0
        var routeClicks = 0
        var scenarioClicks = 0
        var settingsClicks = 0

        compose.setContent {
            val baseDensity = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(baseDensity, fontScale = 2.0f)) {
                StuntLocTheme {
                    Box(Modifier.width(360.dp).height(520.dp)) {
                        HomeScreen(
                            state = MockState.Idle,
                            target = SettingsDefaults.TARGET,
                            mapState = null,
                            onOpenPicker = {},
                            onStart = { startClicks++ },
                            onStop = {},
                            onRequestPermission = {},
                            onOpenLocationSettings = {},
                            onOpenDevOptions = {},
                            backgroundRestricted = false,
                            onAllowBackground = {},
                            notificationMissing = false,
                            onAllowNotifications = {},
                            keys = listOf(
                                MenuTile(context.getString(R.string.tab_picker), TileIcon.Picker) { pickerClicks++ },
                                MenuTile(context.getString(R.string.tab_route), TileIcon.Route) { routeClicks++ },
                                MenuTile(context.getString(R.string.tab_scenario), TileIcon.Scenario) { scenarioClicks++ },
                                MenuTile(context.getString(R.string.settings), TileIcon.Settings) { settingsClicks++ },
                            ),
                        )
                    }
                }
            }
        }

        compose.onNodeWithText(context.getString(R.string.band_start)).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("tile_picker").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("tile_route").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("tile_scenario").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("tile_settings").performScrollTo().assertIsDisplayed().performClick()

        compose.runOnIdle {
            assertEquals(1, startClicks)
            assertEquals(1, pickerClicks)
            assertEquals(1, routeClicks)
            assertEquals(1, scenarioClicks)
            assertEquals(1, settingsClicks)
        }
    }

    /** Issue #20: on its side, start / stop used to be below the fold. No performScrollTo here, that is the point. */
    @Test
    fun mainKeyAndMenuStayOnScreenOnAPhoneOnItsSide() {
        val state = mutableStateOf<MockState>(MockState.Idle)
        val fontScale = mutableFloatStateOf(1f)
        var starts = 0
        var stops = 0

        compose.setContent {
            // 760 x 336dp whatever the device: the density is chosen so that it fits the width of the test window.
            val widthPx = LocalWindowInfo.current.containerSize.width
            CompositionLocalProvider(LocalDensity provides Density(widthPx / 760f, fontScale.floatValue)) {
                StuntLocTheme {
                    Box(Modifier.width(760.dp).height(336.dp)) {
                        HomeScreen(
                            state = state.value,
                            target = SettingsDefaults.TARGET,
                            mapState = null,
                            onOpenPicker = {},
                            onStart = { starts++ },
                            onStop = { stops++ },
                            onRequestPermission = {},
                            onOpenLocationSettings = {},
                            onOpenDevOptions = {},
                            backgroundRestricted = true,
                            onAllowBackground = {},
                            notificationMissing = true,
                            onAllowNotifications = {},
                            keys = listOf(
                                MenuTile(context.getString(R.string.tab_picker), TileIcon.Picker) {},
                                MenuTile(context.getString(R.string.tab_route), TileIcon.Route) {},
                                MenuTile(context.getString(R.string.tab_scenario), TileIcon.Scenario) {},
                                MenuTile(context.getString(R.string.settings), TileIcon.Settings) {},
                            ),
                        )
                    }
                }
            }
        }

        for (tile in listOf("tile_picker", "tile_route", "tile_scenario", "tile_settings")) {
            compose.onNodeWithTag(tile).assertIsDisplayed()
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
