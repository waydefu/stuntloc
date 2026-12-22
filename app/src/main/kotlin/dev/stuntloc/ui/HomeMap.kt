package dev.stuntloc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.theme.StuntColors
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.GestureAnchor
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap

/**
 * Home's map, full screen. The app shell keeps it composed under the settings page too, so leaving Home and coming back
 * never tears its renderer down (the black flash before the map reappeared). [viewportInsets] is the part HomeScreen covers:
 * the camera centres in what is left, and the data credit sits at its bottom.
 *
 * One finger drags it, two zoom it about the middle of the free part, so a pinch never moves the point chosen there; it does
 * not turn or tilt. A tap on the free part calls [onTap] with the place. Only while [active] (nothing over Home).
 */
@Composable
internal fun HomeMapLayer(
    mapState: MapState,
    viewportInsets: PaddingValues,
    active: Boolean,
    onTap: (LatLng) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val tap by rememberUpdatedState(onTap)
    val insets by rememberUpdatedState(viewportInsets)
    val size by rememberUpdatedState(with(density) { DpSize(sizePx.width.toDp(), sizePx.height.toDp()) })
    // Rebuilt only when Home is covered or not (a new MapInteractions cancels input in progress). Under another page the map
    // must not move with a drag there, nor take key focus.
    val interactions = remember(active) {
        if (!active) return@remember MapInteractions.None
        MapInteractions(MapInteractions.None) {
            camera {
                pan { enabled = true }
                zoom { enabled = true }
            }
            callbacks {
                click {
                    onEvent { event ->
                        val at = event.position?.let { runCatching { LatLng(it.latitude, it.longitude) }.getOrNull() }
                        if (at != null && inFreeMap(event.screenOffset, size, insets)) {
                            tap(at)
                            ClickResult.Consume
                        } else {
                            ClickResult.Pass
                        }
                    }
                }
            }
        }
    }
    MaplibreMap(
        modifier.fillMaxSize().onSizeChanged { sizePx = it }.semantics { hideFromAccessibility() },
        mapState,
        viewportInsets = viewportInsets,
        interactions = interactions,
        uiOptions = HomeMapUi,
    ) {
        NeonAttribution(mapState, viewportInsets)
    }
}

private val HomeMapUi = MapUiOptions(TextureMapUi) {
    bindings {
        transform { zoom { anchor = GestureAnchor.CameraCenter } }
        doubleTap { anchor = GestureAnchor.CameraCenter }
        twoFingerTap { anchor = GestureAnchor.CameraCenter }
        tapDrag { anchor = GestureAnchor.CameraCenter }
    }
}

/** Whether a tap at [at] falls in the part of a [size]d map that [covered] leaves free. */
internal fun inFreeMap(at: DpOffset, size: DpSize, covered: PaddingValues): Boolean =
    size.width > 0.dp && size.height > 0.dp &&
        at.y >= covered.calculateTopPadding() && at.y <= size.height - covered.calculateBottomPadding() &&
        at.x >= covered.calculateLeftPadding(LayoutDirection.Ltr) &&
        at.x <= size.width - covered.calculateRightPadding(LayoutDirection.Ltr)

/** The user's fingers, or the throw they gave the map, are moving it. */
internal val MapState.isDragged: Boolean get() = isCameraMoving && cameraMoveReason == CameraMoveReason.Gesture

/** The coordinate in the middle of the free map, or null if the map reports something that is not one. */
internal fun MapState.centre(): LatLng? =
    cameraPosition.center.let { runCatching { LatLng(it.latitude, it.longitude) }.getOrNull() }

/**
 * The point a drag chose. The map gives its centre back with rounding noise, which could turn the last decimal shown and make
 * one place two, so a camera still on one of [known] means that very point.
 */
internal fun pointUnderCrosshair(centre: LatLng, vararg known: LatLng): LatLng = known.firstOrNull { it.isAbout(centre) } ?: centre

/** Within half of the last decimal shown, about 5 cm. */
private fun LatLng.isAbout(other: LatLng): Boolean = abs(lat - other.lat) < 5e-7 && abs(lon - other.lon) < 5e-7

/**
 * Keeps the camera on [goal] and gives the user's drags back: [onDragged] gets where the middle of the map was left. [area] is
 * the free part of the map in px; until it is known nothing moves.
 */
@Composable
internal fun HomeCamera(ui: HomeUi, mapState: MapState, goal: CameraGoal?, area: State<Rect>, onDragged: (LatLng) -> Unit) {
    val density = LocalDensity.current
    val wanted by rememberUpdatedState(goal)
    val dragged by rememberUpdatedState(onDragged)
    LaunchedEffect(mapState, density) {
        snapshotFlow {
            val free = with(density) { DpSize(area.value.width.toDp(), area.value.height.toDp()) }
            Triple(wanted, free, ui.recentre)
        }.collectLatest { (to, free, recentre) ->
            if (to == null || free.width <= 0.dp || free.height <= 0.dp) return@collectLatest
            val sameMap = ui.goalMap === mapState
            val reset = recentre != ui.lastRecentre
            // A drag is left alone, and the goal applied once it ends; a newer goal replaces it. A tap on a place or on the
            // locate key does not wait: it takes the map out of its glide.
            if (!reset) while (mapState.isDragged) delay(GESTURE_POLL_MS)
            val previous = ui.lastGoal.takeIf { sameMap }
            val moved = when {
                to != previous || reset -> true
                // Same goal, another window: only a view that shows all of something depends on the window's size.
                else -> free != ui.lastArea && to.fits && !ui.touched
            }
            if (moved && (to !is CameraGoal.Run || ui.following)) {
                val (centre, zoom) = cameraFor(to, previous, reset, mapState.cameraPosition.zoom, free)
                mapState.setCameraPosition(cameraAt(centre, zoom))
                if (to::class != previous?.let { it::class } || reset) ui.touched = false
            }
            ui.goalMap = mapState
            ui.lastGoal = to
            ui.lastRecentre = recentre
            ui.lastArea = free
        }
    }
    LaunchedEffect(mapState) {
        var moving = false
        var choices = 0
        snapshotFlow { mapState.isDragged }.collect { now ->
            if (now && !moving) choices = ui.choices
            // Something else was chosen while the map was still gliding: where it stops means nothing.
            if (moving && !now && choices == ui.choices) {
                ui.touched = true
                mapState.centre()?.let { dragged(it) }
            }
            moving = now
        }
    }
}

/** What Home draws over its map. */
internal sealed interface MapMark {
    /** The point being chosen, under a crosshair that never moves. */
    data object Crosshair : MapMark

    /** The same with the geofence around it, and the test point that would be pushed. */
    data class Fence(val radiusM: Double, val test: LatLng?) : MapMark

    /** The position being pushed. */
    data class Position(val at: LatLng, val verified: Boolean) : MapMark
}

/**
 * [mark] over the map, positioned by the camera it reads while drawing. [area] is the free part of the map in this
 * composable's own px; its middle is where the camera points. Its own layer: a pulse redraws it every frame.
 */
@Composable
internal fun MapMarks(mark: MapMark?, ui: HomeUi, mapState: MapState?, area: State<Rect>, pulse: Animatable<Float, AnimationVector1D>, modifier: Modifier = Modifier) {
    Spacer(
        modifier.fillMaxSize().clipToBounds().graphicsLayer().drawWithCache {
            val dash = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
            onDrawBehind {
                if (area.value.isEmpty) return@onDrawBehind
                val middle = area.value.center
                fun at(point: LatLng, from: LatLng): Offset = mapState?.let {
                    val away = offsetOnMap(from, it.cameraPosition.zoom, point)
                    middle + Offset(away.x.toPx(), away.y.toPx())
                } ?: middle
                when (mark) {
                    null -> Unit
                    MapMark.Crosshair -> crosshair(middle)
                    is MapMark.Fence -> {
                        val centre = mapState?.centre()
                        if (centre != null) {
                            val r = (mark.radiusM * dpPerMetre(centre.lat, mapState.cameraPosition.zoom)).dp.toPx()
                            // Zoomed far in, the edge is off every side: a circle that size only costs time.
                            if (r < size.maxDimension * 4) {
                                drawCircle(StuntColors.Content.copy(alpha = 0.10f), r, middle)
                                drawCircle(StuntColors.Content, r, middle, style = dash)
                            }
                        }
                        crosshair(middle)
                        // While the map is dragged the test points move with the fence they belong to; they are worked out
                        // again when it stops.
                        if (centre != null && mark.test != null && !mapState.isDragged) dot(at(mark.test, centre), StuntColors.Content, 1f, this)
                    }
                    is MapMark.Position -> {
                        val centre = mapState?.centre()
                        // Followed, it is in the middle by definition: the camera catches up a frame after each push.
                        val here = if (centre == null || ui.following && !mapState.isDragged) middle else at(mark.at, centre)
                        dot(here, if (mark.verified) StuntColors.Running else StuntColors.Pending, pulse.value, this)
                    }
                }
            }
        },
    )
}

/** Four ticks around a dot, with a dark edge so it reads on every map style. */
private fun DrawScope.crosshair(c: Offset) {
    val w = 2.dp.toPx()
    val gap = 14.dp.toPx()
    val end = 32.dp.toPx()
    dot(c, StuntColors.Content, 1f, this)
    for ((dx, dy) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)) {
        val from = Offset(c.x + dx * gap, c.y + dy * gap)
        val to = Offset(c.x + dx * end, c.y + dy * end)
        drawLine(StuntColors.Background, from, to, w + 2.dp.toPx())
        drawLine(StuntColors.Content, from, to, w)
    }
}

/** A dot in a soft halo, and the ring the last push sent out while [pulse] is under 1. */
private fun dot(c: Offset, colour: Color, pulse: Float, scope: DrawScope) = with(scope) {
    val r = DOT_RADIUS.toPx()
    drawCircle(colour.copy(alpha = 0.22f), HALO_RADIUS.toPx(), c)
    if (pulse < 1f) {
        val out = r + (PULSE_RADIUS.toPx() - r) * pulse
        drawCircle(colour.copy(alpha = 0.22f * (1f - pulse)), out, c, style = Stroke(6.dp.toPx()))
        drawCircle(colour.copy(alpha = 0.9f * (1f - pulse)), out, c, style = Stroke(2.dp.toPx()))
    }
    drawCircle(StuntColors.Background, r + 2.dp.toPx(), c)
    drawCircle(colour, r, c)
}

/** Whether a position [away] from the middle has been dragged off on purpose, rather than nudged while zooming. */
internal fun leavesPosition(away: DpOffset): Boolean = hypot(away.x.value, away.y.value) > FOLLOW_SLACK.value

/**
 * 0 → 1 once per new push while [live]; 1 means no ring. The count seen on (re)entering Home or on resuming is a
 * baseline, not a push, so coming back to a stalled run never shows a ring.
 */
@Composable
internal fun rememberPulse(pushCount: Long?, live: Boolean, reducedMotion: Boolean): Animatable<Float, AnimationVector1D> {
    val pulse = remember { Animatable(1f) }
    val last = remember { longArrayOf(pushCount ?: -1L) }
    val animate = live && !reducedMotion
    LaunchedEffect(pushCount, animate) {
        val fresh = pushCount != null && pushCount != last[0]
        last[0] = pushCount ?: -1L
        if (fresh && animate) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(PULSE_MS, easing = LinearOutSlowInEasing))
        } else {
            pulse.snapTo(1f)
        }
    }
    return pulse
}

private const val GESTURE_POLL_MS = 100L
private const val PULSE_MS = 900
private val DOT_RADIUS = 7.dp
private val HALO_RADIUS = 22.dp
private val PULSE_RADIUS = 44.dp
private val FOLLOW_SLACK: Dp = 48.dp
