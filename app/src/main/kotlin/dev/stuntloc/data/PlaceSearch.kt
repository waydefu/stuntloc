package dev.stuntloc.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import dev.stuntloc.geo.LatLng
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Semaphore
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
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
): T = runBoundedBlocking(executor, permits, block)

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
    return addresses.mapNotNull { it.toPlace(query) }
}

private fun Address.toPlace(query: String): Place? {
    if (!hasLatitude() || !hasLongitude()) return null
    val position = runCatching { LatLng(latitude, longitude) }.getOrNull() ?: return null
    return placeFrom(query, featureName, premises, subThoroughfare, getAddressLine(0), position)
}

/**
 * Title and second line for one geocoder result.
 *
 * Searching a landmark (實踐大學) on a phone with Google Play services came back with featureName "70號" and the
 * street address as the first address line (device screenshot, 2026-12-15, issue #60): the backend fills
 * featureName with the house number when it has no better name, so a result titled "70號" did not match what was
 * searched. A featureName or premises that is only a house number, or that repeats the address line, is not used as
 * the title; the title is then what was searched, and the full address stays on the second line so results remain
 * distinguishable. Only the fields above are read; which other fields the backend fills was not checked on a
 * device.
 */
internal fun placeFrom(
    query: String,
    featureName: String?,
    premises: String?,
    subThoroughfare: String?,
    addressLine: String?,
    position: LatLng,
): Place {
    val line = addressLine?.trim().orEmpty()
    fun usable(name: String?): String? = name?.trim()?.takeIf {
        it.isNotEmpty() && it != line && it != subThoroughfare?.trim() && !looksLikeHouseNumber(it)
    }
    val name = usable(featureName) ?: usable(premises) ?: query.trim().ifEmpty { line.ifEmpty { position.format() } }
    return Place(name = name, detail = if (line == name) "" else line, position = position)
}

/**
 * "70號", "70", "No. 70", "#70", "12巷3弄5號", "5之1號", "70號之1", "70號3樓", "70號B1", "70A號", "3F", "B1", "７０號": a
 * number on a street, not the name of a place. Text is NFKC-normalised first, so full-width digits, letters and
 * symbols ("３Ｆ", "５－１號", "Ｎｏ．７０") read as their ASCII forms, and any whitespace is ignored. A letter after the
 * number counts only before 號/番地, so names like "3M", "24H" or "5G" stay names (PR #68 review). Short all-digit
 * names ("101", "7-11") still match; such a result is titled by the query instead, address below.
 */
internal fun looksLikeHouseNumber(text: String): Boolean {
    val compact = Normalizer.normalize(text, Normalizer.Form.NFKC).filterNot { it.isWhitespace() }
    return HOUSE_NUMBER.matches(compact) || FLOOR_ONLY.matches(compact)
}

private val HOUSE_NUMBER = Regex(
    """(?i)(no\.?|#)?(\d+(巷|弄|之|-))*\d+([a-z]?(號|号|番地))?(之\d+)?(b\d+f?|\d+(樓|楼|f)(之\d+)?)?""",
)

private val FLOOR_ONLY = Regex("""(?i)b\d+f?|b?\d+(樓|楼|f)""")
