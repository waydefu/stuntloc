package dev.stuntloc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.RouteWalker
import dev.stuntloc.mock.RoutePayloadStore
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.StuntColors
import java.util.Locale
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.compose.expressions.ast.Expression
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.step
import org.maplibre.compose.expressions.value.ColorValue
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.AndroidRenderMode
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.overlay.AttributionLinks
import org.maplibre.compose.overlay.MapOverlayScope
import org.maplibre.compose.overlay.attributions
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.GeoJsonSource
import org.maplibre.compose.sources.rememberGeoJsonSource

/** A route made ready off the main thread: its length, its outline, and its line for the map. Up to 200,000 points. */
@Stable
internal class RouteShape(val points: List<LatLng>) {
    private val walker = RouteWalker(points)
    val metres: Double = walker.totalMetres
    val box: GeoBox = boxOf(points)!!

    /** The line in parts of equal length, as GeoJSON; none for a single point. See [RouteLayers]. */
    val parts: List<String> = if (points.size < 2) emptyList() else linesOf(ceil(metres / PART_METRES).coerceIn(1.0, MAX_PARTS).toInt())

    private fun linesOf(count: Int): List<String> {
        val cuts = List(count + 1) { metres * it / count }
        return cuts.zipWithNext { from, to ->
            val between = points.subList(walker.placeAt(from).index + 1, walker.placeAt(to).index + 1)
            lineJson(listOf(walker.positionAt(from)) + between + walker.positionAt(to))
        }
    }
}

/** How much of part [index] of [count] lies behind at [fraction] of the way: 0 is none of it, above 1 all of it. */
internal fun passedOfPart(index: Int, count: Int, fraction: Float): Float {
    val passed = fraction * count - index
    // The gradient turns dim at this value, so 1 would leave the very end of the part dim.
    return if (passed >= 1f) 2f else passed.coerceAtLeast(0f)
}

/** The [RouteShape] of [points]; null until it is ready, and for a route too large to be played, which is not drawn either. */
@Composable
internal fun rememberRouteShape(points: List<LatLng>?): RouteShape? {
    // The one before stays until the next is ready: a run plays a copy of the chosen route, and its line must not blink out.
    val shape by produceState<RouteShape?>(null, SameList(points)) {
        value = if (points.isNullOrEmpty() || points.size > RoutePayloadStore.MAX_ROUTE_POINTS) {
            null
        } else {
            withContext(Dispatchers.Default) { RouteShape(points) }
        }
    }
    return shape?.takeIf { points != null }
}

/** Compared by identity: comparing two routes point by point takes too long for the main thread. */
private class SameList(private val points: List<LatLng>?) {
    override fun equals(other: Any?) = other is SameList && other.points === points
    override fun hashCode() = System.identityHashCode(points)
}

/**
 * The route on Home's map (DESIGN.md §6.13): the line, a filled dot where it starts and a ring where it ends. While it is
 * played, [fraction] says how far: the way still to go is dim, the way behind bright. GeoJSON layers over whatever base style
 * is loaded, so a custom style URL keeps them, and the amber-dark rewrite in MapStyleLoader never has to know about them. What
 * moves by itself (the position, the crosshair) is drawn by HomeScreen, not here.
 *
 * A push only moves the edge between bright and dim. The line itself must not change during a run: MapLibre cuts new data into
 * tiles first, and on a slow phone the next push came before that was done, so the bright line stayed far behind. The edge
 * falls on one of 256 steps, hence the parts: a step is at most 20 m up to 80 km.
 *
 * Goes in rememberMapState's content block.
 */
@Composable
internal fun RouteLayers(route: RouteShape?, fraction: Float?) {
    val parts = route?.parts?.takeIf { it.isNotEmpty() } ?: return
    val sources = parts.map { line ->
        key(line) { rememberGeoJsonSource(remember(line) { GeoJsonData.JsonString(line) }) { lineMetrics = true } }
    }
    // Our amber roads look like the route: the dark rim sets it apart.
    sources.forEachIndexed { i, source ->
        RouteLine("stuntloc-route-rim-$i", source, ROUTE_WIDTH + 4.dp)
    }
    sources.forEachIndexed { i, source ->
        val passed = passedOfPart(i, sources.size, fraction ?: 1f)
        val colors = remember(passed) { step(feature.lineProgress(), const(StuntColors.Content), passed to const(RouteAhead)) }
        RouteLine("stuntloc-route-$i", source, ROUTE_WIDTH, colors)
    }
    RouteEnd("stuntloc-route-end", route.points.last(), fill = StuntColors.Background, radius = 6.dp, rim = StuntColors.Content)
    RouteEnd("stuntloc-route-start", route.points.first(), fill = StuntColors.Content, radius = 5.dp, rim = StuntColors.Background)
}

/** Dark, or in [colors]. Those must depend on lineProgress(): with a plain colour there MapLibre refuses the whole style. */
@Composable
private fun RouteLine(id: String, source: GeoJsonSource, width: Dp, colors: Expression<ColorValue>? = null) {
    LineLayer(
        id = id,
        source = source,
        color = const(StuntColors.Background),
        gradient = colors,
        width = const(width),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
}

@Composable
private fun RouteEnd(id: String, at: LatLng, fill: Color, radius: Dp, rim: Color) {
    CircleLayer(
        id = id,
        source = rememberGeoJsonSource(remember(at) { GeoJsonData.JsonString("""{"type":"Point","coordinates":${at.json()}}""") }),
        color = const(fill),
        radius = const(radius),
        strokeColor = const(rim),
        strokeWidth = const(2.dp),
    )
}

/** The locate key and its margin on both sides. */
private val LocateKeyRoom = 64.dp

private val ROUTE_WIDTH = 4.dp

/** The way still to go. Opaque, or the round ends of two parts would show where they overlap. */
private val RouteAhead = lerp(StuntColors.Background, StuntColors.Content, 0.5f)
private const val PART_METRES = 5_000.0
private const val MAX_PARTS = 16.0

/**
 * The map renders into a TextureView, not the default SurfaceView: a SurfaceView punches through the window, so
 * Compose fades, clips and covering pages never reach it (the full-screen map flashing during page changes), and
 * it is black until its first frame. A TextureView is an ordinary layer and is transparent until it draws.
 */
internal val TextureMapUi = MapUiOptions(MapUiOptions.Standard) { renderMode = AndroidRenderMode.Texture }

/**
 * The map's overlay: only the data credit, as one dim amber line in the bottom-left corner of what [insets] leaves free. It
 * replaces MapLibre's default overlay (white pill, logo, scale bar, compass). The credit itself must stay: OSM's ODbL and
 * OpenMapTiles require it on the map (.agents/rules/00-core-invariants.md keeps it intact). It sits on a dark plate, so it
 * never runs through the street names under it (issue #61).
 */
@Composable
internal fun MapOverlayScope.NeonAttribution(mapState: MapState, insets: PaddingValues) {
    AttributionLinks(
        mapState.style.attributions(),
        Modifier
            .align(Alignment.BottomStart)
            .padding(insets)
            // In large type it takes several lines, and would run under the locate key.
            .padding(end = if (LocalDensity.current.fontScale > 1f) LocateKeyRoom else 0.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .clip(PillShape)
            .background(StuntColors.Background.copy(alpha = 0.82f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        textStyle = AttributionTextStyle,
        linkStyles = TextLinkStyles(SpanStyle(color = StuntColors.TextSecondary)),
        // The default keeps each credit on one line and scrolls the rest sideways out of sight: at 2× font only
        // "OpenFreeMap © OpenMapTiles Data" showed. Wrapped, it grows into the map, all of it in view.
        breakWithinAttribution = true,
    )
}

// Text, so not NeonDim: that one is for lines and has 3.9:1 on the plate, under the 4.5:1 small text needs. The system
// face, not UnitStyle: at 12sp the whole credit is about 310dp wide and stays on one line of a 360dp phone; in mono it is 385dp.
private val AttributionTextStyle = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = StuntColors.TextSecondary)

/** GeoJSON is longitude first. */
private fun LatLng.json() = String.format(Locale.ROOT, "[%.7f,%.7f]", lon, lat)


/** Fills [ends] with where the text of every [PASSED_STEP]th point ends. */
private fun lineJson(points: List<LatLng>): String = buildString(points.size * 24 + 48) {
    append("""{"type":"LineString","coordinates":[""")
    points.forEachIndexed { i, point ->
        if (i > 0) append(',')
        append(point.json())
    }
    append("]}")
}
