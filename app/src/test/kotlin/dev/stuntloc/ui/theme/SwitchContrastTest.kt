package dev.stuntloc.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.stuntloc.ui.components.switchOffColours
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

/**
 * Issue #64: an off switch reads as unlit, and both states stand out from the panel (WCAG 1.4.11, 3:1). Checked on
 * the colours inkSwitchColors() actually uses (switchOffColours), so switching the off parts back to the amber
 * TextSecondary fails here (PR #65 review).
 */
class SwitchContrastTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance() + 0.05, b.luminance() + 0.05).sortedDescending()
        return (hi / lo).toDouble()
    }

    private fun Color.isGrey() = abs(red - green) < 0.02f && abs(green - blue) < 0.02f

    private val inks = listOf(OnDark, OnDarkPanel)

    @Test
    fun `off thumb and outline are at least 3 to 1 on the track and the panel`() {
        for (ink in inks) {
            val off = switchOffColours(ink)
            for (part in listOf(off.thumb, off.border)) {
                for (behind in listOf(off.track, ink.fill)) {
                    val c = contrast(part, behind)
                    assertTrue(c >= 3.0, "$part on $behind is ${"%.2f".format(c)}:1")
                }
            }
        }
    }

    @Test
    fun `on track is at least 3 to 1 on every panel fill`() {
        for (ink in inks) assertTrue(contrast(StuntColors.Brand, ink.fill) >= 3.0)
    }

    @Test
    fun `off thumb and outline are grey, not a dimmer amber`() {
        for (ink in inks) {
            val off = switchOffColours(ink)
            assertTrue(off.thumb.isGrey() && off.border.isGrey(), "off must carry no hue: $off")
        }
        // The colour it used before: the check above is what tells the two apart.
        assertTrue(!StuntColors.TextSecondary.isGrey())
    }
}
