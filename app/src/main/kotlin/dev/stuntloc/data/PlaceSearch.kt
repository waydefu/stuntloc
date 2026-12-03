package dev.stuntloc.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import dev.stuntloc.geo.LatLng
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.Semaphore
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

data class Place(val name: String, val detail: String, val position: LatLng)

sealed interface SearchOutcome {
    data class Found(val places: List<Place>) : SearchOutcome
    data object Empty : SearchOutcome
    data object TimedOut : SearchOutcome
    data class Error(val cause: Throwable) : SearchOutcome
}

/**
 * Place-name search: "台北101", "淡水老街". People do not know coordinates.
 *
 * The platform Geocoder, not a web API: no key, no extra dependency, and on a device with Google Play services it
 * is backed by Google's geocoder, which handles Chinese place names well. On a device without a backend
 * [available] is false and the picker falls back to coordinate entry.
 */
class PlaceSearch private constructor(
    private val isAvailable: () -> Boolean,
    private val lookup: suspend (String) -> List<Place>,
) {
    constructor(context: Context) : this(
        isAvailable = { Geocoder.isPresent() },
        lookup = { query -> geocodePlatform(Geocoder(context, Locale.getDefault()), query) },
    )

    internal constructor(
        available: Boolean = true,
        lookup: suspend (String) -> List<Place>,
    ) : this(
        isAvailable = { available },
        lookup = lookup,
    )

    val available: Boolean get() = isAvailable()

    suspend fun search(query: String, timeoutMs: Long = SEARCH_TIMEOUT_MS): SearchOutcome {
        val q = query.trim()
        if (q.isEmpty()) return SearchOutcome.Empty
        if (!available) return SearchOutcome.Error(IllegalStateException("geocoder unavailable"))
        return try {
            val places = withTimeoutOrNull(timeoutMs) { lookup(q) } ?: return SearchOutcome.TimedOut
            if (places.isEmpty()) SearchOutcome.Empty else SearchOutcome.Found(places)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SearchOutcome.Error(e)
        }
    }

    internal companion object {
        const val MAX_RESULTS = 5
        const val SEARCH_TIMEOUT_MS = 10_000L
    }
}

internal const val MAX_CONCURRENT_BLOCKING_LOOKUPS = 2

private val blockingLookupPermits = Semaphore(MAX_CONCURRENT_BLOCKING_LOOKUPS)

private val blockingGeocoderExecutor: ExecutorService by lazy {
    val threadId = AtomicInteger(1)
    ThreadPoolExecutor(
        MAX_CONCURRENT_BLOCKING_LOOKUPS,
        MAX_CONCURRENT_BLOCKING_LOOKUPS,
        30L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue(),
        ThreadFactory { runnable ->
            Thread(runnable, "stuntloc-geocoder-${threadId.getAndIncrement()}").apply {
                isDaemon = true
            }
        },
    ).apply {
        allowCoreThreadTimeOut(true)
    }
}

internal suspend fun <T> runBlockingCancellable(
    executor: Executor = blockingGeocoderExecutor,
    permits: Semaphore = blockingLookupPermits,
    block: () -> T,
): T {
    if (!permits.tryAcquire()) {
        throw IOException("geocoder busy")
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
                val failure = if (t is RejectedExecutionException) IOException("geocoder busy", t) else t
                cont.resumeWithException(failure)
            }
        }
    }
}

private suspend fun geocodePlatform(geocoder: Geocoder, query: String): List<Place> {
    val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        suspendCancellableCoroutine { cont ->
            geocoder.getFromLocationName(
                query,
                PlaceSearch.MAX_RESULTS,
                object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(addresses)
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) {
                            cont.resumeWithException(IOException(errorMessage ?: "geocoder error"))
                        }
                    }
                },
            )
        }
    } else {
        // API 31–32 only have the blocking call; dispatch without tying cancellation/timeout to thread completion.
        runBlockingCancellable {
            @Suppress("DEPRECATION")
            geocoder.getFromLocationName(query, PlaceSearch.MAX_RESULTS) ?: emptyList()
        }
    }
    return addresses.mapNotNull { it.toPlace() }
}

private fun Address.toPlace(): Place? {
    if (!hasLatitude() || !hasLongitude()) return null
    val position = runCatching { LatLng(latitude, longitude) }.getOrNull() ?: return null
    val line = getAddressLine(0).orEmpty()
    val name = featureName?.takeIf { it.isNotBlank() && it != line } ?: line.ifBlank { position.format() }
    return Place(name = name, detail = if (line == name) "" else line, position = position)
}
