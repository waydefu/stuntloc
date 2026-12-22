package dev.stuntloc.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.Scenario
import dev.stuntloc.geo.ScenarioKind
import dev.stuntloc.geo.distanceMetres
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Issue #43: an invalid radius must not push the last saved boundary, and the reason must reach TalkBack. */
@RunWith(AndroidJUnit4::class)
class ScenarioRadiusGateTest {

    @get:Rule
    val compose = createComposeRule()

    private val pushed = mutableListOf<LatLng>()
    private val centres = mutableListOf<LatLng>()

    private lateinit var ui: HomeUi

    private fun setScreen(state: MockState = MockState.Idle) {
        ui = HomeUi(tab = HomeTab.Fence, pin = LatLng(25.1, 121.1).takeIf { state == MockState.Idle })
        compose.setContent {
            Screen(400, 860) {
                HomeScreen(
                    state = state,
                    settings = testSettings().copy(radiusM = 100.0),
                    actions = testActions(startPoint = { point, _ -> pushed += point }, setTarget = { point, _ -> centres += point }),
                    ui = ui,
                    placeSearch = noPlaces,
                    onOpenSettings = {},
                )
            }
        }
    }

    private fun card(kind: String) = compose.onNodeWithTag("scenario_card_$kind").performScrollTo()

    @Test
    fun invalidRadiusDisablesOnlyTheEdgeCards() {
        setScreen()
        card("OutsideEdge").performClick()
        for (text in listOf("", "0", "1", "1000001")) {
            compose.onNodeWithTag("scenario_radius_field").performScrollTo().performTextReplacement(text)
            compose.onNodeWithTag("scenario_radius_field")
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
            for (edge in listOf("InsideEdge", "OutsideEdge")) card(edge).assertIsNotEnabled().performClick()
            // The chosen point is one of them: the key that would push it is off as well.
            compose.onNodeWithTag("home_main_key").assertIsNotEnabled().performClick()
            assertTrue("edge point pushed with radius text '$text': $pushed", pushed.isEmpty())
            card("Centre").assertIsEnabled()
            card("Teleport").assertIsEnabled()
        }

        card("Teleport").performClick()
        compose.onNodeWithTag("home_main_key").assertIsEnabled().performClick()
        assertEquals(1, pushed.size)
    }

    @Test
    fun validRadiusReenablesTheEdgeCardsAndTheStartKeepsTheCentre() {
        setScreen()
        compose.onNodeWithTag("scenario_radius_field").performTextReplacement("0")
        compose.onNodeWithTag("scenario_radius_field").performTextReplacement("2000")
        compose.onNodeWithTag("scenario_radius_field")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        card("InsideEdge").assertIsEnabled().performClick()
        assertTrue("a card alone starts nothing", pushed.isEmpty())
        compose.onNodeWithTag("home_main_key").performClick()
        val centre = LatLng(25.1, 121.1)
        assertEquals(listOf(centre), centres)
        assertEquals(1999.0, distanceMetres(centre, pushed.single()), 0.01)
    }

    @Test
    fun duringARunACardSwitchesAtOnce() {
        setScreen(MockState.Running(testSettings().target, MockSource.Scenario, 5f, true, 1, 0))
        card("Centre").assertIsSelected()
        card("OutsideEdge").performClick()
        // Should that push meet a gate, the tab must show the point that waits.
        assertEquals(HomeTab.Fence to ScenarioKind.OutsideEdge, ui.tab to ui.fence)
        assertEquals(101.0, distanceMetres(testSettings().target, pushed.single()), 0.01)
    }
}
