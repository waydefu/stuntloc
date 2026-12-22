package dev.stuntloc.geo

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** IUGG mean Earth radius, metres. */
const val EARTH_RADIUS_M: Double = 6_371_008.8

internal const val DEG_TO_RAD: Double = 0.017453292519943295

/**
 * Great-circle distance in metres between two coordinates.
 *
 * Spherical haversine: error against the WGS84 ellipsoid stays under ~0.5%,
 * which is well below GPS noise at the scales this tool works at. The same
 * formula must be used by whatever system you are testing, or your geofence
 * boundary cases will disagree by metres.
 */
fun distanceMetres(a: LatLng, b: LatLng): Double {
    val lat1 = a.lat * DEG_TO_RAD
    val lat2 = b.lat * DEG_TO_RAD
    val dLat = lat2 - lat1
    val dLon = (b.lon - a.lon) * DEG_TO_RAD

    val sinDLat = sin(dLat / 2)
    val sinDLon = sin(dLon / 2)
    val h = sinDLat * sinDLat + cos(lat1) * cos(lat2) * sinDLon * sinDLon

    // h can exceed 1 by a few ULP for antipodal input; asin would then be NaN.
    return 2.0 * EARTH_RADIUS_M * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/** Direction to set off in from [from] towards [to], degrees clockwise from north in 0..360; null if they coincide. */
fun bearingDegrees(from: LatLng, to: LatLng): Double? {
    if (distanceMetres(from, to) == 0.0) return null
    val lat1 = from.lat * DEG_TO_RAD
    val lat2 = to.lat * DEG_TO_RAD
    val dLon = (to.lon - from.lon) * DEG_TO_RAD
    val y = sin(dLon) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
    val degrees = (atan2(y, x) / DEG_TO_RAD + 360.0) % 360.0
    return degrees
}

/**
 * The point reached by travelling [metres] from [from] along initial bearing [bearingDeg]
 * (0 = north, 90 = east), on the same sphere [distanceMetres] uses.
 *
 * Same sphere matters: the scenario screen builds "geofence edge plus/minus one metre" points with this, and the
 * system under test measures them back with haversine. If the two disagreed by even a metre, those two test
 * points would land on the wrong side of the boundary.
 */
fun destination(from: LatLng, bearingDeg: Double, metres: Double): LatLng {
    val delta = metres / EARTH_RADIUS_M
    val theta = bearingDeg * DEG_TO_RAD
    val lat1 = from.lat * DEG_TO_RAD
    val lon1 = from.lon * DEG_TO_RAD

    val lat2 = asin(
        (sin(lat1) * cos(delta) + cos(lat1) * sin(delta) * cos(theta)).coerceIn(-1.0, 1.0),
    )
    val lon2 = lon1 + atan2(
        sin(theta) * sin(delta) * cos(lat1),
        cos(delta) - sin(lat1) * sin(lat2),
    )

    // Fold back into [-180, 180]: crossing the antimeridian eastwards would otherwise produce 181, 182...
    var lon = lon2 / DEG_TO_RAD
    lon = ((lon + 540.0) % 360.0) - 180.0
    return LatLng(lat2 / DEG_TO_RAD, lon)
}
