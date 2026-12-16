package dev.stuntloc.ui

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PickerMapHeightTest {
    @Test
    fun `a short page above and below keeps the old 45 percent height`() {
        assertEquals(320.dp, pickerMapHeight(800.dp, 200.dp))
        assertEquals(270.dp, pickerMapHeight(600.dp, 100.dp))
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
}
