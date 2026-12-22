package dev.stuntloc.ui

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PickerMapHeightTest {
    @Test
    fun `the map takes all the height that the rows above and below leave`() {
        assertEquals(564.dp, pickerMapHeight(800.dp, 200.dp))
        assertEquals(384.dp, pickerMapHeight(620.dp, 200.dp))
    }

    @Test
    fun `open results shrink the map so the rows under it stay on screen`() {
        // 735dp page, 330dp search panel with one result, 90dp of rows under the map: 735 - 420 - 36 = 279dp.
        assertEquals(279.dp, pickerMapHeight(735.dp, 420.dp))
    }

    @Test
    fun `the map never goes under 180dp, the page scrolls instead`() {
        assertEquals(180.dp, pickerMapHeight(735.dp, 700.dp))
        assertEquals(180.dp, pickerMapHeight(300.dp, 0.dp))
    }

    @Test
    fun `before the panels are measured the map takes its usual height`() {
        assertEquals(320.dp, pickerMapHeight(735.dp, 0.dp))
    }

    @Test
    fun `the search panel stands beside the map only on a short wide page`() {
        assertTrue(pickerSplits(850.dp, 210.dp)) // a phone on its side, between the page's bars
        assertFalse(pickerSplits(393.dp, 640.dp))
        assertFalse(pickerSplits(393.dp, 300.dp)) // split screen, upright: too narrow for two columns
        assertFalse(pickerSplits(900.dp, 1000.dp))
    }
}
