package dev.stuntloc.ui

import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.data.Place
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.SavedPlaces
import dev.stuntloc.geo.LatLng
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Issue #40: with a search whose answer the test releases, an answer for words no longer in the box never shows. */
@RunWith(AndroidJUnit4::class)
class SearchStaleResultsTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val answers = mutableMapOf<String, CompletableDeferred<List<Place>>>()
    private val search = PlaceSearch(available = true) { q -> answers.getOrPut(q) { CompletableDeferred() }.await() }
    private val targets = mutableListOf<LatLng>()

    private fun show() {
        compose.setContent {
            Screen(400, 860) {
                SearchPage(SavedPlaces(), search, testActions(), placesWriteFailed = false, onPick = { point, _ -> targets += point }, onClose = {})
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
