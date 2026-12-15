package dev.stuntloc.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Issue #39: a status's words stay readable even when its lamp is the dim stopped grey. */
class StatusTextContrastTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance() + 0.05, b.luminance() + 0.05).sortedDescending()
        return (hi / lo).toDouble()
    }

    @Test
    fun `every status's text is at least 4_5 to 1 on the HUD and the background`() {
        for (status in StuntStatus.entries) {
            for (bg in listOf(StuntColors.Surface, StuntColors.Background)) {
                val c = contrast(statusTextColor(status), bg)
                assertTrue(c >= 4.5, "$status on $bg is ${"%.2f".format(c)}:1")
            }
        }
    }

    @Test
    fun `the idle lamp may stay dim, its words may not`() {
        assertTrue(contrast(statusColor(StuntStatus.Idle), StuntColors.Surface) < 4.5, "the lamp is meant to look off")
        assertNotEquals(statusColor(StuntStatus.Idle), statusTextColor(StuntStatus.Idle))
    }
}
