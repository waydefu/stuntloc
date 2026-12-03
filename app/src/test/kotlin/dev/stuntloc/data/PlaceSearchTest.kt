package dev.stuntloc.data

import dev.stuntloc.geo.LatLng
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
    fun `unavailable geocoder returns Error`(): Unit = runBlocking {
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

    @Test
    fun `cancelled queued blocking work does not invoke block`() = runBlocking {
        val singleThread = Executors.newSingleThreadExecutor()
        val permits = Semaphore(2)
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CountDownLatch(1)
        val secondInvoked = AtomicBoolean(false)
        try {
            val first = launch {
                runBlockingCancellable(singleThread, permits) {
                    firstEntered.complete(Unit)
                    releaseFirst.await(5, TimeUnit.SECONDS)
                    emptyList<Place>()
                }
            }
            withTimeout(2_000L) { firstEntered.await() }

            val secondEnteredQueue = CompletableDeferred<Unit>()
            val second = launch {
                secondEnteredQueue.complete(Unit)
                runBlockingCancellable(singleThread, permits) {
                    secondInvoked.set(true)
                    emptyList<Place>()
                }
            }
            withTimeout(2_000L) { secondEnteredQueue.await() }
            // Give execute() a moment to queue on singleThread while first still holds it, then cancel second.
            delay(30)
            second.cancel()
            second.join()

            releaseFirst.countDown()
            first.join()
            // Wait for queued runnable to drain on singleThread.
            val drained = CompletableDeferred<Unit>()
            singleThread.execute { drained.complete(Unit) }
            withTimeout(2_000L) { drained.await() }

            assertEquals(false, secondInvoked.get())
            assertEquals(2, permits.availablePermits())
        } finally {
            releaseFirst.countDown()
            singleThread.shutdownNow()
        }
    }

    @Test
    fun `concurrent hung lookups hit concurrency cap cleanly and recover once slots free`(): Unit = runBlocking {
        val executor = Executors.newCachedThreadPool()
        val permits = Semaphore(MAX_CONCURRENT_BLOCKING_LOOKUPS)
        val hungEntered = List(MAX_CONCURRENT_BLOCKING_LOOKUPS) { CompletableDeferred<Unit>() }
        val releaseHung = CountDownLatch(1)
        val overflowInvoked = AtomicBoolean(false)
        try {
            val hungJobs = (0 until MAX_CONCURRENT_BLOCKING_LOOKUPS).map { idx ->
                async {
                    runBlockingCancellable(executor, permits) {
                        hungEntered[idx].complete(Unit)
                        releaseHung.await(5, TimeUnit.SECONDS)
                        listOf(Place("ok", "", LatLng(25.0, 121.0)))
                    }
                }
            }
            withTimeout(2_000L) { hungEntered.forEach { it.await() } }

            val overflowSearch = PlaceSearch {
                runBlockingCancellable(executor, permits) {
                    overflowInvoked.set(true)
                    emptyList()
                }
            }
            val overflowOutcome = overflowSearch.search("台北101")
            val error = assertInstanceOf(SearchOutcome.Error::class.java, overflowOutcome)
            assertTrue(error.cause is IOException)
            assertEquals(false, overflowInvoked.get())

            releaseHung.countDown()
            hungJobs.forEach { it.await() }
            assertEquals(MAX_CONCURRENT_BLOCKING_LOOKUPS, permits.availablePermits())

            val recovered = PlaceSearch {
                runBlockingCancellable(executor, permits) {
                    listOf(Place("Taipei 101", "", LatLng(25.0339, 121.5645)))
                }
            }.search("台北101")
            assertInstanceOf(SearchOutcome.Found::class.java, recovered)
        } finally {
            releaseHung.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun `cancelled blocking task clears thread interrupt flag before next task on single-thread executor`() = runBlocking {
        val singleThread = Executors.newSingleThreadExecutor()
        val permits = Semaphore(1)
        val started = CompletableDeferred<Unit>()
        val releaseFirst = CountDownLatch(1)
        try {
            val first = launch {
                runBlockingCancellable(singleThread, permits) {
                    started.complete(Unit)
                    try {
                        releaseFirst.await(5, TimeUnit.SECONDS)
                    } catch (_: InterruptedException) {
                        // Re-assert interrupt status on exit to prove finally clears it under threadLock.
                        Thread.currentThread().interrupt()
                    }
                    emptyList<Place>()
                }
            }
            withTimeout(2_000L) { started.await() }
            first.cancel()
            first.join()

            val nextTaskInterrupted = singleThread.submit(Callable { Thread.currentThread().isInterrupted }).get(2, TimeUnit.SECONDS)
            assertEquals(false, nextTaskInterrupted)

            var followupSawInterrupt = true
            val followup = runBlockingCancellable(singleThread, permits) {
                followupSawInterrupt = Thread.currentThread().isInterrupted
                listOf(Place("ok", "", LatLng(25.0, 121.0)))
            }
            assertEquals(false, followupSawInterrupt)
            assertEquals(1, followup.size)
        } finally {
            releaseFirst.countDown()
            singleThread.shutdownNow()
        }
    }
}
