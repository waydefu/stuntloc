package dev.stuntloc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stuntloc.R
import dev.stuntloc.data.MapStyleLoader
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsField
import dev.stuntloc.data.SettingsWriteStatus
import dev.stuntloc.data.WritePhase
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.MockStateHolder
import dev.stuntloc.ui.components.MenuTile
import dev.stuntloc.ui.components.SubpageBottomBar
import dev.stuntloc.ui.components.TileIcon
import dev.stuntloc.ui.components.TopStrip
import dev.stuntloc.ui.onboarding.AboutOverlay
import dev.stuntloc.ui.onboarding.AboutSessionController
import dev.stuntloc.ui.onboarding.AboutSessionStore
import dev.stuntloc.ui.onboarding.FullNoticeScreen
import dev.stuntloc.ui.onboarding.LicenseScreen
import dev.stuntloc.ui.onboarding.TechDetailScreen
import dev.stuntloc.ui.onboarding.UsageNoticeScreen
import dev.stuntloc.ui.theme.GlowLevel
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.style.BaseStyle

/** Everything a screen can ask for. The Activity supplies them, because it owns permissions and the service. */
data class StuntActions(
    val startTarget: () -> Unit,
    val startPoints: (points: List<LatLng>, source: MockSource, speedMps: Double, loop: Boolean, label: String?) -> Unit,
    val startRoute: (RouteStart) -> Unit,
    val stop: () -> Unit,
    /** Fixes the location-permission gate: the system dialog, or the app's settings once it will not show. */
    val requestPermission: () -> Unit,
    val openLocationSettings: () -> Unit,
    val openDevOptions: () -> Unit,
    val allowBackground: () -> Unit,
    val allowNotifications: () -> Unit,
    /** The point and the name it was picked by; the name goes with it into the recent places. */
    val setTarget: (LatLng, String) -> String,
    val setRadius: (Double) -> String,
    val setMapStyleUrl: (String) -> String,
    val setGlowLevel: (GlowLevel) -> Unit,
    val setSpeedKmh: (Double) -> Unit,
    val setLoopRoute: (Boolean) -> Unit,
    val retryFailedWrites: () -> Unit = {},
    /** Drops the push waiting on a gate, so fixing the gate later does not start it (issue #44). */
    val cancelGate: () -> Unit = {},
    val saveAboutCopyBag: (serialized: String) -> Unit,
    val saveFavourite: (LatLng, String) -> Unit = { _, _ -> },
    val deleteFavourite: (LatLng) -> Unit = {},
    val clearRecents: () -> Unit = {},
)

private enum class ConsoleSubOverlay {
    NoticeReadOnly,
    FullNotice,
    TechDetail,
    License,
}

/** Home is the hub; every other page is one step away from it and goes back to it (DESIGN.md §6.11). */
private enum class Dest(val label: Int) {
    Home(R.string.tab_home),
    Picker(R.string.tab_picker),
    Route(R.string.tab_route),
    Scenario(R.string.tab_scenario),
    Settings(R.string.settings),
}

/** Map style load lifecycle for Home and Picker. */
sealed interface StyleState {
    data object Loading : StyleState
    data class Ready(val json: String) : StyleState
    data class Failed(val message: String) : StyleState
}

/**
 * The app shell, hub-and-spoke (DESIGN.md §6.11): Home carries the menu tiles; each sub-page has a [TopStrip] with
 * the breadcrumb and the push status, and Back always returns Home. The technical page is an overlay over
 * everything, which Back closes first.
 *
 * Plain state instead of navigation-compose: five pages, one level deep, no deep links.
 *
 * The maps live here rather than in the pages: the style is fetched (and rewritten, see MapStyleLoader) as soon as
 * the app opens; Home's map state exists from then on, the picker's from a visit until [PICKER_MAP_KEEP_MS] after it, so
 * stepping out of the picker and back does not rebuild its map.
 */
@Composable
fun StuntApp(
    state: MockState,
    settings: Settings,
    backgroundRestricted: Boolean,
    notificationMissing: Boolean,
    permissionHelp: PermissionHelp = PermissionHelp.Ask,
    actions: StuntActions,
    modifier: Modifier = Modifier,
    settingsWriteStatus: SettingsWriteStatus = SettingsWriteStatus(),
    /** Fields whose failed write a retry can resubmit (see RequestedSettings.retryable). */
    retryableWrites: Set<SettingsField> = emptySet(),
    aboutController: AboutSessionController = AboutSessionStore.controller,
    cleanupConfirmedAtMs: Long = 0L,
    /** Goes up each time Home is asked for from outside (the Quick Settings tile). */
    homeRequests: Int = 0,
) {
    var dest by rememberSaveable { mutableStateOf(Dest.Home) }
    val go = { to: Dest -> dest = to }
    var overlayStack by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val topSubOverlay = overlayStack.lastOrNull()?.let { name ->
        ConsoleSubOverlay.entries.firstOrNull { it.name == name }
    }
    val pushOverlay = { overlay: ConsoleSubOverlay -> overlayStack = overlayStack + overlay.name }
    val popOverlay = { if (overlayStack.isNotEmpty()) overlayStack = overlayStack.dropLast(1) }

    val aboutSnapshot by aboutController.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        val action = aboutController.onConsoleReady(state, settings.aboutCopyBagRaw)
        if (action != null) {
            actions.saveAboutCopyBag(action.serializedBag)
        }
    }

    LaunchedEffect(homeRequests) {
        if (homeRequests > 0) {
            overlayStack = emptyList()
            aboutController.dismiss()
            go(Dest.Home)
        }
    }

    // The picker's map holds GPU buffers and decoded tiles of its own (see PICKER_MAP_KEEP_MS).
    var pickerMapAlive by remember { mutableStateOf(dest == Dest.Picker) }
    var lastImportedRouteFile by rememberSaveable { mutableStateOf<String?>(null) }
    val routeDraft by RouteDraftStore.state.collectAsStateWithLifecycle()
    LaunchedEffect(routeDraft.loadedFileName) {
        routeDraft.loadedFileName?.let { lastImportedRouteFile = it }
    }
    LaunchedEffect(dest) {
        if (dest == Dest.Picker) {
            pickerMapAlive = true
        } else if (pickerMapAlive) {
            delay(PICKER_MAP_KEEP_MS)
            pickerMapAlive = false
        }
    }
    val reducedMotion = rememberReducedMotion()

    val context = LocalContext.current
    val placeSearch = remember { PlaceSearch(context.applicationContext) }

    // Prefetched at startup so the first visit to the picker does not wait for it.
    // Reset to Loading immediately on URL or retry changes so a stale map is never kept across style switches.
    var retryTick by remember { mutableIntStateOf(0) }
    // A new composition identity starts with Loading, rather than exposing a stale Ready
    // from produceState's remembered value before the replacement coroutine starts.
    val styleState by key(settings.mapStyleUrl, retryTick) {
        produceState<StyleState>(StyleState.Loading) {
            value = MapStyleLoader.load(settings.mapStyleUrl).fold(
                onSuccess = { StyleState.Ready(it) },
                onFailure = { StyleState.Failed(it.message ?: it.javaClass.simpleName) },
            )
        }
    }
    // The route the current run plays, kept by the run itself: it survives Activity recreation and is not the
    // route page's draft, which may already hold another file (issue #42).
    val activeRoute by MockStateHolder.activeRoute.collectAsStateWithLifecycle()
    val running = state as? MockState.Running
    val shownRoute = activeRoute?.points?.takeIf { running?.source == MockSource.Route }

    // Two maps: Home's (no gestures, always there) and the picker's (created on a visit, dropped a while after it). Both
    // draw our amber layers over the rewritten amber-dark base style (which keeps roads, place labels,
    // poi_transit and OSM attribution). Never fall back to BaseStyle.Uri(url) so cleartext/oversize guards hold.
    val readyStyle = (styleState as? StyleState.Ready)?.json
    // Home's map stays composed under the pages. Its dot is HomeScreen's overlay (it pulses), not a map layer, so a
    // hidden map is not re-rendered on every push.
    var homeInsets by remember { mutableStateOf(PaddingValues()) }
    val homeMap: MapState? = readyStyle?.let { json ->
        key(settings.mapStyleUrl, json) {
            rememberMapState(
                baseStyle = BaseStyle.Json(json),
                initialCameraPosition = cameraAt(running?.current ?: settings.target),
            ) { AmberLayers(emptyList(), shownRoute) }
        }
    }
    val mapState: MapState? = readyStyle?.takeIf { pickerMapAlive }?.let { json ->
        key(settings.mapStyleUrl, json) {
            rememberMapState(
                baseStyle = BaseStyle.Json(json),
                initialCameraPosition = cameraAt(settings.target),
            ) { AmberLayers(listOfNotNull(settings.target, running?.current), shownRoute) }
        }
    }

    BackHandler(enabled = topSubOverlay != null || aboutSnapshot.isVisible || dest != Dest.Home) {
        when {
            topSubOverlay != null -> popOverlay()
            aboutSnapshot.isVisible -> aboutController.dismiss()
            else -> go(Dest.Home)
        }
    }
    val home = { go(Dest.Home) }
    val anyOverlayOpen = topSubOverlay != null || aboutSnapshot.isVisible
    val slidePx = with(LocalDensity.current) { 12.dp.roundToPx() }

    Box(modifier.fillMaxSize().background(StuntColors.Background)) {
        // Under every page and kept composed, so the map renderer survives page changes (see HomeMapLayer).
        homeMap?.let {
            HomeMapLayer(it, homeInsets, active = dest == Dest.Home, onTap = { if (dest == Dest.Home) go(Dest.Picker) })
        }

        AnimatedContent(
            targetState = dest,
            // §6.11.4 motion (fade + 12dp slide), but pages never leave a gap: the incoming page fades in over the outgoing one, which stays until it is covered,
            // and Home slides in *under* a page that fades away. With Home's map living outside the pages, a moment with
            // neither page drawn would show that map full screen.
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    when {
                        // Home is there at once underneath; the page on top fades away.
                        targetState == Dest.Home ->
                            (EnterTransition.None togetherWith fadeOut(tween(180))).apply { targetContentZIndex = -1f }
                        else -> {
                            val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { dir * slidePx }) togetherWith
                                ExitTransition.KeepUntilTransitionsFinished
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .then(if (anyOverlayOpen) Modifier.semantics { hideFromAccessibility() } else Modifier),
            label = "page",
        ) { d ->
            if (d == Dest.Home) {
                HomeScreen(
                    state = state,
                    cleanupConfirmedAtMs = cleanupConfirmedAtMs,
                    // 開始 is pressed here, so a target that did not save is reported here too (issue #41).
                    targetWriteFailed = SettingsField.Target in settingsWriteStatus.failures,
                    onRetryWrite = actions.retryFailedWrites.takeIf { SettingsField.Target in retryableWrites },
                    target = settings.target,
                    mapState = homeMap,
                    onOpenPicker = { go(Dest.Picker) },
                    onStart = actions.startTarget,
                    onStop = actions.stop,
                    onRequestPermission = actions.requestPermission,
                    onOpenLocationSettings = actions.openLocationSettings,
                    onOpenDevOptions = actions.openDevOptions,
                    backgroundRestricted = backgroundRestricted,
                    onAllowBackground = actions.allowBackground,
                    notificationMissing = notificationMissing,
                    permissionHelp = permissionHelp,
                    onCancelGate = actions.cancelGate,
                    onAllowNotifications = actions.allowNotifications,
                    styleError = (styleState as? StyleState.Failed)?.message,
                    onRetryStyle = { MapStyleLoader.invalidateCache(settings.mapStyleUrl); retryTick++ },
                    animationsActive = !anyOverlayOpen,
                    onMapInsets = { homeInsets = it },
                    keys = listOf(Dest.Picker to TileIcon.Picker, Dest.Route to TileIcon.Route, Dest.Scenario to TileIcon.Scenario, Dest.Settings to TileIcon.Settings)
                        .map { (target, icon) -> MenuTile(stringResource(target.label), icon) { go(target) } },
                )
                return@AnimatedContent
            }
            // Opaque: Home's map is underneath every page.
            Column(Modifier.fillMaxSize().background(StuntColors.Background)) {
                TopStrip(stringResource(d.label), state, onHome = home, animationsActive = !anyOverlayOpen)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (d) {
                        Dest.Home -> Unit
                        Dest.Picker -> PickerScreen(
                            settings = settings,
                            mapState = mapState,
                            placeSearch = placeSearch,
                            onSetTarget = actions.setTarget,
                            targetWrite = settingsWriteStatus[SettingsField.Target],
                            onRetryWrite = actions.retryFailedWrites.takeIf { SettingsField.Target in retryableWrites },
                            styleState = styleState,
                            onRetryStyle = { MapStyleLoader.invalidateCache(settings.mapStyleUrl); retryTick++ },
                            onOpenSettings = { go(Dest.Settings) },
                            onSaveFavourite = actions.saveFavourite,
                            onDeleteFavourite = actions.deleteFavourite,
                            onClearRecents = actions.clearRecents,
                            placesWriteFailed = SettingsField.Places in settingsWriteStatus.failures,
                            animationsActive = !anyOverlayOpen,
                        )
                        Dest.Route -> RouteScreen(
                            state = state,
                            settings = settings,
                            onSpeedChange = actions.setSpeedKmh,
                            onLoopChange = actions.setLoopRoute,
                            onStart = { route ->
                                actions.startRoute(route)
                                go(Dest.Home)
                            },
                            activeRoute = activeRoute,
                            onStop = actions.stop,
                            lastImportedRouteFile = lastImportedRouteFile,
                            playbackWriteError = SettingsField.Speed in settingsWriteStatus.failures || SettingsField.Loop in settingsWriteStatus.failures,
                            playbackWritePending = settingsWriteStatus[SettingsField.Speed]?.phase == WritePhase.Pending || settingsWriteStatus[SettingsField.Loop]?.phase == WritePhase.Pending,
                            onRetryWrite = actions.retryFailedWrites.takeIf {
                                SettingsField.Speed in retryableWrites || SettingsField.Loop in retryableWrites
                            },
                        )
                        Dest.Scenario -> ScenarioScreen(
                            state = state,
                            settings = settings,
                            onRadiusChange = actions.setRadius,
                            onPush = { point -> actions.startPoints(listOf(point), MockSource.Scenario, 0.0, false, null) },
                            radiusWrite = settingsWriteStatus[SettingsField.Radius],
                            writeSessionId = settingsWriteStatus.sessionId,
                        )
                        Dest.Settings -> SettingsScreen(
                            settings = settings,
                            onSaveMapStyle = actions.setMapStyleUrl,
                            onGlowLevel = actions.setGlowLevel,
                            onAbout = {
                                val serialized = aboutController.openManual(settings.aboutCopyBagRaw)
                                actions.saveAboutCopyBag(serialized)
                            },
                            onRereadWarning = { pushOverlay(ConsoleSubOverlay.NoticeReadOnly) },
                            onTech = { pushOverlay(ConsoleSubOverlay.TechDetail) },
                            onLicense = { pushOverlay(ConsoleSubOverlay.License) },
                            mapStyleWrite = settingsWriteStatus[SettingsField.MapStyle],
                            writeSessionId = settingsWriteStatus.sessionId,
                            glowWrite = settingsWriteStatus[SettingsField.Glow],
                        )
                    }
                }
                SubpageBottomBar(state = state, onHome = home, onStop = actions.stop)
            }
        }

        if (aboutSnapshot.isVisible) {
            AboutOverlay(
                draw = aboutSnapshot.activeDraw,
                persistFailed = aboutSnapshot.lastPersistFailed,
                onDismiss = { aboutController.dismiss() },
                onOpenFullNotice = { pushOverlay(ConsoleSubOverlay.FullNotice) },
                onOpenTech = { pushOverlay(ConsoleSubOverlay.TechDetail) },
                onOpenLicense = { pushOverlay(ConsoleSubOverlay.License) },
                modifier = if (topSubOverlay != null) Modifier.semantics { hideFromAccessibility() } else Modifier,
                state = state,
                onStop = actions.stop,
            )
        }

        when (topSubOverlay) {
            ConsoleSubOverlay.NoticeReadOnly -> UsageNoticeScreen(
                onAccept = popOverlay,
                onOpenFullNotice = { pushOverlay(ConsoleSubOverlay.FullNotice) },
                onOpenTech = { pushOverlay(ConsoleSubOverlay.TechDetail) },
                readOnlyMode = true,
                state = state,
                onStop = actions.stop,
                onCloseReadOnly = popOverlay,
            )
            ConsoleSubOverlay.FullNotice -> FullNoticeScreen(
                onClose = popOverlay,
                state = state,
                onStop = actions.stop,
            )
            ConsoleSubOverlay.TechDetail -> TechDetailScreen(
                onClose = popOverlay,
                state = state,
                onStop = actions.stop,
                onOpenLicense = { pushOverlay(ConsoleSubOverlay.License) },
            )
            ConsoleSubOverlay.License -> LicenseScreen(
                onClose = popOverlay,
                state = state,
                onStop = actions.stop,
            )
            null -> Unit
        }
    }
}

/**
 * How long the picker's map outlives a visit: long enough to look at Home and step back in, short enough that a run left
 * pushing for hours does not carry a second map (DESIGN.md §7 has the measurement).
 */
private const val PICKER_MAP_KEEP_MS = 30_000L
