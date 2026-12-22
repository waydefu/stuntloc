package dev.stuntloc.route

import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.RouteWalker
import dev.stuntloc.geo.bearingDegrees
import dev.stuntloc.geo.interpolate

/** What a receiver moving along a route would report at one moment. */
data class RouteFix(
    val position: LatLng,
    /** Metres per second right now: 0 while the route stands still or has ended. */
    val speedMps: Double,
    /** Direction of travel, 0..360 clockwise from north; null while not moving, as a real receiver has none then. */
    val bearingDeg: Double?,
    /** Between the elevations of the two points it lies between; null unless both have one. */
    val elevationM: Double?,
    /** Share of the current lap covered, 0..1. */
    val fraction: Double,
    /** The end was reached and the last point is being held; never true for a loop. */
    val completed: Boolean,
)

/**
 * Plays a route: elapsed time in, [RouteFix] out. Pure, so the push loop has nothing to compute.
 *
 * Two paces. Constant: [speedMps] all the way. Recorded ([recordedPace]): each point is reached as long after the
 * first one as the file says, stops included, and the speed is that of the stretch between two points; it falls back
 * to the constant pace when the times cannot carry it ([GpxTrack.recordedMillis] is null).
 */
class RoutePlayer(
    private val points: List<GpxPoint>,
    private val speedMps: Double,
    private val loop: Boolean,
    recordedPace: Boolean = false,
) {
    private val walker = RouteWalker(points.map { it.position })

    /** Milliseconds after the first point, one per point; null when playing at a constant speed. */
    private val offsets: LongArray? = if (recordedPace && GpxTrack(null, points).recordedMillis() != null) {
        val first = checkNotNull(points.first().timeMs)
        LongArray(points.size) { checkNotNull(points[it].timeMs) - first }
    } else {
        null
    }

    fun fixAt(elapsedMs: Long): RouteFix =
        if (offsets == null) atConstantSpeed(elapsedMs) else atRecordedPace(elapsedMs, offsets)

    private fun atConstantSpeed(elapsedMs: Long): RouteFix {
        val total = walker.totalMetres
        val travelled = speedMps * (elapsedMs / 1000.0)
        val ended = !loop && travelled >= total
        val along = if (loop && total > 0.0) travelled % total else travelled
        val moving = !ended && total > 0.0 && speedMps > 0.0
        return fix(walker.placeAt(along), along, if (moving) speedMps else 0.0, ended)
    }

    private fun atRecordedPace(elapsedMs: Long, offsets: LongArray): RouteFix {
        val total = offsets.last()
        if (!loop && elapsedMs >= total) {
            return fix(RouteWalker.Place(points.lastIndex, 0.0), walker.totalMetres, 0.0, completed = true)
        }
        val t = elapsedMs % total
        // Last point reached by t. Points sharing one time are all reached at once, so the segment after it always
        // takes some time and the division below is safe.
        var lo = 0
        var hi = offsets.lastIndex
        while (lo < hi - 1) {
            val mid = (lo + hi) / 2
            if (offsets[mid] <= t) lo = mid else hi = mid
        }
        val segmentMs = offsets[lo + 1] - offsets[lo]
        val segmentMetres = walker.metresAt(lo + 1) - walker.metresAt(lo)
        val within = (t - offsets[lo]).toDouble() / segmentMs
        return fix(
            RouteWalker.Place(lo, within),
            walker.metresAt(lo) + within * segmentMetres,
            segmentMetres / (segmentMs / 1000.0),
            completed = false,
        )
    }

    private fun fix(place: RouteWalker.Place, along: Double, speed: Double, completed: Boolean): RouteFix {
        val from = points[place.index]
        val to = points.getOrNull(place.index + 1)
        val position = if (to == null || place.within == 0.0) from.position
            else interpolate(from.position, to.position, place.within)
        val elevation = when {
            to == null || place.within == 0.0 -> from.elevationM
            from.elevationM == null || to.elevationM == null -> null
            else -> from.elevationM + place.within * (to.elevationM - from.elevationM)
        }
        // From here to the next point, so it turns along a long great circle instead of keeping the first heading.
        val bearing = if (speed > 0.0 && to != null) bearingDegrees(position, to.position) else null
        return RouteFix(position, speed, bearing, elevation, walker.fractionAt(along), completed)
    }
}
