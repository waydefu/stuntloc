package dev.stuntloc.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

/** Issue #64: an off switch reads as unlit, and both states stand out from the panel (WCAG 1.4.11, 3:1). */
class SwitchContrastTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance() + 0.05, b.luminance() + 0.05).sortedDescending()
        return (hi / lo).toDouble()
    }

    private val fills = listOf(OnDark.fill, OnDarkPanel.fill)

    @Test
    fun `off thumb and outline are at least 3 to 1 on every panel fill`() {
        for (fill in fills) {
            val c = contrast(StuntColors.SwitchOff, fill)
            assertTrue(c >= 3.0, "off on $fill is ${"%.2f".format(c)}:1")
        }
    }

    @Test
    fun `on track is at least 3 to 1 on every panel fill`() {
        for (fill in fills) assertTrue(contrast(StuntColors.Brand, fill) >= 3.0)
    }

    @Test
    fun `off is grey, not a dimmer amber`() {
        val c = StuntColors.SwitchOff
        assertTrue(abs(c.red - c.green) < 0.02f && abs(c.green - c.blue) < 0.02f, "off must carry no hue: $c")
    }

    @Test
    fun `off and on are far apart in lightness, not only in hue`() {
        assertTrue(contrast(StuntColors.Brand, StuntColors.SwitchOff) >= 2.0)
    }
}
