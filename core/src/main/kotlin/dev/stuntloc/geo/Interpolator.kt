package dev.stuntloc.geo

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Great-circle interpolation between two coordinates.
 *
 * [fraction] 0.0 gives [from], 1.0 gives [to], and values outside that range
 * are clamped. Works on 3D unit vectors rather than longitude arithmetic, so
 * crossing the antimeridian needs no special case — linear lat/lon blending
 * would jump the long way round there.
 */
fun interpolate(from: LatLng, to: LatLng, fraction: Double): LatLng {
    require(fraction.isFinite()) { "fraction must be finite: $fraction" }
    val f = fraction.coerceIn(0.0, 1.0)
    if (f == 0.0) return from
    if (f == 1.0) return to

    val (x1, y1, z1) = from.toVector()
    val (x2, y2, z2) = to.toVector()

    val dot = (x1 * x2 + y1 * y2 + z1 * z2).coerceIn(-1.0, 1.0)
    val omega = acos(dot)

    // Coincident or near-coincident points: sin(omega) underflows and the
    // slerp weights blow up. The two ends are the same place anyway.
    if (omega < 1e-9) return from

    // Antipodal or near-antipodal points: sin(omega) approaches zero and slerp cancels out
    // into the zero vector; pick a deterministic orthogonal great-circle axis instead.
    if (omega > Math.PI - 1e-7) {
        val ortho = orthogonalUnit(x1, y1, z1)
        val angle = f * Math.PI
        val c = cos(angle)
        val s = sin(angle)
        return vectorToLatLng(
            c * x1 + s * ortho.x,
            c * y1 + s * ortho.y,
            c * z1 + s * ortho.z,
        )
    }

    val sinOmega = sin(omega)
    val w1 = sin((1 - f) * omega) / sinOmega
    val w2 = sin(f * omega) / sinOmega

    return vectorToLatLng(
        w1 * x1 + w2 * x2,
        w1 * y1 + w2 * y2,
        w1 * z1 + w2 * z2,
    )
}

/**
 * A polyline you can sample by distance travelled.
 *
 * The caller owns time: a pusher running at `speedMps` asks for
 * `positionAt(elapsedSeconds * speedMps)`, and loops by taking that distance
 * modulo [totalMetres]. Keeping time out of here is what makes the whole
 * thing a pure function and therefore testable.
 */
class RouteWalker(points: List<LatLng>) {

    init {
        require(points.isNotEmpty()) { "route must have at least one point" }
    }

    val points: List<LatLng> = points.toList()

    /** Cumulative distance from the first point, one entry per point. */
    private val cumulative: DoubleArray = DoubleArray(points.size).also { acc ->
        for (i in 1 until points.size) {
            acc[i] = acc[i - 1] + distanceMetres(points[i - 1], points[i])
        }
    }

    val totalMetres: Double get() = cumulative.last()

    /** Share of the route covered at [metres], 0..1. A zero-length route counts as done. */
    fun fractionAt(metres: Double): Double {
        require(metres.isFinite()) { "metres must be finite: $metres" }
        return if (totalMetres == 0.0) 1.0 else (metres / totalMetres).coerceIn(0.0, 1.0)
    }

    /**
     * Position at [metres] along the route, clamped to both ends.
     *
     * A zero-length route (one point, or repeated identical points) always
     * returns its first point instead of dividing by zero.
     */
    fun positionAt(metres: Double): LatLng {
        val place = placeAt(metres)
        if (place.within == 0.0) return points[place.index]
        return interpolate(points[place.index], points[place.index + 1], place.within)
    }

    /** Between which two points [metres] along the route lies; see [Place]. Clamped like [positionAt]. */
    fun placeAt(metres: Double): Place {
        require(metres.isFinite()) { "metres must be finite: $metres" }
        if (points.size == 1 || totalMetres == 0.0) return Place(0, 0.0)

        val d = metres.coerceIn(0.0, totalMetres)
        if (d == 0.0) return Place(0, 0.0)
        if (d == totalMetres) return Place(points.lastIndex, 0.0)

        // Last index whose cumulative distance is <= d.
        var lo = 0
        var hi = cumulative.size - 1
        while (lo < hi - 1) {
            val mid = (lo + hi) / 2
            if (cumulative[mid] <= d) lo = mid else hi = mid
        }

        val segmentLength = cumulative[lo + 1] - cumulative[lo]
        if (segmentLength == 0.0) return Place(lo, 0.0)
        return Place(lo, (d - cumulative[lo]) / segmentLength)
    }

    /** Distance from the start of the route to point [index]. */
    fun metresAt(index: Int): Double = cumulative[index]

    /** [within] (0..1) of the way from point [index] to the next one; `within` is 0 at the last point. */
    data class Place(val index: Int, val within: Double)
}

private data class Vec3(val x: Double, val y: Double, val z: Double)

private fun orthogonalUnit(x: Double, y: Double, z: Double): Vec3 {
    val (ox, oy, oz) = if (abs(x) < 0.9) Vec3(0.0, z, -y) else Vec3(-z, 0.0, x)
    val length = sqrt(ox * ox + oy * oy + oz * oz)
    return Vec3(ox / length, oy / length, oz / length)
}

private fun LatLng.toVector(): Vec3 {
    val latRad = lat * DEG_TO_RAD
    val lonRad = lon * DEG_TO_RAD
    val cosLat = cos(latRad)
    return Vec3(cosLat * cos(lonRad), cosLat * sin(lonRad), sin(latRad))
}

private fun vectorToLatLng(x: Double, y: Double, z: Double): LatLng {
    val length = sqrt(x * x + y * y + z * z)
    if (length < 1e-12) return LatLng(0.0, 0.0)

    val lat = asin((z / length).coerceIn(-1.0, 1.0)) / DEG_TO_RAD
    var lon = atan2(y, x) / DEG_TO_RAD

    // atan2 can land a hair outside the range after the division.
    if (abs(lon) > 180.0) lon = lon.coerceIn(-180.0, 180.0)

    return LatLng(lat, lon)
}
