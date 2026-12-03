package dev.stuntloc.ui.theme

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MotionTest {

    @Test
    fun `isReducedMotionScale recognizes zero negative and non-finite scales`() {
        assertTrue(isReducedMotionScale(0f))
        assertTrue(isReducedMotionScale(-1f))
        assertTrue(isReducedMotionScale(Float.NaN))
        assertTrue(isReducedMotionScale(Float.POSITIVE_INFINITY))

        assertFalse(isReducedMotionScale(0.5f))
        assertFalse(isReducedMotionScale(1f))
        assertFalse(isReducedMotionScale(2f))
    }
}
