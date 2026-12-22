package dev.stuntloc.ui

import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The heads and values under 詳細 on a 360dp phone: whole, on one line, and the isMock token word for word. */
@RunWith(AndroidJUnit4::class)
class HudReadoutTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(fontScale: Float) {
        // Just pushed: an older push is shown as stale, with isMock = ? instead of true.
        val now = SystemClock.elapsedRealtime()
        compose.setContent {
            Screen(360, 640, fontScale) {
                HomeScreen(
                    state = MockState.Running(
                        current = LatLng(25.0, 121.0),
                        source = MockSource.Fixed,
                        accuracyM = 5f,
                        verified = true,
                        pushCount = 4,
                        startedAtElapsedMs = now,
                    ),
                    settings = testSettings(),
                    actions = testActions(),
                    ui = remember { HomeUi() },
                    placeSearch = noPlaces,
                    onOpenSettings = {},
                    animationsActive = false,
                )
            }
        }
        // The flag is never one of the details.
        compose.onNodeWithText("isMock = true", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("home_details").performClick()
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val node = compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
        compose.runOnIdle { node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results) }
        return results.single()
    }

    @Test
    fun headsStayOnOneLineAt1_3xFont() {
        show(1.3f)
        for (head in listOf(R.string.hud_pushes, R.string.hud_accuracy, R.string.hud_uptime)) {
            val label = context.getString(head)
            assertEquals(label, 1, layoutOf(label).lineCount)
        }
        compose.onNodeWithText("isMock = true", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun accuracyIsNotCutAt2xFont() {
        show(2f)
        assertFalse("the accuracy is cut", layoutOf("±5.0 m").isLineEllipsized(0))
    }
}
