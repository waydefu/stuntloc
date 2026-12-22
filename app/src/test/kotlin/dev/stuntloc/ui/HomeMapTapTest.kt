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
    private val underSheet = PaddingValues(top = 120.dp, bottom = 300.dp)

    private fun free(x: Int, y: Int, size: DpSize = upright, covered: PaddingValues = underSheet) =
        inFreeMap(DpOffset(x.dp, y.dp), size, covered)

    @Test
    fun `a tap on the free map counts, edges included`() {
        assertTrue(free(196, 400))
        assertTrue(free(0, 120))
        assertTrue(free(393, 569))
    }

    @Test
    fun `a tap under the search box or the sheet does not`() {
        assertFalse(free(196, 60))
        assertFalse(free(196, 700))
    }

    @Test
    fun `a tap under the sheet beside the map does not`() {
        val onItsSide = DpSize(850.dp, 336.dp)
        val besideSheet = PaddingValues.Absolute(top = 110.dp, right = 208.dp)
        assertTrue(free(600, 200, onItsSide, besideSheet))
        assertFalse(free(700, 200, onItsSide, besideSheet))
        assertFalse(free(300, 60, onItsSide, besideSheet))
    }

    @Test
    fun `nothing counts before the map is measured`() {
        assertFalse(free(0, 0, DpSize.Zero, PaddingValues()))
    }

    @Test
    fun `the sheet stands beside the map on a phone on its side only`() {
        assertTrue(homeBeside(850.dp, 336.dp))
        assertTrue(homeBeside(560.dp, 599.dp))
        assertFalse(homeBeside(393.dp, 780.dp))
        assertFalse(homeBeside(393.dp, 500.dp)) // split screen, upright
        assertFalse(homeBeside(900.dp, 1200.dp))
    }

    @Test
    fun `the sheet leaves some map, and always keeps room for its key`() {
        assertEquals(468f, sheetMaxHeight(height = 780.dp, left = 668.dp).value, 0.01f)
        // Two alerts are up: they cost the sheet height, not the map.
        assertEquals(246f, sheetMaxHeight(height = 592.dp, left = 342.dp).value, 0.01f)
        assertEquals(170f, sheetMaxHeight(height = 520.dp, left = 240.dp).value, 0.01f)
        assertEquals(120f, sheetMaxHeight(height = 360.dp, left = 120.dp).value, 0.01f)
    }
}
