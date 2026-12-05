package dev.stuntloc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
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

    @Test
    fun developerSwitchOnlyShowsReadbackWhenEnabled() {
        val verified = mutableStateOf(false)
        compose.setContent {
            StuntLocTheme {
                Column {
                    DeveloperLocationDiagnostics(verified.value)
                }
            }
        }
        val readbackSwitch = compose.onNodeWithText("顯示 isMock 回讀")
        val unavailable = compose.onNodeWithText("目前沒有通過驗證的 GPS 回讀。")
        val lastVerified = compose.onNodeWithText("上次通過驗證的 GPS 回讀：isMock = true")

        readbackSwitch.assertDoesNotExist()
        compose.onNodeWithText("開發人員").performClick()
        readbackSwitch.assertIsDisplayed()
        unavailable.assertDoesNotExist()

        readbackSwitch.performClick()
        unavailable.assertIsDisplayed()
        compose.runOnIdle { verified.value = true }
        unavailable.assertDoesNotExist()
        lastVerified.assertIsDisplayed()

        readbackSwitch.performClick()
        lastVerified.assertDoesNotExist()
        compose.onNodeWithText("收起開發人員選項").performClick()
        readbackSwitch.assertDoesNotExist()
    }
}
