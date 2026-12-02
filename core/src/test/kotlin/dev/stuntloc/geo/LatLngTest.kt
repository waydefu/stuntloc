package dev.stuntloc.geo

import java.util.Locale
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class LatLngTest {

    @Test
    fun `accepts both ends of the longitude range`() {
        LatLng(0.0, 180.0)
        LatLng(0.0, -180.0)
    }

    @Test
    fun `accepts the poles`() {
        LatLng(90.0, 0.0)
        LatLng(-90.0, 0.0)
    }

    @Test
    fun `rejects out of range latitude`() {
        assertThrows(IllegalArgumentException::class.java) { LatLng(90.1, 0.0) }
        assertThrows(IllegalArgumentException::class.java) { LatLng(-90.1, 0.0) }
    }

    @Test
    fun `rejects out of range longitude`() {
        assertThrows(IllegalArgumentException::class.java) { LatLng(0.0, 180.1) }
        assertThrows(IllegalArgumentException::class.java) { LatLng(0.0, -180.1) }
    }

    @Test
    fun `rejects NaN and infinity`() {
        assertThrows(IllegalArgumentException::class.java) { LatLng(Double.NaN, 0.0) }
        assertThrows(IllegalArgumentException::class.java) { LatLng(0.0, Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) {
            LatLng(Double.POSITIVE_INFINITY, 0.0)
        }
    }

    @Test
    fun `parses the forms a user actually pastes`() {
        val expected = LatLng(25.033, 121.5654)
        for (text in listOf(
            "25.033, 121.5654",
            "25.033,121.5654",
            "25.033 121.5654",
            "  25.033 ,  121.5654  ",
            "25.033; 121.5654",
        )) {
            assertEquals(expected, LatLng.parse(text), "failed on: $text")
        }
    }

    @Test
    fun `parses negative coordinates`() {
        assertEquals(LatLng(-33.8688, -151.2093), LatLng.parse("-33.8688, -151.2093"))
    }

    @Test
    fun `parse returns null instead of throwing on bad input`() {
        for (text in listOf(
            "", "   ", "abc", "25.033", "25.033, 121.5654, 100",
            "91.0, 0.0", "0.0, 181.0", "lat 25 lon 121", "25.033,",
        )) {
            assertNull(LatLng.parse(text), "should have failed on: $text")
        }
    }

    @Test
    fun `format round trips through parse`() {
        val p = LatLng(25.033, 121.5654)
        assertEquals(p, LatLng.parse(p.format()))
    }

    @Test
    fun `format pads to six decimals`() {
        assertEquals("25.033000, 121.565400", LatLng(25.033, 121.5654).format())
    }

    @Test
    fun `format uses a dot in a comma-decimal locale`() {
        // German formats 25.033 as "25,033". If format() followed the device locale, the output would be
        // "25,033000, 121,565400", which parse() splits on the commas and rejects — and which no other tool
        // would read either. This is the test the original implementation would have failed.
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val point = LatLng(25.033, 121.5654)
            assertEquals("25.033000, 121.565400", point.format())
            assertEquals("25.033000", point.formatLat())
            assertEquals("121.565400", point.formatLon())
            assertEquals(point, LatLng.parse(point.format()))
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `formatLat and formatLon split the pair`() {
        val point = LatLng(-33.8688, -151.2093)
        assertEquals("${point.formatLat()}, ${point.formatLon()}", point.format())
    }
}
