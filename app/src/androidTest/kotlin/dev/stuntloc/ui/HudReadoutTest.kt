package dev.stuntloc.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.theme.StuntLocTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The HUD's heads and values on a 360dp phone: whole, on one line, and the isMock token word for word. */
@RunWith(AndroidJUnit4::class)
class HudReadoutTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(fontScale: Float) {
        // Just pushed: an older push is shown as stale, with isMock = ? instead of true.
        val now = SystemClock.elapsedRealtime()
        compose.setContent {
            // 360dp whatever the device: the density is chosen so that it fits the width of the test window.
            val widthPx = LocalWindowInfo.current.containerSize.width
            CompositionLocalProvider(LocalDensity provides Density(widthPx / 360f, fontScale)) {
                StuntLocTheme {
                    Box(Modifier.width(360.dp).height(640.dp)) {
                        HomeScreen(
                            state = MockState.Running(
                                current = LatLng(25.0, 121.0),
                                source = MockSource.Fixed,
                                accuracyM = 5f,
                                verified = true,
                                pushCount = 4,
                                startedAtElapsedMs = now,
                            ),
                            target = LatLng(25.0, 121.0),
                            mapState = null,
                            onOpenPicker = {},
                            onStart = {},
                            onStop = {},
                            onRequestPermission = {},
                            onOpenLocationSettings = {},
                            onOpenDevOptions = {},
                            backgroundRestricted = false,
                            onAllowBackground = {},
                            notificationMissing = false,
                            onAllowNotifications = {},
                            keys = emptyList(),
                            animationsActive = false,
                        )
                    }
                }
            }
        }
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
        for (head in listOf(R.string.hud_source, R.string.hud_pushes, R.string.hud_accuracy, R.string.hud_uptime)) {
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
