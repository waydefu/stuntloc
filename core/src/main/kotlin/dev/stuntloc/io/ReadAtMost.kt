package dev.stuntloc.io

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Reads until end of stream or [limit] bytes, whichever comes first. Callers pass their cap + 1 to detect oversize
 * without buffering it all. Not InputStream.readNBytes: that is API 33 and minSdk is 31 (STL-22).
 */
fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val chunk = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val n = read(chunk, 0, minOf(chunk.size, limit - out.size()))
        if (n < 0) break
        out.write(chunk, 0, n)
    }
    return out.toByteArray()
}
