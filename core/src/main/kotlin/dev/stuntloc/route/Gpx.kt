package dev.stuntloc.route

import dev.stuntloc.geo.LatLng

/**
 * One point of a GPX track.
 *
 * `time` from the file is deliberately not kept: playback is driven by
 * distance travelled (see `RouteWalker`), so the recorded timestamps are
 * never read. Elevation is kept because it maps onto `Location.altitude`.
 */
data class GpxPoint(
    val position: LatLng,
    val elevationM: Double? = null,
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
}
