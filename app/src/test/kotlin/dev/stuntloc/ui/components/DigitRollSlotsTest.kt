package dev.stuntloc.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DigitRollSlotsTest {

    @Test
    fun `integer digit growth preserves decimal point and fractional slot keys`() {
        val before = digitRollSlots("9.999999").associateBy { it.slotKey }
        val after = digitRollSlots("10.000000").associateBy { it.slotKey }

        // Decimal point stays at slotKey 6 in both strings.
        assertEquals('.', before.getValue(6).char)
        assertEquals('.', after.getValue(6).char)
        assertFalse(before.getValue(6).isNumeric)
        assertFalse(after.getValue(6).isNumeric)

        // All 6 fractional slots stay at slotKeys 0..5.
        for (k in 0..5) {
            assertTrue(before.getValue(k).isNumeric)
            assertTrue(after.getValue(k).isNumeric)
        }
        // New tens digit gets slotKey 8 on the left without shifting ones/decimal/fraction.
        assertEquals('1', after.getValue(8).char)
        assertEquals('0', after.getValue(7).char)
        assertEquals('9', before.getValue(7).char)
    }

    @Test
    fun `sign flips preserve numeric and decimal slot alignment`() {
        val positive = digitRollSlots("0.100000").associateBy { it.slotKey }
        val negative = digitRollSlots("-0.100000").associateBy { it.slotKey }

        for (k in 0..7) {
            assertEquals(positive.getValue(k), negative.getValue(k))
        }
        assertEquals('-', negative.getValue(8).char)
        assertFalse(negative.getValue(8).isNumeric)

        val neg180 = digitRollSlots("-180.000000").associateBy { it.slotKey }
        val pos180 = digitRollSlots("180.000000").associateBy { it.slotKey }
        for (k in 0..9) {
            assertEquals(neg180.getValue(k), pos180.getValue(k))
        }
        assertEquals('-', neg180.getValue(10).char)
        assertFalse(neg180.getValue(10).isNumeric)
    }

    @Test
    fun `comma separator growth keeps rightmost digits aligned`() {
        val small = digitRollSlots("999").associateBy { it.slotKey }
        val large = digitRollSlots("1,000").associateBy { it.slotKey }

        assertEquals(3, small.size)
        assertEquals(',', large.getValue(3).char)
        assertFalse(large.getValue(3).isNumeric)
        assertEquals('1', large.getValue(4).char)
        assertTrue(large.getValue(4).isNumeric)
        assertEquals('0', large.getValue(0).char)
        assertEquals('0', large.getValue(1).char)
        assertEquals('0', large.getValue(2).char)
    }

    @Test
    fun `empty string returns empty slot list`() {
        assertTrue(digitRollSlots("").isEmpty())
    }
}
