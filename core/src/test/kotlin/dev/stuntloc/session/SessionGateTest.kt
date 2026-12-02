package dev.stuntloc.session

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SessionGateTest {

    @Test
    fun `the newest session publishes`() {
        val gate = SessionGate()
        val s = gate.begin()
        var ran = 0
        assertTrue(gate.ifCurrent(s) { ran++ })
        assertEquals(1, ran)
    }

    @Test
    fun `a superseded session publishes nothing`() {
        val gate = SessionGate()
        val old = gate.begin()
        val new = gate.begin()
        var ran = 0
        assertFalse(gate.ifCurrent(old) { ran++ })
        assertTrue(gate.ifCurrent(new) { ran++ })
        assertEquals(1, ran)
    }

    @Test
    fun `nothing publishes after stop, not even the newest session`() {
        val gate = SessionGate()
        val s = gate.begin()
        gate.stop()
        var ran = 0
        assertFalse(gate.ifCurrent(s) { ran++ })
        assertFalse(gate.ifCurrent(gate.begin()) { ran++ })
        assertEquals(0, ran)
    }
}
