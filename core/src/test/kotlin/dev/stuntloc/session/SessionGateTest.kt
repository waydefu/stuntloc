package dev.stuntloc.session

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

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

    @Test
    fun `runIfCurrent returns result for newest session and rejects superseded or stopped sessions`() {
        val gate = SessionGate()
        val old = gate.begin()
        assertEquals("ok", gate.runIfCurrent(old) { "ok" })

        val current = gate.begin()
        assertNull(gate.runIfCurrent(old) { "stale" })
        assertEquals(42, gate.runIfCurrent(current) { 42 })

        gate.stop()
        assertNull(gate.runIfCurrent(current) { "after-stop" })
        assertNull(gate.runIfCurrent(gate.begin()) { "new-after-stop" })
    }

    @Test
    fun `stop waits for in-flight resource operation before running cleanup and blocks new operations immediately`() {
        val gate = SessionGate()
        val session = gate.begin()
        val enteredResource = CountDownLatch(1)
        val releaseResource = CountDownLatch(1)
        val workerFinished = AtomicBoolean(false)
        val cleanupRanBeforeFinish = AtomicBoolean(false)
        val cleanupDone = CountDownLatch(1)
        val events = Collections.synchronizedList(mutableListOf<String>())

        val worker = thread {
            val result = gate.runIfCurrent(session) {
                enteredResource.countDown()
                assertTrue(releaseResource.await(5, TimeUnit.SECONDS))
                events.add("resource-done")
                workerFinished.set(true)
                "pushed"
            }
            assertEquals("pushed", result)
            // After stop has begun, the same session cannot publish even though its resource op ran.
            assertFalse(gate.ifCurrent(session) { events.add("publish-after-stop") })
        }

        assertTrue(enteredResource.await(5, TimeUnit.SECONDS))

        val stopper = thread {
            gate.stop {
                cleanupRanBeforeFinish.set(!workerFinished.get())
                events.add("cleanup")
            }
            cleanupDone.countDown()
        }

        // Wait until stop() has flipped the stopped flag so new resource ops/publishes are rejected immediately
        // without waiting on operationLock (which worker still holds).
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!gate.isStopped() && System.nanoTime() < deadline) {
            Thread.yield()
        }
        assertTrue(gate.isStopped())
        assertNull(gate.runIfCurrent(session) { events.add("rejected-resource") })
        assertFalse(gate.ifCurrent(session) { events.add("rejected-publish") })
        // Cleanup must not have run yet while the worker is still inside its resource operation.
        assertEquals(listOf<String>(), events)

        releaseResource.countDown()
        assertTrue(cleanupDone.await(5, TimeUnit.SECONDS))
        worker.join(5_000)
        stopper.join(5_000)

        assertFalse(cleanupRanBeforeFinish.get())
        assertEquals(listOf("resource-done", "cleanup"), events)
    }

    @Test
    fun `switching sessions serializes resource operations and drops superseded publish`() {
        val gate = SessionGate()
        val s1 = gate.begin()
        val s1Entered = CountDownLatch(1)
        val releaseS1 = CountDownLatch(1)
        val s2Attempted = CountDownLatch(1)
        val events = Collections.synchronizedList(mutableListOf<String>())
        val s1Published = AtomicBoolean(false)

        val t1 = thread {
            gate.runIfCurrent(s1) {
                events.add("s1-resource-start")
                s1Entered.countDown()
                assertTrue(releaseS1.await(5, TimeUnit.SECONDS))
                events.add("s1-resource-end")
            }
            if (gate.ifCurrent(s1) { events.add("s1-publish") }) {
                s1Published.set(true)
            }
        }

        assertTrue(s1Entered.await(5, TimeUnit.SECONDS))
        val s2 = gate.begin()

        val t2 = thread {
            s2Attempted.countDown()
            gate.runIfCurrent(s2) {
                events.add("s2-resource")
            }
            assertTrue(gate.ifCurrent(s2) { events.add("s2-publish") })
        }

        assertTrue(s2Attempted.await(5, TimeUnit.SECONDS))
        // Give t2 a moment to contend on the operation lock; it must wait until s1's resource op finishes.
        Thread.sleep(40)
        assertEquals(listOf("s1-resource-start"), events)

        releaseS1.countDown()
        t1.join(5_000)
        t2.join(5_000)

        assertFalse(s1Published.get())
        assertEquals(
            listOf("s1-resource-start", "s1-resource-end", "s2-resource", "s2-publish"),
            events,
        )
    }

    @Test
    fun `concurrent restarts and stop never overlap cleanup with active operations or allow post-stop work`() {
        repeat(20) {
            val gate = SessionGate()
            val activeOps = AtomicInteger(0)
            val overlapDetected = AtomicBoolean(false)
            val postCleanupOpDetected = AtomicBoolean(false)
            val cleaned = AtomicBoolean(false)
            val stopIssued = AtomicBoolean(false)

            val pool = Executors.newFixedThreadPool(4)
            val startGate = CountDownLatch(1)

            val workers = (1..3).map {
                pool.submit {
                    startGate.await(5, TimeUnit.SECONDS)
                    while (!stopIssued.get()) {
                        val s = gate.begin()
                        val ran = gate.runIfCurrent(s) {
                            if (cleaned.get()) postCleanupOpDetected.set(true)
                            activeOps.incrementAndGet()
                            Thread.yield()
                            activeOps.decrementAndGet()
                        }
                        if (ran != null) {
                            gate.ifCurrent(s) {
                                if (cleaned.get()) postCleanupOpDetected.set(true)
                                activeOps.incrementAndGet()
                                Thread.yield()
                                activeOps.decrementAndGet()
                            }
                        }
                    }
                }
            }

            val stopper = pool.submit {
                startGate.await(5, TimeUnit.SECONDS)
                Thread.sleep(5)
                stopIssued.set(true)
                gate.stop {
                    if (activeOps.get() != 0) overlapDetected.set(true)
                    cleaned.set(true)
                }
                // After stop completes, no session (existing or newly begun) can execute anything.
                val late = gate.begin()
                if (gate.runIfCurrent(late) { postCleanupOpDetected.set(true) } != null) {
                    postCleanupOpDetected.set(true)
                }
                if (gate.ifCurrent(late) { postCleanupOpDetected.set(true) }) {
                    postCleanupOpDetected.set(true)
                }
            }

            startGate.countDown()
            stopper.get(5, TimeUnit.SECONDS)
            workers.forEach { it.get(5, TimeUnit.SECONDS) }
            pool.shutdownNow()

            assertFalse(overlapDetected.get())
            assertFalse(postCleanupOpDetected.get())
            assertTrue(cleaned.get())
        }
    }
}
