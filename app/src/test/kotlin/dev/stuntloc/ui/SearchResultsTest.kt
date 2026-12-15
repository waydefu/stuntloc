package dev.stuntloc.ui

import dev.stuntloc.data.Place
import dev.stuntloc.geo.LatLng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Issue #40: a result row is pickable only while it answers the latest search and the words still in the box. */
class SearchResultsTest {
    private val taipei = listOf(Place("台北車站", "", LatLng(25.0478, 121.517)))
    private val kaohsiung = listOf(Place("高雄車站", "", LatLng(22.6394, 120.3025)))

    @Test
    fun `the latest search's answer is shown and pickable`() {
        val r = SearchResults()
        val t = r.begin("台北")
        assertTrue(r.deliver(t, taipei))
        assertSame(taipei[0], r.take(taipei[0]))
        assertTrue(r.places.isEmpty(), "picking closes the list")
    }

    @Test
    fun `editing the words drops the shown results`() {
        val r = SearchResults()
        r.deliver(r.begin("台北"), taipei)
        assertTrue(r.edited("高雄"))
        assertTrue(r.places.isEmpty())
        assertNull(r.take(taipei[0]), "a row still on screen for a frame cannot be picked")
    }

    @Test
    fun `A then B typed but not sent - A's late answer shows nothing`() {
        val r = SearchResults()
        val a = r.begin("台北")
        assertTrue(r.edited("高雄"))
        assertFalse(r.deliver(a, taipei))
        assertTrue(r.places.isEmpty())
        assertNull(r.take(taipei[0]))
    }

    @Test
    fun `A then B sent - A arriving late loses, B wins`() {
        val r = SearchResults()
        val a = r.begin("台北")
        val b = r.begin("高雄")
        assertFalse(r.deliver(a, taipei))
        assertTrue(r.places.isEmpty())
        assertTrue(r.deliver(b, kaohsiung))
        assertEquals(kaohsiung, r.places)
        assertNull(r.take(taipei[0]))
    }

    @Test
    fun `A then B then cancel - neither answer shows`() {
        val r = SearchResults()
        val a = r.begin("台北")
        val b = r.begin("高雄")
        r.drop()
        assertFalse(r.deliver(a, taipei))
        assertFalse(r.deliver(b, kaohsiung))
        assertTrue(r.places.isEmpty())
    }

    @Test
    fun `starting a search clears the old list at once`() {
        val r = SearchResults()
        r.deliver(r.begin("台北"), taipei)
        r.begin("高雄")
        assertTrue(r.places.isEmpty())
        assertNull(r.take(taipei[0]))
    }

    @Test
    fun `spaces around the same words are not an edit`() {
        val r = SearchResults()
        r.deliver(r.begin(" 台北"), taipei)
        assertFalse(r.edited("台北 "))
        assertEquals(taipei, r.places)
    }

    @Test
    fun `typing with nothing searched does nothing`() {
        assertFalse(SearchResults().edited("台"))
    }
}
