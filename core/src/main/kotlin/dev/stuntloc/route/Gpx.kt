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
)

/** A named track from a GPX file. A file may hold several. */
data class GpxTrack(
    val name: String?,
    val points: List<GpxPoint>,
) {
    val positions: List<LatLng> get() = points.map { it.position }
}
