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
}
