package dev.stuntloc.data

import android.util.Log
import dev.stuntloc.io.readAtMost
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fetches a MapLibre style and rewrites it so the picker map loads faster while keeping Chinese labels
 * (DESIGN.md §7 "載入速度").
 *
 * Measured on the device: every 256-character CJK glyph range is ~200 KB and 0.35–0.5 s, and a Taipei street view
 * scatters its Chinese labels across dozens of ranges. maplibre-compose 0.20 does not expose
 * localIdeographFontFamily. Keep the real POI layers while reducing duplicate text:
 *  - retain general and transit POI labels; measure glyph cost and density on device;
 *  - show the native name only, instead of Latin + newline + native;
 *  - drop the natural_earth shaded-relief raster, one more stream of tile requests.
 *
 * Then the v4 amber-dark pass (DESIGN.md §6.12): every layer is recoloured by `type` + `source-layer` (OpenMapTiles
 * schema), so a custom style gets the same treatment; `id` is only used to tell road classes apart. Layers drawn
 * from coloured sprites or patterns are dropped. Target, route and position are not in here — they are our own
 * amber GeoJSON layers on top (MapLayers.kt).
 *
 * Remote style input is size-capped, deadline-bounded, and must parse as JSON.
 * Failures remain visible; the caller never bypasses validation with a raw URL.
 */
object MapStyleLoader {

    private const val TAG = "MapStyleLoader"
    private const val MAX_BYTES = 2_000_000
    internal const val MAX_CACHE_ENTRIES = 4
    // Retain general POIs; final density and glyph cost remain device acceptance items.
    private val DROPPED_LAYERS = setOf("natural_earth")
    private val HTTP_STATUS_MESSAGE = Regex("^HTTP \\d{3}$")

    /** Coloured sprites or patterns, which no recolouring can grey out. */
    private val DROPPED_PATTERNS = listOf(
        Regex("building-3d"), Regex("road_one_way_arrow.*"), Regex("highway-shield-.*"), Regex("road_shield_us"),
        Regex(".*_pattern"), Regex("landcover_wetland"),
    )
    private val MAJOR_ROAD = Regex("motorway|trunk|primary|secondary|tertiary")
    private val CITY_OR_ABOVE = Regex("city|capital|country|state|continent")

    private const val TOTAL_TIMEOUT_MS = 35_000L
    private val cacheTtlNanos = TimeUnit.MINUTES.toNanos(30)
    private data class CachedStyle(val json: String, val savedAt: Long)
    private val networkPermits = Semaphore(2)
    private val networkExecutor by lazy {
        Executors.newFixedThreadPool(2) { task -> Thread(task, "stuntloc-style-fetch").apply { isDaemon = true } }
    }
    private val cacheLock = Any()
    private var clearEpoch = 0L
    private val urlEpochs = mutableMapOf<String, Long>()
    private val cache = object : LinkedHashMap<String, CachedStyle>(MAX_CACHE_ENTRIES + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedStyle>): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    sealed interface UrlValidation {
        data class Valid(val url: String) : UrlValidation
        data object CleartextHttp : UrlValidation
        data class InvalidFormat(val reason: String) : UrlValidation
    }

    fun validateUrl(raw: String): UrlValidation {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return UrlValidation.InvalidFormat("empty")
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return UrlValidation.InvalidFormat("malformed URI")
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
            ?: return UrlValidation.InvalidFormat("missing scheme")
        if (scheme == "http") return UrlValidation.CleartextHttp
        if (scheme != "https") return UrlValidation.InvalidFormat("scheme must be https")
        if (uri.isOpaque || uri.host.isNullOrBlank()) return UrlValidation.InvalidFormat("missing host")
        if (uri.port != -1 && uri.port !in 1..65535) return UrlValidation.InvalidFormat("invalid port")
        if (runCatching { URL(trimmed) }.isFailure) return UrlValidation.InvalidFormat("malformed URL")
        return UrlValidation.Valid(trimmed)
    }

    fun sanitizeUrlForLog(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return "<invalid-url>"
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return "<invalid-url>"
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return "<invalid-url>"
        val portSuffix = if (uri.port in 1..65535) ":${uri.port}" else ""
        val pathSuffix = if (uri.rawPath.isNullOrEmpty()) "" else "/<redacted>"
        return "$scheme://$host$portSuffix$pathSuffix"
    }

    private fun safeErrorSummary(e: Exception): String {
        val msg = e.message?.trim()
        if (msg != null && HTTP_STATUS_MESSAGE.matches(msg)) return msg
        return e.javaClass.simpleName.ifBlank { "IOException" }
    }

    internal fun clearCache() = synchronized(cacheLock) {
        clearEpoch++
        urlEpochs.clear()
        cache.clear()
    }

    fun invalidateCache(url: String) {
        val normalized = url.trim()
        synchronized(cacheLock) {
            urlEpochs[normalized] = (urlEpochs[normalized] ?: 0L) + 1L
            cache.remove(normalized)
        }
    }

    internal fun cacheSize(): Int = synchronized(cacheLock) { cache.size }

    internal fun cachedKeys(): List<String> = synchronized(cacheLock) { cache.keys.toList() }

    suspend fun load(url: String): Result<String> =
        withTimeoutOrNull(TOTAL_TIMEOUT_MS) {
            load(url, fetcher = { normalized ->
                runBoundedBlocking(networkExecutor, networkPermits) { fetch(normalized) }
            }, rewriter = ::rewrite)
        } ?: Result.failure(SocketTimeoutException("style request timed out"))

    internal suspend fun load(
        url: String,
        fetcher: suspend (String) -> String,
        rewriter: (String) -> String = ::rewrite,
    ): Result<String> {
        val normalized = when (val validation = validateUrl(url)) {
            is UrlValidation.Valid -> validation.url
            UrlValidation.CleartextHttp -> {
                Log.w(TAG, "rejected cleartext style URL: ${sanitizeUrlForLog(url)}")
                return Result.failure(IllegalArgumentException("cleartext http style URL is not allowed"))
            }
            is UrlValidation.InvalidFormat -> {
                Log.w(TAG, "rejected invalid style URL (${validation.reason}): ${sanitizeUrlForLog(url)}")
                return Result.failure(IllegalArgumentException("invalid style URL: ${validation.reason}"))
            }
        }
        val (startClearEpoch, startUrlEpoch) = synchronized(cacheLock) {
            val cached = cache[normalized]
            if (cached != null && System.nanoTime() - cached.savedAt < cacheTtlNanos) {
                return Result.success(cached.json)
            }
            cache.remove(normalized)
            clearEpoch to (urlEpochs[normalized] ?: 0L)
        }
        return withContext(Dispatchers.IO) {
            try {
                val rewritten = rewriter(fetcher(normalized))
                currentCoroutineContext().ensureActive()
                synchronized(cacheLock) {
                    val currentUrlEpoch = urlEpochs[normalized] ?: 0L
                    if (startClearEpoch == clearEpoch && startUrlEpoch == currentUrlEpoch) {
                        cache[normalized] = CachedStyle(rewritten, System.nanoTime())
                    }
                }
                Result.success(rewritten)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Never pass the raw URL or Throwable (whose message may contain a path/query token) to Log or callers.
                val summary = safeErrorSummary(e)
                Log.w(TAG, "style rewrite failed for ${sanitizeUrlForLog(normalized)}: $summary")
                Result.failure(IOException(summary))
            }
        }
    }

    private fun fetch(url: String): String {
        val target = URL(url)
        check(target.protocol.equals("https", ignoreCase = true)) { "https required" }
        val conn = target.openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "StuntLoc/0.1 (Android)")
            val code = conn.responseCode
            check(conn.url.protocol.equals("https", ignoreCase = true)) { "redirected to non-https scheme" }
            check(code == 200) { "HTTP $code" }
            val bytes = conn.inputStream.use { it.readAtMost(MAX_BYTES + 1) }
            check(bytes.size <= MAX_BYTES) { "style larger than $MAX_BYTES bytes" }
            return String(bytes, Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    internal fun shouldKeepLayer(
        id: String,
        type: String = "",
        hasFillOrLinePattern: Boolean = false,
    ): Boolean {
        if (id in DROPPED_LAYERS) return false
        if (DROPPED_PATTERNS.any { it.matches(id) } || type == "fill-extrusion" || hasFillOrLinePattern) {
            return false
        }
        return true
    }

    private fun rewrite(json: String): String {
        val style = JSONObject(json)
        val layers = style.getJSONArray("layers")
        val kept = JSONArray()
        var relabelled = 0
        var dropped = 0
        var recoloured = 0
        for (i in 0 until layers.length()) {
            val layer = layers.getJSONObject(i)
            val id = layer.optString("id")
            if (id in DROPPED_LAYERS) continue
            val type = layer.optString("type")
            val hasPattern = layer.optJSONObject("paint")?.let { it.has("fill-pattern") || it.has("line-pattern") } == true
            if (!shouldKeepLayer(id, type, hasPattern)) {
                dropped++
                continue
            }
            if (recolour(layer)) recoloured++
            val layout = layer.optJSONObject("layout")
            if (layout?.opt("text-field")?.toString()?.contains("name:nonlatin") == true) {
                layout.put("text-field", JSONArray("""["coalesce",["get","name:nonlatin"],["get","name"]]"""))
                relabelled++
            }
            kept.put(layer)
        }
        style.put("layers", kept)
        // The on-device check that the rewrite did what it says: layers before/after and labels changed.
        Log.i(
            TAG,
            "style rewritten: ${layers.length()} -> ${kept.length()} layers, $relabelled labels native-only, " +
                "$dropped sprite/pattern layers dropped, $recoloured recoloured",
        )
        return style.toString()
    }

    /** Sets the amber-dark colours from the §6.12 table. Returns false for a layer type it leaves alone. */
    private fun recolour(layer: JSONObject): Boolean {
        val id = layer.optString("id")
        val sourceLayer = layer.optString("source-layer")
        val paint = layer.optJSONObject("paint") ?: JSONObject().also { layer.put("paint", it) }
        when (layer.optString("type")) {
            "background" -> paint.put("background-color", "#0E0B06")
            "fill" -> {
                paint.put("fill-color", areaColour(sourceLayer))
                if (sourceLayer == "building") paint.put("fill-outline-color", "#2A2112") else paint.remove("fill-outline-color")
            }
            "line" -> paint.put("line-color", lineColour(id, sourceLayer))
            "symbol" -> {
                paint.put(
                    "text-color",
                    when {
                        sourceLayer == "place" && CITY_OR_ABOVE.containsMatchIn(id) -> "#F2D9A0"
                        sourceLayer == "place" -> "#C9AE74"
                        else -> "#9C8456"
                    },
                )
                paint.put("text-halo-color", "#0A0805") // halo width left as the style set it
            }
            "raster" -> paint.put("raster-saturation", -1) // no tint for rasters: grey under amber reads as dimmed
            else -> return false
        }
        return true
    }

    private fun areaColour(sourceLayer: String) = when (sourceLayer) {
        "water" -> "#060504"
        "landcover", "park" -> "#15120A"
        "building" -> "#1C160C"
        else -> "#120F08" // landuse, aeroway and anything a custom style adds
    }

    private fun lineColour(id: String, sourceLayer: String) = when {
        sourceLayer == "water" || sourceLayer == "waterway" -> "#060504"
        sourceLayer == "park" -> "#1C160C"
        sourceLayer == "boundary" -> "#6B5428"
        sourceLayer == "building" -> "#2A2112"
        "casing" in id -> "#0A0805"
        "rail" in id -> "#3A2E16"
        MAJOR_ROAD.containsMatchIn(id) -> "#9A7628"
        else -> "#4E3E1C" // minor roads, paths, aeroways, anything else
    }
}
