package dev.stuntloc.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import dev.stuntloc.geo.LatLng
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class Place(val name: String, val detail: String, val position: LatLng)

/**
 * Place-name search: "台北101", "淡水老街". People do not know coordinates.
 *
 * The platform Geocoder, not a web API: no key, no extra dependency, and on a device with Google Play services it
 * is backed by Google's geocoder, which handles Chinese place names well. On a device without a backend
 * [available] is false and the picker falls back to coordinate entry.
 */
class PlaceSearch(context: Context) {

    private val geocoder = Geocoder(context, Locale.getDefault())

    val available: Boolean get() = Geocoder.isPresent()

    suspend fun search(query: String): Result<List<Place>> {
        val q = query.trim()
        if (q.isEmpty()) return Result.success(emptyList())
        return runCatching {
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocationName(q, MAX_RESULTS, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) = cont.resume(addresses)
                        override fun onError(errorMessage: String?) =
                            cont.resumeWithException(IOException(errorMessage ?: "geocoder error"))
                    })
                }
            } else {
                // API 31–32 only have the blocking call; keep it off the main thread.
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(q, MAX_RESULTS) ?: emptyList()
                }
            }
            addresses.mapNotNull { it.toPlace() }
        }
    }

    private fun Address.toPlace(): Place? {
        if (!hasLatitude() || !hasLongitude()) return null
        val position = runCatching { LatLng(latitude, longitude) }.getOrNull() ?: return null
        val line = getAddressLine(0).orEmpty()
        val name = featureName?.takeIf { it.isNotBlank() && it != line } ?: line.ifBlank { position.format() }
        return Place(name = name, detail = if (line == name) "" else line, position = position)
    }

    private companion object {
        const val MAX_RESULTS = 5
    }
}
