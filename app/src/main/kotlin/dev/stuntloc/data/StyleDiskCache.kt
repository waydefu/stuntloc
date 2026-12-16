package dev.stuntloc.data

import java.io.File
import java.security.MessageDigest

/**
 * The fetched style JSON, as the server sent it, kept on disk across launches (issue #19): a cold start draws the map
 * from it at once instead of waiting for the network. The raw text is kept, not the rewritten one, so a new app
 * version's colours apply on the next launch without a refetch. Every call swallows I/O errors: a cache that cannot
 * be read or written just behaves as empty.
 */
internal class StyleDiskCache(
    private val dir: File,
    private val maxEntries: Int,
    private val maxBytes: Int,
) {

    fun get(url: String): String? = runCatching {
        val file = fileFor(url)
        if (!file.isFile || file.length() > maxBytes) return null
        file.setLastModified(System.currentTimeMillis()) // least recently used goes first in prune()
        file.readText(Charsets.UTF_8)
    }.getOrNull()

    fun put(url: String, raw: String) {
        runCatching {
            dir.mkdirs()
            val tmp = File.createTempFile("style", ".tmp", dir)
            tmp.writeText(raw, Charsets.UTF_8)
            // rename(2) replaces the old file in one step, so a reader never sees half a file.
            if (!tmp.renameTo(fileFor(url))) tmp.delete()
            prune()
        }
    }

    fun remove(url: String) {
        runCatching { fileFor(url).delete() }
    }

    private fun prune() {
        val files = dir.listFiles() ?: return
        files.filter { it.name.endsWith(".tmp") && System.currentTimeMillis() - it.lastModified() > STALE_TMP_MS }
            .forEach { it.delete() }
        files.filter { it.name.endsWith(".json") }
            .sortedByDescending { it.lastModified() }
            .drop(maxEntries)
            .forEach { it.delete() }
    }

    /** A hash, so the URL (which may carry a key in its query) is not written out as a file name. */
    private fun fileFor(url: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        return File(dir, digest.joinToString("") { "%02x".format(it) } + ".json")
    }

    private companion object {
        const val STALE_TMP_MS = 60_000L
    }
}
