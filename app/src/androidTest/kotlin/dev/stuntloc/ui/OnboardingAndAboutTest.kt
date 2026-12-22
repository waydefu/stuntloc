package dev.stuntloc.ui

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.CopyPool
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.copy.SevenLineDraw
import dev.stuntloc.copy.SevenPoolDrawer
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.onboarding.AboutOverlay
import dev.stuntloc.ui.onboarding.AboutSessionController
import dev.stuntloc.ui.onboarding.FullNoticeScreen
import dev.stuntloc.ui.onboarding.LicenseScreen
import dev.stuntloc.ui.onboarding.TechDetailScreen
import dev.stuntloc.ui.onboarding.UsageNoticeScreen
import dev.stuntloc.ui.theme.StuntLocTheme
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingAndAboutTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun usageNoticeShowsUpgradeMigrationAndIoErrorStates() {
        var upgrade by mutableStateOf(true)
        var legacy by mutableStateOf(false)
        var readIoError by mutableStateOf(false)
        var retryClicks = 0
        var fullNoticeClicks = 0
        var techClicks = 0

        compose.setContent {
            StuntLocTheme {
                UsageNoticeScreen(
                    onAccept = {},
                    onOpenFullNotice = { fullNoticeClicks++ },
                    onOpenTech = { techClicks++ },
                    isVersionUpgrade = upgrade,
                    isLegacyMigration = legacy,
                    readIoError = readIoError,
                    onRetryRead = { retryClicks++ },
                )
            }
        }

        val upgradeHint = context.getString(R.string.notice_version_upgrade_hint)
        val legacyHint = context.getString(R.string.notice_legacy_migration_hint)
        val retryLabel = context.getString(R.string.notice_retry_read)
        val acceptLabel = CopyCatalog.fixedNotice("N02").text

        compose.onNodeWithText(upgradeHint).assertIsDisplayed()
        compose.onNodeWithText(CopyCatalog.quip(QuipContext.VERSION_UPDATE).text).assertIsDisplayed()
        compose.onNodeWithText(acceptLabel).assertIsEnabled()

        compose.runOnIdle {
            upgrade = false
            legacy = true
        }
        compose.onNodeWithText(legacyHint).assertIsDisplayed()

        compose.runOnIdle { readIoError = true }
        compose.onNodeWithText(context.getString(R.string.settings_issue_read_io)).assertIsDisplayed()
        compose.onNodeWithText(acceptLabel).assertIsNotEnabled()
        compose.onNodeWithText(retryLabel).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, retryClicks) }

        compose.onNodeWithText(CopyCatalog.fixedNotice("N03").text).performClick()
        compose.onNodeWithText(CopyCatalog.fixedNotice("N04").text).performClick()
        compose.runOnIdle {
            assertEquals(1, fullNoticeClicks)
            assertEquals(1, techClicks)
        }
    }

    @Test
    fun secondaryOverlaysAndLicensesExpandAssetsAndCloseViaBottomButton() {
        var screen by mutableStateOf("full")
        var closeCount = 0
        var licenseOpenCount = 0

        compose.setContent {
            StuntLocTheme {
                when (screen) {
                    "full" -> FullNoticeScreen(onClose = { closeCount++ })
                    "tech" -> TechDetailScreen(
                        onClose = { closeCount++ },
                        onOpenLicense = {
                            licenseOpenCount++
                            screen = "license"
                        },
                    )
                    "license" -> LicenseScreen(onClose = { closeCount++ })
                }
            }
        }

        compose.onNodeWithText("01 工具用途").assertIsDisplayed()
        compose.onNodeWithTag("overlay_bottom_close").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, closeCount)
            screen = "tech"
        }

        compose.onNodeWithText(context.getString(R.string.tech_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.tech_open_license)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, licenseOpenCount) }

        compose.onNodeWithText(context.getString(R.string.license_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.license_apache_show)).performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000L) {
            compose.onAllNodesWithText("Version 2.0, January 2004", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        val fontShowLabel = context.getString(R.string.tech_font_show)
        compose.onAllNodesWithText(fontShowLabel)[0].performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000L) {
            compose.onAllNodesWithText("Copyright 2019 The Oxanium Project Authors", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        compose.onAllNodesWithText(fontShowLabel)[0].performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000L) {
            compose.onAllNodesWithText("Copyright 2020 The JetBrains Mono Project Authors", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithTag("overlay_bottom_close").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(2, closeCount) }
    }

    @Test
    fun aboutOverlayRendersZonesSevenLinesWithoutInternalIdsAcrossSeeds() {
        val draw1 = SevenPoolDrawer(random = Random(1)).draw()
        val draw2 = SevenPoolDrawer(random = Random(2)).draw()

        assertEquals(CopyPool.entries, draw1.lines.map { it.pool })
        assertEquals(CopyPool.entries, draw2.lines.map { it.pool })
        assertTrue(
            "Different seeds should produce different seven-line selections",
            draw1.lines.zip(draw2.lines).count { (a, b) -> a.id != b.id } >= 2,
        )

        var activeDraw by mutableStateOf(draw1)
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        val expectedVersion = "v${pkgInfo.versionName} (${pkgInfo.longVersionCode})"

        compose.setContent {
            StuntLocTheme {
                AboutOverlay(
                    draw = activeDraw,
                    persistFailed = false,
                    onDismiss = {},
                    onOpenFullNotice = {},
                    onOpenTech = {},
                    onOpenLicense = {},
                    state = MockState.Idle,
                )
            }
        }

        compose.onNodeWithTag("about_zone_real").assertExists()
        compose.onNodeWithText(expectedVersion).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.flag_off)).assertIsDisplayed()
        compose.onNodeWithTag("about_zone_humor").assertExists()
        compose.onNodeWithText(CopyCatalog.HUMOR_DISCLAIMER).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("about_draw_lines").assertExists()

        fun assertDrawRenderedAndClean(draw: dev.stuntloc.copy.SevenLineDraw) {
            draw.lines.forEachIndexed { index, entry ->
                compose.onNodeWithTag("about_line_$index")
                    .performScrollTo()
                    .assertIsDisplayed()
                    .assertTextEquals(entry.text)
                compose.onAllNodesWithText(entry.id, substring = true).assertCountEquals(0)
            }
            val forbiddenTokens = CopyCatalog.randomEntries.map { it.id } +
                listOf("L01", "A01", "B01", "C01", "D01", "E01", "F15", "[L", "[A", "[B", "[C", "[D", "[E", "[F")
            val allText = compose.onAllNodes(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().flatMap { node ->
                node.config[SemanticsProperties.Text].map { it.text }
            }
            for (token in forbiddenTokens) {
                assertFalse("Internal token '$token' leaked into UI text", allText.any { it.contains(token) })
            }
        }

        assertDrawRenderedAndClean(draw1)

        compose.runOnIdle { activeDraw = draw2 }
        assertDrawRenderedAndClean(draw2)
    }

    @Test
    fun aboutSessionControllerTriggersOnceOnIdleAndSuppressesWhileRunning() {
        val idleController = AboutSessionController(SevenPoolDrawer(random = Random(11)))
        var recomposeTick by mutableIntStateOf(0)

        compose.setContent {
            val tick = recomposeTick
            val first = idleController.onConsoleReady(MockState.Idle, persistedBagRaw = null)
            if (tick == 0 && first != null) {
                // Initial draw captured; subsequent recompositions must return null.
            }
            StuntLocTheme {
                if (idleController.isVisible) {
                    AboutOverlay(
                        draw = idleController.activeDraw,
                        persistFailed = false,
                        onDismiss = { idleController.dismiss() },
                        onOpenFullNotice = {},
                        onOpenTech = {},
                        onOpenLicense = {},
                        state = MockState.Idle,
                    )
                }
            }
        }

        compose.onNodeWithTag("about_overlay").assertIsDisplayed()
        val firstDraw = idleController.activeDraw
        assertNotNull(firstDraw)

        compose.runOnIdle { recomposeTick++ }
        compose.waitForIdle()
        assertEquals(firstDraw, idleController.activeDraw)

        val runningState = MockState.Running(
            current = LatLng(25.0339, 121.5645),
            source = MockSource.Fixed,
            accuracyM = 5f,
            verified = true,
            pushCount = 1L,
            startedAtElapsedMs = 1_000L,
        )
        val suppressedController = AboutSessionController(SevenPoolDrawer(random = Random(22)))
        assertNull(suppressedController.onConsoleReady(runningState, persistedBagRaw = null))
        assertFalse(suppressedController.isVisible)
        assertNull(suppressedController.activeDraw)
    }
}
