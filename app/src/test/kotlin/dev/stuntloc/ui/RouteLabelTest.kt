package dev.stuntloc.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RouteLabelTest {
    @Test
    fun `file and track, either alone, or nothing`() {
        assertEquals("a.gpx · Morning", routeLabel("a.gpx", "Morning"))
        assertEquals("a.gpx", routeLabel("a.gpx", " "))
        assertEquals("Morning", routeLabel(null, "Morning"))
        assertNull(routeLabel("", null))
    }
}
