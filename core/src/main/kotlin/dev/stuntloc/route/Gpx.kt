package dev.stuntloc.route

import dev.stuntloc.geo.LatLng

/**
 * One point of a GPX track.
 *
 * Elevation maps onto `Location.altitude`. [timeMs] (epoch milliseconds) is
 * only ever compared within one track, to replay it at the pace it was
 * recorded; the date itself is never pushed.
 */
data class GpxPoint(
    val position: LatLng,
    val elevationM: Double? = null,
    val timeMs: Long? = null,
) {
    init {
        require(elevationM == null || elevationM.isFinite()) {
            "elevationM must be finite: $elevationM"
        }
    }
}

/** A named track or route segment from a GPX file. A file may hold several. */
data class GpxTrack(
    val name: String?,
    val points: List<GpxPoint>,
    val kind: Kind = Kind.Track,
) {
    enum class Kind { Track, Route }

    val positions: List<LatLng> get() = points.map { it.position }

    /**
     * How long the recording took, or null when it cannot be replayed at its own pace: a point without a time, times
     * that run backwards, or no time passing at all.
     */
    fun recordedMillis(): Long? {
        var previous = points.firstOrNull()?.timeMs ?: return null
        val first = previous
        for (point in points) {
            val t = point.timeMs ?: return null
            if (t < previous) return null
            previous = t
        }
        return (previous - first).takeIf { it > 0L }
    }
}
