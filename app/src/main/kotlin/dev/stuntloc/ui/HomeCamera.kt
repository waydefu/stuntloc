package dev.stuntloc.ui

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.stuntloc.geo.LatLng
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.tan
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.spatialk.geojson.Position

/** The rectangle a route fills. A route across the 180° meridian gets the whole world's width; it is only a view. */
internal data class GeoBox(val south: Double, val west: Double, val north: Double, val east: Double)

internal fun boxOf(points: List<LatLng>): GeoBox? = if (points.isEmpty()) null else GeoBox(
    south = points.minOf { it.lat },
    west = points.minOf { it.lon },
    north = points.maxOf { it.lat },
    east = points.maxOf { it.lon },
)

/** What Home's map is about at the moment. */
internal sealed interface CameraGoal {
    /** Choosing a point. */
    data class Pin(val at: LatLng) : CameraGoal

    /** Choosing a test point of a geofence: all of it in view. */
    data class Fence(val centre: LatLng, val radiusM: Double) : CameraGoal

    /** Looking at a route before it starts: all of it in view. */
    data class Whole(val box: GeoBox) : CameraGoal

    /** A run: its latest position. */
    data class Run(val at: LatLng) : CameraGoal
}

/** Whether a map window of another size needs the view worked out again. */
internal val CameraGoal.fits: Boolean get() = this is CameraGoal.Fence || this is CameraGoal.Whole

/**
 * Where the camera goes for [goal]. The zoom the user pinched to is kept while [goal] only moves the point, and set when
 * the map starts to be about something else, or when it is [reset]. [area] is the part of the map nothing covers.
 */
internal fun cameraFor(goal: CameraGoal, previous: CameraGoal?, reset: Boolean, zoom: Double, area: DpSize): Pair<LatLng, Double> = when (goal) {
    is CameraGoal.Pin ->
        goal.at to if (reset || previous == null || previous.fits) POINT_ZOOM else zoom
    is CameraGoal.Fence ->
        goal.centre to if (reset || previous !is CameraGoal.Fence || previous.radiusM != goal.radiusM || previous == goal) {
            fenceZoom(goal, area)
        } else {
            zoom
        }
    is CameraGoal.Whole -> middleOf(goal.box) to boxZoom(goal.box, area)
    // A long route seen whole is too far out to watch the dot move.
    is CameraGoal.Run -> goal.at to when {
        previous == null -> POINT_ZOOM
        reset || previous is CameraGoal.Whole -> zoom.coerceAtLeast(RUN_MIN_ZOOM)
        else -> zoom
    }
}

internal fun cameraAt(target: LatLng, zoom: Double = POINT_ZOOM) =
    // spatialk's Position is longitude first (GeoJSON order) — checked against the jar: getLongitude reads index 0.
    CameraPosition(center = Position(target.lon, target.lat), zoom = zoom)

private fun fenceZoom(fence: CameraGoal.Fence, area: DpSize): Double {
    val across = minOf(area.width, area.height).value * FIT
    val dpAtZoom0 = 2 * fence.radiusM * dpPerMetre(fence.centre.lat, zoom = 0.0)
    return zoomToFit(across / dpAtZoom0)
}

private fun boxZoom(box: GeoBox, area: DpSize): Double {
    val width = (box.east - box.west) / 360 * WORLD_DP
    val height = (mercatorY(box.south) - mercatorY(box.north)) * WORLD_DP
    return zoomToFit(minOf(area.width.value * FIT / width, area.height.value * FIT / height))
}

/** log2 of how much larger than at zoom 0, within what is worth looking at; a route that never moves gives infinity. */
private fun zoomToFit(scale: Double): Double = if (scale.isNaN()) POINT_ZOOM else log2(scale).coerceIn(1.0, FIT_MAX_ZOOM)

private fun middleOf(box: GeoBox): LatLng {
    val y = (mercatorY(box.south) + mercatorY(box.north)) / 2
    val lat = Math.toDegrees(2 * atan(exp(PI * (1 - 2 * y))) - PI / 2)
    return LatLng(lat.coerceIn(-90.0, 90.0), (box.west + box.east) / 2)
}

/** How long a metre is on the map there. */
internal fun dpPerMetre(lat: Double, zoom: Double): Double =
    WORLD_DP * 2.0.pow(zoom) / (EARTH_AROUND_M * cos(Math.toRadians(lat.coerceIn(-MERCATOR_LAT, MERCATOR_LAT))))

/**
 * How far [point] is from the middle of the map window, with the camera on [centre] and north up, as Home's always is. Our
 * marks are drawn with this over the map, not as map layers, so a pulse or a drag never makes the map draw itself again.
 */
internal fun offsetOnMap(centre: LatLng, zoom: Double, point: LatLng): DpOffset {
    val world = WORLD_DP * 2.0.pow(zoom)
    // The short way round the 180° meridian.
    val dLon = ((point.lon - centre.lon + 540.0).mod(360.0)) - 180.0
    val x = dLon / 360 * world
    val y = (mercatorY(point.lat) - mercatorY(centre.lat)) * world
    return DpOffset(x.toFloat().dp, y.toFloat().dp)
}

/** 0 at the map's north edge, 1 at its south edge. */
private fun mercatorY(lat: Double): Double {
    val rad = Math.toRadians(lat.coerceIn(-MERCATOR_LAT, MERCATOR_LAT))
    return (1 - ln(tan(rad) + 1 / cos(rad)) / PI) / 2
}

/** MapLibre's world is one 512dp tile wide at zoom 0. */
private const val WORLD_DP = 512.0
private const val EARTH_AROUND_M = 40_075_016.686
private const val MERCATOR_LAT = 85.051129

/** How much of the free map a route or a geofence fills. */
private const val FIT = 0.8
private const val FIT_MAX_ZOOM = 18.0
internal const val POINT_ZOOM = 16.0
private const val RUN_MIN_ZOOM = 15.0
