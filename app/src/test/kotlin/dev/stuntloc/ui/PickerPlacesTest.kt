package dev.stuntloc.ui

import androidx.compose.runtime.saveable.SaverScope
import dev.stuntloc.geo.LatLng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PickerPlacesTest {
    private val target = LatLng(25.0339, 121.5645)
    private val picked = LatLng(25.0477505, 121.5170005)

    @Test
    fun `a camera still on the picked point or the target means exactly that point`() {
        // Just under the tie: shown alone, the noisy centre would read one digit lower than the point.
        val noisy = LatLng(picked.lat - 1e-9, picked.lon + 1e-9)
        assertNotEquals(picked.format(), noisy.format())
        assertEquals(picked, pointUnderCrosshair(noisy, picked, target))
        assertEquals(target, pointUnderCrosshair(LatLng(target.lat + 1e-9, target.lon), null, target))
    }

    @Test
    fun `a moved camera means its own centre`() {
        val moved = LatLng(picked.lat + 0.000002, picked.lon)
        assertEquals(moved, pointUnderCrosshair(moved, picked, target))
    }

    @Test
    fun `without a map only a point picked on this visit counts`() {
        assertEquals(picked, pointUnderCrosshair(null, picked, target))
        assertNull(pointUnderCrosshair(null, null, target))
    }

    @Test
    fun `the open name form survives recreation`() {
        val scope = SaverScope { true }
        val draft = PlaceDraft(target, "公司")
        with(PlaceDraftSaver) {
            assertEquals(draft, restore(scope.save(draft)!!))
            assertNull(scope.save(null)) // closed: nothing is stored, so none comes back
        }
    }
}
