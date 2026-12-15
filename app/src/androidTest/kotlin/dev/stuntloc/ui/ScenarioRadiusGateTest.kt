package dev.stuntloc.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.theme.StuntLocTheme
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

    private fun setScreen() {
        compose.setContent {
            StuntLocTheme {
                ScenarioScreen(
                    state = MockState.Idle,
                    settings = SettingsDefaults.fallback().copy(radiusM = 100.0),
                    onRadiusChange = { "token" },
                    onPush = { pushed += it },
                )
            }
        }
    }

    @Test
    fun invalidRadiusDisablesOnlyTheEdgeCards() {
        setScreen()
        for (text in listOf("", "0", "1", "1000001")) {
            compose.onNodeWithTag("scenario_radius_field").performTextReplacement(text)
            compose.onNodeWithTag("scenario_radius_field")
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
            for (edge in listOf("scenario_card_InsideEdge", "scenario_card_OutsideEdge")) {
                compose.onNodeWithTag(edge).performScrollTo().assertIsNotEnabled().performClick()
            }
            assertTrue("edge card pushed with radius text '$text': $pushed", pushed.isEmpty())
            compose.onNodeWithTag("scenario_card_Centre").performScrollTo().assertIsEnabled()
            compose.onNodeWithTag("scenario_card_Teleport").performScrollTo().assertIsEnabled()
        }

        compose.onNodeWithTag("scenario_card_Centre").performScrollTo().performClick()
        compose.onNodeWithTag("scenario_card_Teleport").performScrollTo().performClick()
        assertEquals(2, pushed.size)
    }

    @Test
    fun validRadiusReenablesTheEdgeCards() {
        setScreen()
        compose.onNodeWithTag("scenario_radius_field").performTextReplacement("0")
        compose.onNodeWithTag("scenario_radius_field").performTextReplacement("2000")
        compose.onNodeWithTag("scenario_radius_field")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        compose.onNodeWithTag("scenario_card_InsideEdge").performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, pushed.size)
    }
}
