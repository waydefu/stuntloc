package dev.stuntloc.data

import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

internal class BlockingWorkerBusyException(cause: Throwable? = null) :
    IOException("blocking worker busy", cause)

/** A cancelled waiter returns promptly, but its permit is held until the worker really exits.
 * The block must close any acquired resources before returning a value.
 */
internal suspend fun <T> runBoundedBlocking(
    executor: Executor,
    permits: Semaphore,
    block: () -> T,
): T {
    if (!permits.tryAcquire()) {
        throw BlockingWorkerBusyException()
    }
    val released = AtomicBoolean(false)
    fun releasePermitOnce() {
        if (released.compareAndSet(false, true)) {
            permits.release()
        }
    }
    return suspendCancellableCoroutine { cont ->
        val threadLock = Any()
        var workerThread: Thread? = null
        var cancelled = false
        cont.invokeOnCancellation {
            synchronized(threadLock) {
                cancelled = true
                workerThread?.interrupt()
            }
        }
        val task = Runnable {
            var completed = false
            var resultValue: T? = null
            var failure: Throwable? = null
            try {
                val shouldSkip = synchronized(threadLock) {
                    if (cancelled || !cont.isActive) {
                        true
                    } else {
                        workerThread = Thread.currentThread()
                        false
                    }
                }
                if (shouldSkip) return@Runnable
                try {
                    resultValue = block()
                    completed = true
                } catch (t: Throwable) {
                    failure = t
                    completed = true
                } finally {
                    synchronized(threadLock) {
                        workerThread = null
                        Thread.interrupted()
                    }
                }
            } finally {
                releasePermitOnce()
            }
            if (completed && cont.isActive) {
                val err = failure
                if (err != null) {
                    cont.resumeWithException(err)
                } else {
                    @Suppress("UNCHECKED_CAST")
                    cont.resume(resultValue as T)
                }
            }
        }
        try {
            executor.execute(task)
        } catch (t: Throwable) {
            releasePermitOnce()
            if (cont.isActive) {
                val failure = if (t is RejectedExecutionException) BlockingWorkerBusyException(t) else t
                cont.resumeWithException(failure)
            }
        }
    }
}

