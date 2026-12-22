package dev.stuntloc.ui.components

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Issue #63: the push count gives way before the page title does. */
class StripCountTest {
    @Test
    fun `shown while the title keeps its minimum`() {
        // 328 wide, status 120, count 60, two 8 gaps: 132 left for the title.
        assertTrue(stripShowsCount(width = 328, statusWidth = 120, countWidth = 60, gap = 8, minTitle = 96))
    }

    @Test
    fun `dropped when it would squeeze the title below its minimum`() {
        // Large font: status 180, count 110, 22 left for the title.
        assertFalse(stripShowsCount(width = 328, statusWidth = 180, countWidth = 110, gap = 8, minTitle = 96))
    }

    @Test
    fun `exactly the minimum still fits`() {
        assertTrue(stripShowsCount(width = 296, statusWidth = 100, countWidth = 84, gap = 8, minTitle = 96))
    }

    @Test
    fun `the title's minimum holds the arrow and two characters at every font size`() {
        // 48.2dp at 1x: « and a space (0.69em), two Chinese characters (2em) and 0.08em of tracking after each, at 16sp.
        for (scale in listOf(0.85f, 1f, 1.3f, 1.5f, 1.8f, 2f)) {
            assertTrue(stripTitleMin(scale).value >= 48.2f * scale, "at ${scale}x")
        }
    }

    @Test
    fun `a five-digit count still fits a 360dp strip at 1x`() {
        // 推送中 · 標記正常 with its lamp is 125dp, 已推 12,345 筆 is 99dp.
        assertTrue(stripShowsCount(width = 328, statusWidth = 125, countWidth = 99, gap = 8, minTitle = stripTitleMin(1f).value.toInt()))
    }
}
