package dev.stuntloc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.data.Place
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.theme.GlowLevel
import dev.stuntloc.ui.theme.StuntLocTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Issue #40: with a search whose answer the test releases, an answer for words no longer in the box never shows. */
@RunWith(AndroidJUnit4::class)
class PickerStaleResultsTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val answers = mutableMapOf<String, CompletableDeferred<List<Place>>>()
    private val search = PlaceSearch(available = true) { q -> answers.getOrPut(q) { CompletableDeferred() }.await() }
    private val targets = mutableListOf<LatLng>()

    private fun show() {
        val settings = Settings(
            target = SettingsDefaults.TARGET,
            radiusM = SettingsDefaults.RADIUS_M,
            warningRead = true,
            mapStyleUrl = "https://example.invalid/style.json",
            speedKmh = SettingsDefaults.SPEED_KMH,
            loopRoute = false,
            glowLevel = GlowLevel.Standard,
        )
        compose.setContent {
            StuntLocTheme {
                Box(Modifier.width(400.dp).height(860.dp)) {
                    PickerScreen(settings, mapState = null, placeSearch = search, onSetTarget = { point, _ -> targets += point; "t" })
                }
            }
        }
    }

    private fun type(text: String) = compose.onNode(hasSetTextAction()).performTextReplacement(text)

    private fun send() = compose.onNodeWithText(context.getString(R.string.picker_search)).performClick()

    @Test
    fun answerForEditedWordsIsNotShown() {
        show()
        type("台北")
        send()
        type("高雄")
        compose.runOnIdle { answers.getValue("台北").complete(listOf(Place("台北車站", "", LatLng(25.0478, 121.517)))) }
        compose.waitForIdle()
        compose.onNodeWithText("台北車站").assertDoesNotExist()
        compose.runOnIdle { assertTrue(targets.isEmpty()) }
    }

    @Test
    fun oldListGoesWhenTheWordsChange() {
        show()
        type("台北")
        send()
        compose.runOnIdle { answers.getValue("台北").complete(listOf(Place("台北車站", "", LatLng(25.0478, 121.517)))) }
        compose.onNodeWithText("台北車站").assertExists()
        type("高雄")
        compose.onNodeWithText("台北車站").assertDoesNotExist()
        compose.runOnIdle { assertTrue(targets.isEmpty()) }
    }
}
