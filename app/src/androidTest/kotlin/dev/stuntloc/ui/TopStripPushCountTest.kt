package dev.stuntloc.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.TopStrip
import dev.stuntloc.ui.theme.StuntLocTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Issue #63: the strip's push count says what it is, and gives way to the page name at large font sizes. */
@RunWith(AndroidJUnit4::class)
class TopStripPushCountTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val running = MockState.Running(
        current = LatLng(25.0, 121.0),
        source = MockSource.Fixed,
        accuracyM = 5f,
        verified = true,
        pushCount = 4,
        startedAtElapsedMs = 0,
    )

    private fun show(fontScale: Float) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                StuntLocTheme {
                    Box(Modifier.width(360.dp)) {
                        TopStrip("情境", running, onHome = {}, animationsActive = false)
                    }
                }
            }
        }
    }

    @Test
    fun countIsLabelledAndRead() {
        show(1f)
        val label = context.getString(R.string.strip_push_count, "4")
        compose.onNodeWithTag("strip_push_count", useUnmergedTree = true).assertIsDisplayed().assertTextEquals(label)
        compose.onNode(hasContentDescription(label, substring = true)).assertExists()
    }

    @Test
    fun countGivesWayAt2xFontButIsStillRead() {
        show(2f)
        // Measured but not placed: still in the semantics tree, just not displayed (PR #67 review).
        compose.onNodeWithTag("strip_push_count", useUnmergedTree = true).assertIsNotDisplayed()
        compose.onNode(hasContentDescription(context.getString(R.string.strip_push_count, "4"), substring = true)).assertExists()
    }
}
