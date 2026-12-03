package dev.stuntloc.ring

import dev.stuntloc.ring.PushRing.Cell
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PushRingTest {

    private val t0 = 1_800_000_000L // any epoch second

    private fun PushRing.at(s: Long, now: Long) = cellAt(Math.floorMod(s, 60L).toInt(), now)

    @Test
    fun `nothing observed is all unseen`() {
        val ring = PushRing()
        assertEquals(Cell.Unseen, ring.at(t0, t0))
    }

    @Test
    fun `first count seen is a baseline, the next increase lights the cell`() {
        val ring = PushRing()
        ring.observe(t0, 10)
        assertEquals(Cell.Quiet, ring.at(t0, t0))
        ring.observe(t0 + 1, 11)
        assertEquals(Cell.Lit, ring.at(t0 + 1, t0 + 1))
    }

    @Test
    fun `one silent second stays a dim tick`() {
        val ring = PushRing()
        ring.observe(t0, 1)
        ring.observe(t0 + 1, 2)
        ring.observe(t0 + 2, 2) // no push
        ring.observe(t0 + 3, 3)
        ring.observe(t0 + 4, 4)
        assertEquals(Cell.Quiet, ring.at(t0 + 2, t0 + 4))
    }

    @Test
    fun `two silent seconds become a gap, but only once the second one has closed`() {
        val ring = PushRing()
        ring.observe(t0, 1)
        ring.observe(t0 + 1, 2)
        ring.observe(t0 + 2, 2)
        ring.observe(t0 + 3, 2)
        // t0+3 is still open: the pusher may yet deliver in it.
        assertEquals(Cell.Quiet, ring.at(t0 + 2, t0 + 3))
        ring.observe(t0 + 4, 3)
        assertEquals(Cell.Gap, ring.at(t0 + 2, t0 + 4))
        assertEquals(Cell.Gap, ring.at(t0 + 3, t0 + 4))
        assertEquals(Cell.Lit, ring.at(t0 + 4, t0 + 4))
    }

    @Test
    fun `seconds older than a minute fall back to unseen`() {
        val ring = PushRing()
        ring.observe(t0, 1)
        ring.observe(t0 + 1, 2)
        assertEquals(Cell.Lit, ring.at(t0 + 1, t0 + 60))
        assertEquals(Cell.Unseen, ring.at(t0 + 1, t0 + 61))
    }

    @Test
    fun `pushes made while paused do not light the first second after resuming`() {
        val ring = PushRing()
        ring.observe(t0, 1)
        ring.pause()
        ring.observe(t0 + 30, 31)
        assertEquals(Cell.Quiet, ring.at(t0 + 30, t0 + 30))
    }

    @Test
    fun `unwatched neighbours do not make a gap`() {
        val ring = PushRing()
        ring.observe(t0, 1)
        ring.observe(t0 + 1, 2)
        ring.observe(t0 + 2, 2) // silent, but t0+3 was never watched
        ring.pause()
        ring.observe(t0 + 5, 9)
        assertEquals(Cell.Quiet, ring.at(t0 + 2, t0 + 5))
    }

    @Test
    fun `the baseline second is not evidence of silence`() {
        val ring = PushRing()
        ring.observe(t0, 5) // baseline: a push earlier in this second would have been missed
        ring.observe(t0 + 1, 5)
        ring.observe(t0 + 2, 6)
        assertEquals(Cell.Quiet, ring.at(t0 + 1, t0 + 2))
    }
}
