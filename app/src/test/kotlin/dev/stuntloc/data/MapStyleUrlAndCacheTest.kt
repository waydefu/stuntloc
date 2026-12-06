package dev.stuntloc.data

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class MapStyleUrlAndCacheTest {

    @BeforeEach
    fun setUp() {
        MapStyleLoader.clearCache()
    }

    @AfterEach
    fun tearDown() {
        MapStyleLoader.clearCache()
    }

    @Test
    fun `validateUrl accepts trimmed https URLs`() {
        val valid = MapStyleLoader.validateUrl("  https://tiles.openfreemap.org/styles/liberty?v=1  ")
        assertEquals(
            MapStyleLoader.UrlValidation.Valid("https://tiles.openfreemap.org/styles/liberty?v=1"),
            valid,
        )
        assertInstanceOf(
            MapStyleLoader.UrlValidation.Valid::class.java,
            MapStyleLoader.validateUrl("HTTPS://example.com:8443/style.json"),
        )
    }

    @Test
    fun `validateUrl rejects cleartext http`() {
        assertEquals(
            MapStyleLoader.UrlValidation.CleartextHttp,
            MapStyleLoader.validateUrl("http://tiles.openfreemap.org/styles/liberty"),
        )
        assertEquals(
            MapStyleLoader.UrlValidation.CleartextHttp,
            MapStyleLoader.validateUrl("  HTTP://example.com/style.json "),
        )
    }

    @Test
    fun `validateUrl rejects malformed or non-https URLs`() {
        val badInputs = listOf(
            "",
            "   ",
            "ftp://example.com/style.json",
            "file:///etc/passwd",
            "https://",
            "https:///path-only",
            "https:opaque",
            "https://example.com:0/style.json",
            "https://example.com:70000/style.json",
            "https://bad host/style.json",
        )
        for (raw in badInputs) {
            assertInstanceOf(
                MapStyleLoader.UrlValidation.InvalidFormat::class.java,
                MapStyleLoader.validateUrl(raw),
                "expected InvalidFormat for: $raw",
            )
        }
    }

    @Test
    fun `sanitizeUrlForLog strips userInfo query and fragment`() {
        val raw = "https://user:secret@tiles.example.com:8443/styles/liberty.json?apiKey=TOPSECRET#section"
        assertEquals(
            "https://tiles.example.com:8443/<redacted>",
            MapStyleLoader.sanitizeUrlForLog(raw),
        )
        assertEquals(
            "https://tiles.openfreemap.org/<redacted>",
            MapStyleLoader.sanitizeUrlForLog("https://tiles.openfreemap.org/styles/liberty"),
        )
        assertEquals(
            "https://tiles.openfreemap.org",
            MapStyleLoader.sanitizeUrlForLog("https://tiles.openfreemap.org"),
        )
        assertEquals(
            "<invalid-url>",
            MapStyleLoader.sanitizeUrlForLog("not a url?secret=123"),
        )
    }

    @Test
    fun `load rejects http and invalid URLs without calling fetcher`() = runBlocking {
        val calls = AtomicInteger(0)
        val httpResult = MapStyleLoader.load(
            url = "http://example.com/style.json",
            fetcher = {
                calls.incrementAndGet()
                "{}"
            },
            rewriter = { it },
        )
        val badResult = MapStyleLoader.load(
            url = "not-a-url",
            fetcher = {
                calls.incrementAndGet()
                "{}"
            },
            rewriter = { it },
        )
        assertTrue(httpResult.isFailure)
        assertTrue(badResult.isFailure)
        assertEquals(0, calls.get())
        assertEquals(0, MapStyleLoader.cacheSize())
    }

    @Test
    fun `load caches rewritten style and evicts least recently used beyond cap`() = runBlocking {
        val fetches = mutableMapOf<String, Int>()
        val fetcher: suspend (String) -> String = { url ->
            fetches[url] = (fetches[url] ?: 0) + 1
            "style:$url"
        }

        val u1 = "https://example.com/1.json"
        val u2 = "https://example.com/2.json"
        val u3 = "https://example.com/3.json"
        val u4 = "https://example.com/4.json"
        val u5 = "https://example.com/5.json"

        assertEquals("rewritten:style:$u1", MapStyleLoader.load(u1, fetcher) { "rewritten:$it" }.getOrThrow())
        assertEquals("rewritten:style:$u2", MapStyleLoader.load(u2, fetcher) { "rewritten:$it" }.getOrThrow())
        assertEquals("rewritten:style:$u3", MapStyleLoader.load(u3, fetcher) { "rewritten:$it" }.getOrThrow())
        assertEquals("rewritten:style:$u4", MapStyleLoader.load(u4, fetcher) { "rewritten:$it" }.getOrThrow())
        assertEquals(MapStyleLoader.MAX_CACHE_ENTRIES, MapStyleLoader.cacheSize())

        // Touch u1 so u2 becomes the least recently used entry.
        assertEquals("rewritten:style:$u1", MapStyleLoader.load(u1, fetcher) { "rewritten:$it" }.getOrThrow())
        assertEquals(1, fetches[u1])

        // Inserting u5 must evict u2, while keeping u1, u3, u4, u5.
        assertEquals("rewritten:style:$u5", MapStyleLoader.load(u5, fetcher) { "rewritten:$it" }.getOrThrow())
        assertEquals(MapStyleLoader.MAX_CACHE_ENTRIES, MapStyleLoader.cacheSize())
        assertEquals(listOf(u3, u4, u1, u5), MapStyleLoader.cachedKeys())

        // u1 is still cached; u2 was evicted and must fetch again.
        MapStyleLoader.load(u1, fetcher) { "rewritten:$it" }.getOrThrow()
        assertEquals(1, fetches[u1])
        MapStyleLoader.load(u2, fetcher) { "rewritten:$it" }.getOrThrow()
        assertEquals(2, fetches[u2])
    }

    @Test
    fun `load returns failure on fetcher error without caching and rethrows cancellation`() = runBlocking {
        val url = "https://example.com/fail.json?apiKey=secret"
        val failed = MapStyleLoader.load(
            url = url,
            fetcher = { throw IOException("network error for $url") },
            rewriter = { it },
        )
        assertTrue(failed.isFailure)
        assertEquals(0, MapStyleLoader.cacheSize())

        var cancelled = false
        try {
            MapStyleLoader.load(
                url = "https://example.com/cancel.json",
                fetcher = { throw CancellationException("aborted") },
                rewriter = { it },
            )
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
    }

    @Test
    fun `load redacts path and query secrets from failure result message`() = runBlocking {
        val secretUrl = "https://example.com/v2/secret-token/style.json?apiKey=topsecret"
        val failed = MapStyleLoader.load(
            url = secretUrl,
            fetcher = { throw IOException("network error for $secretUrl") },
            rewriter = { it },
        )
        assertTrue(failed.isFailure)
        val message = failed.exceptionOrNull()?.message.orEmpty()
        assertFalse(message.contains("secret-token"), "message leaked path token: $message")
        assertFalse(message.contains("topsecret"), "message leaked query secret: $message")
    }

    @Test
    fun `invalidating a style forces a fresh fetch without evicting other entries`() = runBlocking {
        val url = "https://example.com/style.json"
        val other = "https://example.com/other.json"
        var calls = 0
        val fetcher: suspend (String) -> String = { (++calls).toString() }
        assertEquals("1", MapStyleLoader.load(url, fetcher) { it }.getOrThrow())
        assertEquals("2", MapStyleLoader.load(other, fetcher) { it }.getOrThrow())
        MapStyleLoader.invalidateCache(url)
        assertEquals("3", MapStyleLoader.load(url, fetcher) { it }.getOrThrow())
        assertEquals("2", MapStyleLoader.load(other, fetcher) { it }.getOrThrow())
    }

    @Test
    fun `invalidating one URL mid-flight does not block concurrent load of another URL and retains POI layers`() = runBlocking {
        val urlA = "https://example.com/a.json"
        val urlB = "https://example.com/b.json"
        val enteredA = CompletableDeferred<Unit>()
        val enteredB = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val counts = mutableMapOf<String, Int>()

        val jobA = async {
            MapStyleLoader.load(
                url = urlA,
                fetcher = { u ->
                    counts[u] = (counts[u] ?: 0) + 1
                    enteredA.complete(Unit)
                    release.await()
                    "stale-a"
                },
                rewriter = { it },
            )
        }
        val jobB = async {
            MapStyleLoader.load(
                url = urlB,
                fetcher = { u ->
                    counts[u] = (counts[u] ?: 0) + 1
                    enteredB.complete(Unit)
                    release.await()
                    "fresh-b"
                },
                rewriter = { it },
            )
        }

        enteredA.await()
        enteredB.await()
        MapStyleLoader.invalidateCache(urlA)
        release.complete(Unit)

        assertEquals("stale-a", jobA.await().getOrThrow())
        assertEquals("fresh-b", jobB.await().getOrThrow())

        // urlA was invalidated mid-flight so its result must not be cached; urlB must be cached.
        assertFalse(urlA in MapStyleLoader.cachedKeys())
        assertTrue(urlB in MapStyleLoader.cachedKeys())
        assertEquals("fresh-b", MapStyleLoader.load(urlB, { error("urlB should hit cache") }) { it }.getOrThrow())

        // Existing POI layers remain retained while natural_earth and sprite/pattern layers are dropped.
        assertTrue(MapStyleLoader.shouldKeepLayer("poi_r1", "symbol"))
        assertTrue(MapStyleLoader.shouldKeepLayer("poi_r7", "symbol"))
        assertTrue(MapStyleLoader.shouldKeepLayer("poi_r20", "symbol"))
        assertTrue(MapStyleLoader.shouldKeepLayer("poi_transit", "symbol"))
        assertFalse(MapStyleLoader.shouldKeepLayer("natural_earth", "raster"))
        assertFalse(MapStyleLoader.shouldKeepLayer("building-3d", "fill-extrusion"))
    }
}
