package dev.stuntloc.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The outline of a control stands out from the panel it sits on and from the page around it (WCAG 1.4.11, 3:1), and
 * small text from what is behind it (1.4.3, 4.5:1). Only the line's own colour is counted, never its glow, so the
 * result is the same with the glow set to 低.
 */
class ControlContrastTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance() + 0.05, b.luminance() + 0.05).sortedDescending()
        return (hi / lo).toDouble()
    }

    private val fills = listOf(StuntColors.Background, StuntColors.Surface, StuntColors.Row)

    private fun assertAtLeast(min: Double, colours: Map<String, Color>) {
        for ((name, colour) in colours) {
            for (fill in fills) {
                val c = contrast(colour, fill)
                assertTrue(c >= min, "$name on $fill is ${"%.2f".format(c)}:1")
            }
        }
    }

    @Test
    fun `every control outline is at least 3 to 1 on every fill`() {
        assertAtLeast(
            3.0,
            mapOf(
                "ControlLine (segments, rows, cards)" to StuntColors.ControlLine,
                "Brand (buttons, focused field)" to StuntColors.Brand,
                "TextSecondary (unfocused field)" to StuntColors.TextSecondary,
                "Idle (disabled button)" to StuntColors.Idle,
                "Failed (stop, field with an error)" to StuntColors.Failed,
            ),
        )
    }

    @Test
    fun `a tappable outline is brighter than a decorative line and dimmer than a lit one`() {
        for (fill in fills) {
            assertTrue(contrast(StuntColors.ControlLine, fill) > contrast(StuntColors.NeonDim, fill))
            assertTrue(contrast(StuntColors.ControlLine, fill) < contrast(StuntColors.Brand, fill))
        }
    }

    @Test
    fun `primary and secondary text are at least 4_5 to 1 on every fill`() {
        assertAtLeast(4.5, mapOf("TextPrimary" to StuntColors.TextPrimary, "TextSecondary" to StuntColors.TextSecondary))
    }
}
