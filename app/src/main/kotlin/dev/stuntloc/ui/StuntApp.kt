package dev.stuntloc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.data.MapStyleLoader
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.Settings
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.ScrambleText
import dev.stuntloc.ui.onboarding.TechDetailScreen
import dev.stuntloc.ui.theme.DisplayStyle
import dev.stuntloc.ui.theme.ReadoutStyle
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

private enum class Tab(val label: Int) {
    Home(R.string.tab_home),
    Picker(R.string.tab_picker),
    Route(R.string.tab_route),
    Scenario(R.string.tab_scenario),
}

/**
 * The app shell: header, one of four tabs, and the tab bar.
 *
 * Plain tab state instead of navigation-compose: four parallel pages with no deep links or back stack. Settings and
 * the technical page are overlays that Back closes.
 *
 * The map lives here rather than in the picker: its style is fetched (and rewritten, see MapStyleLoader) as soon as
 * the app opens, and the MapState is created the first time the picker is shown and then kept, so switching tabs
 * does not rebuild the map.
 */
@Composable
fun StuntApp(
    state: MockState,
    settings: Settings,
    backgroundRestricted: Boolean,
    actions: StuntActions,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showTech by rememberSaveable { mutableStateOf(false) }
    var pickerVisited by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tab) { if (tab == Tab.Picker) pickerVisited = true }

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

    BackHandler(enabled = showTech || showSettings) {
        if (showTech) showTech = false else showSettings = false
    }

    Box(modifier.fillMaxSize().background(StuntColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            Header(onSettings = { showSettings = true })

            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { dir * it / 14 }) togetherWith
                        (fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { -dir * it / 14 })
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "tab",
            ) { t ->
                when (t) {
                    Tab.Home -> HomeScreen(
                        state = state,
                        onStart = actions.startTarget,
                        onStop = actions.stop,
                        onRequestPermission = actions.requestPermission,
                        onOpenLocationSettings = actions.openLocationSettings,
                        onOpenDevOptions = actions.openDevOptions,
                        backgroundRestricted = backgroundRestricted,
                        onAllowBackground = actions.allowBackground,
                    )
                    Tab.Picker -> PickerScreen(
                        settings = settings,
                        mapState = mapState,
                        placeSearch = placeSearch,
                        onSetTarget = actions.setTarget,
                    )
                    Tab.Route -> RouteScreen(
                        settings = settings,
                        onSpeedChange = actions.setSpeedKmh,
                        onLoopChange = actions.setLoopRoute,
                        onStart = { points, speedMps, loop ->
                            actions.startPoints(points, MockSource.Route, speedMps, loop)
                            tab = Tab.Home
                        },
                    )
                    Tab.Scenario -> ScenarioScreen(
                        settings = settings,
                        onRadiusChange = actions.setRadius,
                        onPush = { point -> actions.startPoints(listOf(point), MockSource.Scenario, 0.0, false) },
                    )
                }
            }

            TabBar(current = tab, onSelect = { tab = it })
        }

        if (showSettings) {
            SettingsScreen(
                settings = settings,
                onSaveMapStyle = actions.setMapStyleUrl,
                onTech = { showTech = true },
                onRereadWarning = {
                    showSettings = false
                    actions.rereadWarning()
                },
                onClose = { showSettings = false },
            )
        }
        if (showTech) TechDetailScreen(onClose = { showTech = false })
    }
}

@Composable
private fun Header(onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            ScrambleText("STUNTLOC", style = DisplayStyle, color = StuntColors.TextPrimary)
            Text("OPS-ST.01  //  替身", style = UnitStyle, color = StuntColors.TextSecondary)
        }
        Box(Modifier.width(120.dp)) {
            EfButton(stringResource(R.string.settings), onClick = onSettings)
        }
    }
}

/**
 * Tabs with a yellow indicator that springs to the selected one. The indicator position is an animated State read
 * only in drawBehind, so it slides without recomposing the bar.
 */
@Composable
private fun TabBar(current: Tab, onSelect: (Tab) -> Unit) {
    val pos = animateFloatAsState(
        targetValue = current.ordinal.toFloat(),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "tabIndicator",
    )
    Row(
        Modifier.fillMaxWidth().background(StuntColors.Surface).drawBehind {
            val w = size.width / Tab.entries.size
            drawLine(StuntColors.GridLine, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            drawRect(
                StuntColors.Brand,
                topLeft = Offset(pos.value * w + w * 0.18f, 0f),
                size = Size(w * 0.64f, 3.dp.toPx()),
            )
        },
    ) {
        Tab.entries.forEach { t ->
            val selected = t == current
            Column(
                Modifier.weight(1f).clickable { onSelect(t) }.padding(top = 10.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "%02d".format(t.ordinal + 1),
                    style = UnitStyle,
                    color = if (selected) StuntColors.Brand else StuntColors.GridLine,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(t.label),
                    style = ReadoutStyle,
                    color = if (selected) StuntColors.TextPrimary else StuntColors.TextSecondary,
                )
            }
        }
    }
}
