package dev.stuntloc.ui

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HomeMapTapTest {

    @Test
    fun `a tap on the free map opens the picker, edges included`() {
        assertTrue(inFreeMap(y = 400.dp, height = 869.dp, top = 120.dp, bottom = 300.dp))
        assertTrue(inFreeMap(y = 120.dp, height = 869.dp, top = 120.dp, bottom = 300.dp))
        assertTrue(inFreeMap(y = 569.dp, height = 869.dp, top = 120.dp, bottom = 300.dp))
    }

    @Test
    fun `a tap under the HUD or the arc does not`() {
        assertFalse(inFreeMap(y = 60.dp, height = 869.dp, top = 120.dp, bottom = 300.dp))
        assertFalse(inFreeMap(y = 700.dp, height = 869.dp, top = 120.dp, bottom = 300.dp))
    }

    @Test
    fun `nothing counts before the map is measured`() {
        assertFalse(inFreeMap(y = 0.dp, height = 0.dp, top = 0.dp, bottom = 0.dp))
    }
}
