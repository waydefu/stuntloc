package dev.stuntloc.route

import dev.stuntloc.io.readAtMost
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BoundedReadTest {

    @Test
    fun `STL-22 empty stream returns empty byte array`() {
        val bytes = ByteArray(0).inputStream().readAtMost(16)
        assertEquals(0, bytes.size)
    }

    @Test
    fun `STL-22 stream at exact cap returns all bytes`() {
        val payload = ByteArray(64 * 1024 + 17) { index -> (index % 251).toByte() }
        val bytes = payload.inputStream().readAtMost(payload.size)
        assertArrayEquals(payload, bytes)
    }

    @Test
    fun `STL-22 stream exceeding cap stops at cap plus one so caller rejects oversize`() {
        val cap = 32
        val payload = ByteArray(cap + 50) { 0x5A.toByte() }
        val stream = payload.inputStream()

        val bytes = stream.readAtMost(cap + 1)

        assertEquals(cap + 1, bytes.size)
        assertTrue(bytes.size > cap)
        assertEquals(49, stream.available())
    }
}
