package dev.stuntloc.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HomeMapTapTest {

    private val upright = DpSize(393.dp, 869.dp)
    private val underArc = PaddingValues(top = 120.dp, bottom = 300.dp)

    private fun free(x: Int, y: Int, size: DpSize = upright, covered: PaddingValues = underArc) =
        inFreeMap(DpOffset(x.dp, y.dp), size, covered)

    @Test
    fun `a tap on the free map opens the picker, edges included`() {
        assertTrue(free(196, 400))
        assertTrue(free(0, 120))
        assertTrue(free(393, 569))
    }

    @Test
    fun `a tap under the HUD or the arc does not`() {
        assertFalse(free(196, 60))
        assertFalse(free(196, 700))
    }

    @Test
    fun `a tap under the keys beside the map does not`() {
        val onItsSide = DpSize(850.dp, 336.dp)
        val besideKeys = PaddingValues.Absolute(top = 110.dp, right = 208.dp)
        assertTrue(free(600, 200, onItsSide, besideKeys))
        assertFalse(free(700, 200, onItsSide, besideKeys))
        assertFalse(free(300, 60, onItsSide, besideKeys))
    }

    @Test
    fun `nothing counts before the map is measured`() {
        assertFalse(free(0, 0, DpSize.Zero, PaddingValues()))
    }

    @Test
    fun `the keys stand beside the map on a phone on its side, whatever the font size`() {
        assertEquals(HomeLayout.Side, homeLayout(850.dp, 336.dp, 1f))
        assertEquals(HomeLayout.Side, homeLayout(640.dp, 312.dp, 2f))
        assertEquals(HomeLayout.Side, homeLayout(560.dp, 599.dp, 1f))
    }

    @Test
    fun `an upright phone keeps the arc, and stacks only when it does not fit`() {
        assertEquals(HomeLayout.Arc, homeLayout(393.dp, 780.dp, 1f))
        assertEquals(HomeLayout.Arc, homeLayout(900.dp, 1200.dp, 1.3f))
        assertEquals(HomeLayout.Stacked, homeLayout(393.dp, 780.dp, 1.5f))
        assertEquals(HomeLayout.Stacked, homeLayout(340.dp, 780.dp, 1f))
        assertEquals(HomeLayout.Stacked, homeLayout(393.dp, 500.dp, 1f)) // split screen, upright
    }
}
