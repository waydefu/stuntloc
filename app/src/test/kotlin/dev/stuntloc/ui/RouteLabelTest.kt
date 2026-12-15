package dev.stuntloc.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RouteLabelTest {
    @Test
    fun `file, the row's number and the name, the number alone telling unnamed tracks apart`() {
        assertEquals("a.gpx · 01 · Morning", routeLabel("a.gpx", 1, "Morning"))
        assertEquals("a.gpx · 02", routeLabel("a.gpx", 2, " "))
        assertEquals("a.gpx · 03", routeLabel("a.gpx", 3, null))
        assertEquals("01 · Morning", routeLabel(null, 1, "Morning"))
    }
}
