package dev.stuntloc.data

import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class MapStyleDiskCacheTest {

    @TempDir
    lateinit var dir: File

    private val url = "https://example.com/style.json?key=secret"
    private val pending = mutableListOf<suspend () -> Unit>()
    private lateinit var originalLaunch: (suspend () -> Unit) -> Unit
    private var served = "v1"
    private var fetches = 0
    private val fetcher: suspend (String) -> String = { fetches++; served }
    private val rewriter: (String) -> String = { raw ->
        if (raw == "corrupt") throw IllegalStateException("bad json")
        "rewritten:$raw"
    }

    @BeforeEach
    fun setUp() {
        MapStyleLoader.clearCache()
        originalLaunch = MapStyleLoader.launchRefresh
        MapStyleLoader.launchRefresh = { pending += it }
        MapStyleLoader.attachDiskCache(dir)
    }

    @AfterEach
    fun tearDown() {
        MapStyleLoader.launchRefresh = originalLaunch
        MapStyleLoader.detachDiskCache()
        MapStyleLoader.clearCache()
    }

    /** What a new process sees: memory gone, disk kept. */
    private fun relaunch() = MapStyleLoader.clearCache()

    private fun load() = runBlocking { MapStyleLoader.load(url, fetcher, rewriter) }

    private fun runRefreshes() = runBlocking {
        val blocks = pending.toList()
        pending.clear()
        blocks.forEach { it() }
    }

    @Test
    fun `a later launch draws the stored style without waiting for the network`() {
        assertEquals("rewritten:v1", load().getOrThrow())
        assertEquals(1, fetches)
        assertTrue(pending.isEmpty(), "a fresh fetch needs no refresh")

        relaunch()
        served = "v2"
        assertEquals("rewritten:v1", load().getOrThrow(), "the stored style, not the network's")
        assertEquals(1, fetches, "nothing fetched before the map can draw")
        assertEquals(1, pending.size, "a refresh is scheduled for the next launch")

        runRefreshes()
        assertEquals(2, fetches)
        relaunch()
        assertEquals("rewritten:v2", load().getOrThrow(), "the refreshed style is what the next launch draws")
    }

    @Test
    fun `the stored raw style is rewritten on every load, so new colours apply without a refetch`() {
        load().getOrThrow()
        relaunch()
        val newer = runBlocking { MapStyleLoader.load(url, fetcher) { "recoloured:$it" } }.getOrThrow()
        assertEquals("recoloured:v1", newer)
        assertEquals(1, fetches)
    }

    @Test
    fun `a failed refresh keeps the stored style`() {
        load().getOrThrow()
        relaunch()
        val offline: suspend (String) -> String = { throw IOException("offline") }
        assertEquals("rewritten:v1", runBlocking { MapStyleLoader.load(url, offline, rewriter) }.getOrThrow())
        assertEquals(1, pending.size)
        runRefreshes()
        relaunch()
        assertEquals("rewritten:v1", load().getOrThrow())
        assertEquals(1, fetches)
    }

    @Test
    fun `a refresh whose style does not rewrite is not stored`() {
        load().getOrThrow()
        relaunch()
        served = "corrupt"
        load().getOrThrow()
        runRefreshes()
        relaunch()
        assertEquals("rewritten:v1", load().getOrThrow())
    }

    @Test
    fun `a stored style that no longer rewrites is dropped and fetched again`() {
        StyleDiskCache(dir, MapStyleLoader.MAX_CACHE_ENTRIES, 2_000_000).put(url, "corrupt")
        assertEquals("rewritten:v1", load().getOrThrow())
        assertEquals(1, fetches)
        relaunch()
        assertEquals("rewritten:v1", load().getOrThrow())
        assertEquals(1, fetches, "the good style replaced the corrupt one")
    }

    @Test
    fun `retry forgets the stored style too`() {
        load().getOrThrow()
        MapStyleLoader.invalidateCache(url)
        served = "v2"
        assertEquals("rewritten:v2", load().getOrThrow())
        assertEquals(2, fetches)
    }

    @Test
    fun `one refresh at a time per style`() {
        load().getOrThrow()
        relaunch()
        load().getOrThrow()
        MapStyleLoader.expireMemory()
        load().getOrThrow()
        assertEquals(1, pending.size, "the first refresh is still running")
        runRefreshes()
        MapStyleLoader.expireMemory()
        load().getOrThrow()
        assertEquals(1, pending.size, "a new refresh once the last one is done")
    }

    @Test
    fun `flat buildings are drawn past z14 and the 3D layer is still dropped`() {
        assertTrue(MapStyleLoader.drawsPastSourceZoom("fill", "building"))
        assertFalse(MapStyleLoader.drawsPastSourceZoom("fill", "landuse"))
        assertFalse(MapStyleLoader.drawsPastSourceZoom("line", "building"))
        assertFalse(MapStyleLoader.shouldKeepLayer("building-3d", "fill-extrusion"))
        assertTrue(MapStyleLoader.shouldKeepLayer("building", "fill"))
        assertEquals("#2A2113" to "#3F3219", MapStyleLoader.buildingColours)
    }

    @Test
    fun `the disk keeps at most the cap, newest first, and never writes the URL out`() {
        val cache = StyleDiskCache(dir, maxEntries = 2, maxBytes = 100)
        cache.put("https://a.example/s?key=one", "a")
        File(dir.listFiles()!!.single().path).setLastModified(1_000)
        cache.put("https://b.example/s?key=two", "b")
        cache.put("https://c.example/s?key=three", "c")
        assertNull(cache.get("https://a.example/s?key=one"), "the oldest went")
        assertEquals("b", cache.get("https://b.example/s?key=two"))
        assertEquals("c", cache.get("https://c.example/s?key=three"))
        val names = dir.list()!!.toList()
        assertEquals(2, names.size)
        assertFalse(names.any { "key" in it || "example" in it })
    }

    @Test
    fun `an oversize stored file reads as empty`() {
        val cache = StyleDiskCache(dir, maxEntries = 2, maxBytes = 4)
        cache.put(url, "12345")
        assertNull(cache.get(url))
    }
}
