package dev.stuntloc.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.theme.StuntLocTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConsoleSmokeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun narrowButtonKeepsLabelAndAction() {
        var clicked = 0
        compose.setContent {
            StuntLocTheme {
                Box(Modifier.width(110.dp)) {
                    EfButton(label = "關閉", onClick = { clicked++ })
                }
            }
        }
        compose.onNodeWithText("關閉").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, clicked) }
    }
}
