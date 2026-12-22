package dev.stuntloc.ui.theme

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Text a person has to read is at least 12sp (DESIGN.md §6.12.1). */
class TextSizeTest {
    @Test
    fun `no text style is smaller than 12sp`() {
        val styles = mapOf(
            "UnitStyle" to UnitStyle,
            "ReadoutStyle" to ReadoutStyle,
            "DisplayStyle" to DisplayStyle,
            "CoordinateStyle" to CoordinateStyle,
            "BigNumberStyle" to BigNumberStyle,
        )
        for ((name, style) in styles) assertTrue(style.fontSize.value >= 12f, "$name is ${style.fontSize}")
    }
}
