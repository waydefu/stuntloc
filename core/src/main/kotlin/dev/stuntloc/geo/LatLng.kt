package dev.stuntloc.geo

import java.util.Locale

/**
 * A WGS84 coordinate pair in degrees.
 *
 * Longitude accepts both -180 and 180: they name the same meridian, and
 * rejecting one of them only makes callers normalise before constructing.
 */
data class LatLng(val lat: Double, val lon: Double) {
    init {
        require(lat.isFinite() && lat in -90.0..90.0) { "lat out of range: $lat" }
        require(lon.isFinite() && lon in -180.0..180.0) { "lon out of range: $lon" }
    }

    /**
     * `"25.033000"`. Fixed decimals so the digit-roll animation in the UI has a stable string length.
     *
     * Locale.ROOT is not optional: the device's locale decides the decimal separator, and in a comma-decimal
     * locale this would emit `25,033000` — which [parse] then splits on the comma and rejects, and which no other
     * tool would accept either. A coordinate is data, not prose.
     */
    fun formatLat(decimals: Int = 6): String = format(lat, decimals)

    /** See [formatLat]. */
    fun formatLon(decimals: Int = 6): String = format(lon, decimals)

    /** `"25.033000, 121.565400"` — the form the UI shows and the clipboard carries. */
    fun format(decimals: Int = 6): String =
        "${formatLat(decimals)}, ${formatLon(decimals)}"

    private fun format(value: Double, decimals: Int): String =
        String.format(Locale.ROOT, "%.${decimals}f", value)

    companion object {
        /**
         * Parses `"25.033, 121.5654"`, with or without the space, and also
         * accepts whitespace- or semicolon-separated pairs. Returns null on
         * anything else — this reads user input and the clipboard, so it must
         * never throw.
         */
        fun parse(text: String): LatLng? {
            val parts = text.trim().split(',', ';', ' ', '\t')
                .filter { it.isNotBlank() }
            if (parts.size != 2) return null
            val lat = parts[0].toDoubleOrNull() ?: return null
            val lon = parts[1].toDoubleOrNull() ?: return null
            return runCatching { LatLng(lat, lon) }.getOrNull()
        }
    }
}
