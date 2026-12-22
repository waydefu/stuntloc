package dev.stuntloc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.StuntColors
import java.util.Locale
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.AndroidRenderMode
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.overlay.AttributionLinks
import org.maplibre.compose.overlay.MapOverlayScope
import org.maplibre.compose.overlay.attributions
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource

/**
 * Our own content on the map, in amber (DESIGN.md §6.12): the route as a line, and points (target or current
 * position) as dots with a dark rim. Drawn as GeoJSON layers over whatever base style is loaded, so a custom style
 * URL keeps them, and the amber-dark rewrite in MapStyleLoader never has to know about them.
 *
 * Goes in rememberMapState's content block.
 */
@Composable
internal fun AmberLayers(points: List<LatLng>, route: List<LatLng>?) {
    if (route != null && route.size >= 2) {
        val data = remember(route) { GeoJsonData.JsonString(lineJson(route)) }
        val source = rememberGeoJsonSource(data)
        LineLayer(id = "stuntloc-route", source = source, color = const(StuntColors.Content), width = const(3.dp))
    }
    if (points.isNotEmpty()) {
        val data = remember(points) { GeoJsonData.JsonString(pointsJson(points)) }
        val source = rememberGeoJsonSource(data)
        CircleLayer(
            id = "stuntloc-points",
            source = source,
            color = const(StuntColors.Content),
            radius = const(6.dp),
            strokeColor = const(StuntColors.Background),
            strokeWidth = const(2.dp),
        )
    }
}

/**
 * Both maps render into a TextureView, not the default SurfaceView: a SurfaceView punches through the window, so
 * Compose fades, clips and covering pages never reach it (the full-screen map flashing during page changes), and
 * it is black until its first frame. A TextureView is an ordinary layer and is transparent until it draws.
 */
internal val TextureMapUi = MapUiOptions(MapUiOptions.Standard) { renderMode = AndroidRenderMode.Texture }

/**
 * The map's overlay: only the data credit, as one dim amber line in the bottom-left corner above [insets], or
 * the top-left one below them when [atTop]. It replaces MapLibre's default overlay (white pill, logo, scale bar, compass).
 * The credit itself must stay: OSM's ODbL and
 * OpenMapTiles require it on the map (.agents/rules/00-core-invariants.md keeps it intact). It sits on a dark plate,
 * like the picker's map tag, so it never runs through the street names under it (issue #61).
 */
@Composable
internal fun MapOverlayScope.NeonAttribution(mapState: MapState, insets: PaddingValues = PaddingValues(), atTop: Boolean = false) {
    AttributionLinks(
        mapState.style.attributions(),
        Modifier
            .align(if (atTop) Alignment.TopStart else Alignment.BottomStart)
            .padding(insets)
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

private fun lineJson(route: List<LatLng>) =
    """{"type":"LineString","coordinates":[${route.joinToString(",") { it.json() }}]}"""

private fun pointsJson(points: List<LatLng>) =
    """{"type":"MultiPoint","coordinates":[${points.joinToString(",") { it.json() }}]}"""
