package dev.stuntloc.data

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fetches a MapLibre style and rewrites it so the picker map loads faster while keeping Chinese labels
 * (DESIGN.md §7 "載入速度").
 *
 * Measured on the device: every 256-character CJK glyph range is ~200 KB and 0.35–0.5 s, and a Taipei street view
 * scatters its Chinese labels across dozens of ranges. maplibre-compose 0.20 does not expose
 * localIdeographFontFamily, so the only lever is drawing fewer, simpler labels:
 *  - drop the three general POI label layers, the most varied source of characters (transit POIs stay — the most
 *    recognisable landmarks here);
 *  - show the native name only, instead of Latin + newline + native;
 *  - drop the natural_earth shaded-relief raster, one more stream of tile requests.
 *
 * The style is remote input, so the download is size-capped and must parse as JSON; on any failure the caller falls
 * back to loading the URL unmodified.
 */
object MapStyleLoader {

    private const val TAG = "MapStyleLoader"
    private const val MAX_BYTES = 2_000_000
    private val DROPPED_LAYERS = setOf("poi_r1", "poi_r7", "poi_r20", "natural_earth")

    private val cache = ConcurrentHashMap<String, String>()

    suspend fun load(url: String): Result<String> = withContext(Dispatchers.IO) {
        cache[url]?.let { return@withContext Result.success(it) }
        runCatching { rewrite(fetch(url)).also { cache[url] = it } }
            .onFailure { Log.w(TAG, "style rewrite failed for $url, falling back to the original", it) }
    }

    private fun fetch(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "StuntLoc/0.1 (Android)")
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            val bytes = conn.inputStream.use { it.readNBytes(MAX_BYTES + 1) }
            check(bytes.size <= MAX_BYTES) { "style larger than $MAX_BYTES bytes" }
            return String(bytes, Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    private fun rewrite(json: String): String {
        val style = JSONObject(json)
        val layers = style.getJSONArray("layers")
        val kept = JSONArray()
        var relabelled = 0
        for (i in 0 until layers.length()) {
            val layer = layers.getJSONObject(i)
            if (layer.optString("id") in DROPPED_LAYERS) continue
            val layout = layer.optJSONObject("layout")
            if (layout?.opt("text-field")?.toString()?.contains("name:nonlatin") == true) {
                layout.put("text-field", JSONArray("""["coalesce",["get","name:nonlatin"],["get","name"]]"""))
                relabelled++
            }
            kept.put(layer)
        }
        style.put("layers", kept)
        // The on-device check that the rewrite did what it says: layers before/after and labels changed.
        Log.i(TAG, "style rewritten: ${layers.length()} -> ${kept.length()} layers, $relabelled labels native-only")
        return style.toString()
    }
}
