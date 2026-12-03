package dev.stuntloc.data

import dev.stuntloc.geo.LatLng
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaceSearchTest {

    @Test
    fun `blank query returns Empty without invoking lookup`() = runBlocking {
        val calls = AtomicInteger(0)
        val search = PlaceSearch(available = true) {
            calls.incrementAndGet()
            emptyList()
        }
        assertEquals(SearchOutcome.Empty, search.search("   "))
        assertEquals(0, calls.get())
    }

    @Test
    fun `unavailable geocoder returns Error`() = runBlocking {
        val search = PlaceSearch(available = false) { emptyList() }
        val outcome = search.search("Taipei 101")
        assertInstanceOf(SearchOutcome.Error::class.java, outcome)
    }

    @Test
    fun `search returns Found and Empty for non-empty and empty lookups`() = runBlocking {
        val expected = listOf(Place("Taipei 101", "Xinyi District", LatLng(25.0339, 121.5645)))
        var seenQuery: String? = null
        val foundSearch = PlaceSearch { q ->
            seenQuery = q
            expected
        }
        assertEquals(SearchOutcome.Found(expected), foundSearch.search("  台北101  "))
        assertEquals("台北101", seenQuery)

        val emptySearch = PlaceSearch { emptyList() }
        assertEquals(SearchOutcome.Empty, emptySearch.search("nowhere"))
    }

    @Test
    fun `lookup exception returns Error`() = runBlocking {
        val search = PlaceSearch { throw IOException("backend down") }
        val outcome = search.search("台北101")
        val error = assertInstanceOf(SearchOutcome.Error::class.java, outcome)
        assertTrue(error.cause is IOException)
    }

    @Test
    fun `slow lookup returns TimedOut`() = runBlocking {
        val search = PlaceSearch {
            delay(500)
            emptyList()
        }
        val outcome = search.search("台北101", timeoutMs = 25L)
        assertEquals(SearchOutcome.TimedOut, outcome)
    }

    @Test
    fun `external cancellation rethrows CancellationException instead of TimedOut or Error`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val search = PlaceSearch {
            started.complete(Unit)
            delay(5_000)
            emptyList()
        }
        var caughtCancellation = false
        var returnedOutcome: SearchOutcome? = null
        val job = launch {
            try {
                returnedOutcome = search.search("台北101", timeoutMs = 10_000L)
            } catch (e: CancellationException) {
                caughtCancellation = true
                throw e
            }
        }
        started.await()
        job.cancel()
        job.join()

        assertTrue(caughtCancellation)
        assertNull(returnedOutcome)
    }

    @Test
    fun `runBlockingCancellable times out promptly and does not block external cancel`() = runBlocking {
        val timeoutLatch = CountDownLatch(1)
        val cancelLatch = CountDownLatch(1)
        val executor = Executors.newCachedThreadPool()
        try {
            val timedOutSearch = PlaceSearch {
                runBlockingCancellable(executor) {
                    timeoutLatch.await()
                    emptyList()
                }
            }
            val timeoutElapsed = measureTimeMillis {
                assertEquals(SearchOutcome.TimedOut, timedOutSearch.search("台北101", timeoutMs = 40L))
            }
            assertTrue(timeoutElapsed < 1_000L, "timed out in $timeoutElapsed ms")
            timeoutLatch.countDown()

            val started = CompletableDeferred<Unit>()
            val cancelSearch = PlaceSearch {
                runBlockingCancellable(executor) {
                    started.complete(Unit)
                    cancelLatch.await()
                    emptyList()
                }
            }
            var caughtCancellation = false
            val job = launch {
                try {
                    cancelSearch.search("台北101", timeoutMs = 10_000L)
                } catch (e: CancellationException) {
                    caughtCancellation = true
                    throw e
                }
            }
            started.await()
            val cancelElapsed = measureTimeMillis {
                job.cancel()
                job.join()
            }
            assertTrue(caughtCancellation)
            assertTrue(cancelElapsed < 1_000L, "cancelled in $cancelElapsed ms")
        } finally {
            timeoutLatch.countDown()
            cancelLatch.countDown()
            executor.shutdownNow()
        }
    }
}
