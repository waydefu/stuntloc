package dev.stuntloc.data

import dev.stuntloc.io.readAtMost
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
 * Then the v3 greyscale pass (DESIGN.md §6.11.2): every layer is recoloured by `type` + `source-layer` (OpenMapTiles
 * schema), so a custom style gets the same treatment; `id` is only used to tell road classes apart. Layers drawn
 * from coloured sprites or patterns are dropped. Target, route and position are not in here — they are our own
 * amber GeoJSON layers on top (MapLayers.kt).
 *
 * The style is remote input, so the download is size-capped and must parse as JSON; on any failure the caller falls
 * back to loading the URL unmodified.
 */
object MapStyleLoader {

    private const val TAG = "MapStyleLoader"
    private const val MAX_BYTES = 2_000_000
    private val DROPPED_LAYERS = setOf("poi_r1", "poi_r7", "poi_r20", "natural_earth")

    /** Coloured sprites or patterns, which no recolouring can grey out. */
    private val DROPPED_PATTERNS = listOf(
        Regex("building-3d"), Regex("road_one_way_arrow.*"), Regex("highway-shield-.*"), Regex("road_shield_us"),
        Regex(".*_pattern"), Regex("landcover_wetland"),
    )
    private val MAJOR_ROAD = Regex("motorway|trunk|primary|secondary|tertiary")
    private val CITY_OR_ABOVE = Regex("city|capital|country|state|continent")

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
            val bytes = conn.inputStream.use { it.readAtMost(MAX_BYTES + 1) }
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
        var dropped = 0
        var recoloured = 0
        for (i in 0 until layers.length()) {
            val layer = layers.getJSONObject(i)
            val id = layer.optString("id")
            if (id in DROPPED_LAYERS) continue
            if (DROPPED_PATTERNS.any { it.matches(id) } || layer.optString("type") == "fill-extrusion" ||
                layer.optJSONObject("paint")?.let { it.has("fill-pattern") || it.has("line-pattern") } == true
            ) {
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

    /** Sets the greyscale colours from the §6.11.2 table. Returns false for a layer type it leaves alone. */
    private fun recolour(layer: JSONObject): Boolean {
        val id = layer.optString("id")
        val sourceLayer = layer.optString("source-layer")
        val paint = layer.optJSONObject("paint") ?: JSONObject().also { layer.put("paint", it) }
        when (layer.optString("type")) {
            "background" -> paint.put("background-color", "#1A1A1A")
            "fill" -> {
                paint.put("fill-color", areaColour(sourceLayer))
                if (sourceLayer == "building") paint.put("fill-outline-color", "#2E2E2E") else paint.remove("fill-outline-color")
            }
            "line" -> paint.put("line-color", lineColour(id, sourceLayer))
            "symbol" -> {
                paint.put(
                    "text-color",
                    when {
                        sourceLayer == "place" && CITY_OR_ABOVE.containsMatchIn(id) -> "#C8C8C8"
                        sourceLayer == "place" -> "#A8A8A8"
                        else -> "#8C8C8C"
                    },
                )
                paint.put("text-halo-color", "#141414") // halo width left as the style set it
            }
            "raster" -> paint.put("raster-saturation", -1)
            else -> return false
        }
        return true
    }

    private fun areaColour(sourceLayer: String) = when (sourceLayer) {
        "water" -> "#0E0E0E"
        "landcover", "park" -> "#1F201F"
        "building" -> "#262626"
        else -> "#1D1D1D" // landuse, aeroway and anything a custom style adds
    }

    private fun lineColour(id: String, sourceLayer: String) = when {
        sourceLayer == "water" || sourceLayer == "waterway" -> "#0E0E0E"
        sourceLayer == "park" -> "#262626"
        sourceLayer == "boundary" -> "#555555"
        sourceLayer == "building" -> "#2E2E2E"
        "casing" in id -> "#121212"
        "rail" in id -> "#333333"
        MAJOR_ROAD.containsMatchIn(id) -> "#6A6A6A"
        else -> "#474747" // minor roads, paths, aeroways, anything else
    }
}
