package dev.stuntloc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.data.MapStyleLoader
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.Settings
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.MenuTile
import dev.stuntloc.ui.components.MenuTiles
import dev.stuntloc.ui.components.ScrambleText
import dev.stuntloc.ui.components.TileIcon
import dev.stuntloc.ui.components.TopStrip
import dev.stuntloc.ui.onboarding.TechDetailScreen
import dev.stuntloc.ui.theme.DisplayStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.style.BaseStyle

/** Everything a screen can ask for. The Activity supplies them, because it owns permissions and the service. */
data class StuntActions(
    val startTarget: () -> Unit,
    val startPoints: (points: List<LatLng>, source: MockSource, speedMps: Double, loop: Boolean) -> Unit,
    val stop: () -> Unit,
    val requestPermission: () -> Unit,
    val openLocationSettings: () -> Unit,
    val openDevOptions: () -> Unit,
    val allowBackground: () -> Unit,
    val setTarget: (LatLng) -> Unit,
    val setRadius: (Double) -> Unit,
    val setMapStyleUrl: (String) -> Unit,
    val setSpeedKmh: (Double) -> Unit,
    val setLoopRoute: (Boolean) -> Unit,
    val rereadWarning: () -> Unit,
)

/** Home is the hub; every other page is one step away from it and goes back to it (DESIGN.md §6.11). */
private enum class Dest(val label: Int) {
    Home(R.string.tab_home),
    Picker(R.string.tab_picker),
    Route(R.string.tab_route),
    Scenario(R.string.tab_scenario),
    Settings(R.string.settings),
}

/**
 * The app shell, hub-and-spoke (DESIGN.md §6.11): Home carries the menu tiles; each sub-page has a [TopStrip] with
 * the breadcrumb and the push status, and Back always returns Home. The technical page is an overlay over
 * everything, which Back closes first.
 *
 * Plain state instead of navigation-compose: five pages, one level deep, no deep links.
 *
 * The map lives here rather than in the picker: its style is fetched (and rewritten, see MapStyleLoader) as soon as
 * the app opens, and the MapState is created the first time the picker is shown and then kept, so leaving and
 * re-entering the picker does not rebuild the map.
 */
@Composable
fun StuntApp(
    state: MockState,
    settings: Settings,
    backgroundRestricted: Boolean,
    actions: StuntActions,
    modifier: Modifier = Modifier,
) {
    var dest by rememberSaveable { mutableStateOf(Dest.Home) }
    var showTech by rememberSaveable { mutableStateOf(false) }
    var pickerVisited by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(dest) { if (dest == Dest.Picker) pickerVisited = true }

    val context = LocalContext.current
    val placeSearch = remember { PlaceSearch(context.applicationContext) }

    // Prefetched at startup so the first visit to the picker does not wait for it.
    val style by produceState<Result<String>?>(null, settings.mapStyleUrl) {
        value = MapStyleLoader.load(settings.mapStyleUrl)
    }
    val mapState: MapState? = style?.takeIf { pickerVisited }?.let { result ->
        key(result) {
            rememberMapState(
                // Rewrite failed: load the original style rather than show no map at all.
                baseStyle = result.fold({ BaseStyle.Json(it) }, { BaseStyle.Uri(settings.mapStyleUrl) }),
                initialCameraPosition = cameraAt(settings.target),
            )
        }
    }

    BackHandler(enabled = showTech || dest != Dest.Home) {
        if (showTech) showTech = false else dest = Dest.Home
    }
    val home = { dest = Dest.Home }
    val slidePx = with(LocalDensity.current) { 12.dp.roundToPx() }

    Box(modifier.fillMaxSize().background(StuntColors.Background)) {
        AnimatedContent(
            targetState = dest,
            // §6.11.4: the old page fades out on dark in 120ms, the new one fades in after it and slides 12dp.
            transitionSpec = {
                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (fadeIn(tween(200, delayMillis = 120)) + slideInHorizontally(tween(200, delayMillis = 120)) { dir * slidePx }) togetherWith
                    fadeOut(tween(120))
            },
            modifier = Modifier.fillMaxSize(),
            label = "page",
        ) { d ->
            Column(Modifier.fillMaxSize()) {
                if (d == Dest.Home) Header() else TopStrip(stringResource(d.label), state, onHome = home)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (d) {
                        Dest.Home -> HomeScreen(
                            state = state,
                            onStart = actions.startTarget,
                            onStop = actions.stop,
                            onRequestPermission = actions.requestPermission,
                            onOpenLocationSettings = actions.openLocationSettings,
                            onOpenDevOptions = actions.openDevOptions,
                            backgroundRestricted = backgroundRestricted,
                            onAllowBackground = actions.allowBackground,
                        )
                        Dest.Picker -> PickerScreen(
                            settings = settings,
                            mapState = mapState,
                            placeSearch = placeSearch,
                            onSetTarget = actions.setTarget,
                        )
                        Dest.Route -> RouteScreen(
                            settings = settings,
                            onSpeedChange = actions.setSpeedKmh,
                            onLoopChange = actions.setLoopRoute,
                            onStart = { points, speedMps, loop ->
                                actions.startPoints(points, MockSource.Route, speedMps, loop)
                                dest = Dest.Home
                            },
                        )
                        Dest.Scenario -> ScenarioScreen(
                            settings = settings,
                            onRadiusChange = actions.setRadius,
                            onPush = { point -> actions.startPoints(listOf(point), MockSource.Scenario, 0.0, false) },
                        )
                        Dest.Settings -> SettingsScreen(
                            settings = settings,
                            onSaveMapStyle = actions.setMapStyleUrl,
                            onTech = { showTech = true },
                            onRereadWarning = {
                                dest = Dest.Home
                                actions.rereadWarning()
                            },
                        )
                    }
                }
                if (d == Dest.Home) {
                    MenuTiles(
                        listOf(Dest.Picker to TileIcon.Picker, Dest.Route to TileIcon.Route, Dest.Scenario to TileIcon.Scenario, Dest.Settings to TileIcon.Settings)
                            .map { (target, icon) -> MenuTile(stringResource(target.label), icon) { dest = target } },
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                    )
                }
            }
        }

        if (showTech) TechDetailScreen(onClose = { showTech = false })
    }
}

@Composable
private fun Header() {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 6.dp)) {
        ScrambleText("STUNTLOC", style = DisplayStyle, color = StuntColors.TextPrimary)
        Text("OPS-ST.01  //  替身", style = UnitStyle, color = StuntColors.TextSecondary)
    }
}
