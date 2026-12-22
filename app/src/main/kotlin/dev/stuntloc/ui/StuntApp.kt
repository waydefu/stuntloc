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
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.MockStateHolder
import dev.stuntloc.ui.components.SubpageBottomBar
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
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.style.BaseStyle

/** Everything a screen can ask for. The Activity supplies them, because it owns permissions and the service. */
data class StuntActions(
    /** Pushes this point and makes it the target; the name it was found by goes with it into the recent places. */
    val startTarget: (LatLng, String) -> Unit,
    val startPoints: (points: List<LatLng>, source: MockSource, speedMps: Double, loop: Boolean, label: String?) -> Unit,
    val startRoute: (RouteStart) -> Unit,
    val stop: () -> Unit,
    /** Fixes the location-permission gate: the system dialog, or the app's settings once it will not show. */
    val requestPermission: () -> Unit,
    val openLocationSettings: () -> Unit,
    val openDevOptions: () -> Unit,
    val allowBackground: () -> Unit,
    val allowNotifications: () -> Unit,
    /** Makes a point the target without pushing it: the centre of a geofence test. */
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

/** Home does everything; the settings are one step away and go back to it (DESIGN.md §6.13). */
private enum class Dest { Home, Settings }

/** Map style load lifecycle. */
sealed interface StyleState {
    data object Loading : StyleState
    data class Ready(val json: String) : StyleState
    data class Failed(val message: String) : StyleState
}

/**
 * The app shell: Home, which is the map and everything done on it, and the settings page with a [TopStrip] that carries the
 * push status. Back always returns Home. The technical page is an overlay over everything, which Back closes first.
 *
 * Plain state instead of navigation-compose: two pages, no deep links.
 *
 * The map lives here rather than in Home: the style is fetched (and rewritten, see MapStyleLoader) as soon as the app opens,
 * and the map stays as it is while the settings are open.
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
    val ui = rememberHomeUi()
    // Here rather than in Home: coming back from the settings is not the start of a run.
    val run = state.isRun()
    LaunchedEffect(run) {
        if (run) {
            ui.following = true
            ui.searching = false
        }
    }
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
            ui.searching = false
            dest = Dest.Home
        }
    }

    var lastImportedRouteFile by rememberSaveable { mutableStateOf<String?>(null) }
    val routeDraft by RouteDraftStore.state.collectAsStateWithLifecycle()
    LaunchedEffect(routeDraft.loadedFileName) {
        routeDraft.loadedFileName?.let { lastImportedRouteFile = it }
    }
    val reducedMotion = rememberReducedMotion()

    val context = LocalContext.current
    val placeSearch = remember { PlaceSearch(context.applicationContext) }

    // Prefetched at startup so Home does not wait for it.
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
    // draft, which may already hold another file (issue #42).
    val activeRoute by MockStateHolder.activeRoute.collectAsStateWithLifecycle()
    val running = state as? MockState.Running
    // The route on the map: the one that plays, or before that the one 開始 would play.
    val chosenTrack = routeDraft.tracks.getOrNull(routeDraft.selectedIndex)?.track
    val chosenPoints = remember(chosenTrack) { chosenTrack?.positions }
    val route = rememberRouteShape(
        when {
            running != null -> activeRoute?.points?.takeIf { running.source == MockSource.Route }
            ui.tab == HomeTab.Route -> chosenPoints
            else -> null
        },
    )
    val routeFraction = running?.takeIf { it.source == MockSource.Route }?.let { if (it.routeCompleted) 1f else it.routeFraction ?: 0f }

    // Our route goes over the rewritten amber-dark base style (which keeps roads, place labels, poi_transit and OSM
    // attribution). Never fall back to BaseStyle.Uri(url) so cleartext/oversize guards hold.
    val readyStyle = (styleState as? StyleState.Ready)?.json
    // The map stays composed under the pages. What moves by itself is HomeScreen's overlay, not a map layer, so a hidden
    // map is not re-rendered on every push of a fixed point.
    var homeInsets by remember { mutableStateOf(PaddingValues()) }
    val homeMap: MapState? = readyStyle?.let { json ->
        key(settings.mapStyleUrl, json) {
            rememberMapState(
                baseStyle = BaseStyle.Json(json),
                initialCameraPosition = cameraAt(running?.current ?: ui.point(settings)),
            ) { RouteLayers(route, routeFraction) }
        }
    }

    BackHandler(enabled = topSubOverlay != null || aboutSnapshot.isVisible || dest != Dest.Home || ui.searching) {
        when {
            topSubOverlay != null -> popOverlay()
            aboutSnapshot.isVisible -> aboutController.dismiss()
            dest != Dest.Home -> dest = Dest.Home
            else -> ui.searching = false
        }
    }
    val home = { dest = Dest.Home }
    val anyOverlayOpen = topSubOverlay != null || aboutSnapshot.isVisible
    val slidePx = with(LocalDensity.current) { 12.dp.roundToPx() }

    Box(modifier.fillMaxSize().background(StuntColors.Background)) {
        // Under every page and kept composed, so the map renderer survives page changes (see HomeMapLayer).
        homeMap?.let {
            HomeMapLayer(
                it,
                homeInsets,
                active = dest == Dest.Home && !anyOverlayOpen && !ui.searching,
                onTap = { at ->
                    if (!run && ui.tab != HomeTab.Route) {
                        if (ui.tab == HomeTab.Fence && state.gateLabelRes() != null) actions.cancelGate()
                        ui.place(at, "", if (ui.tab == HomeTab.Fence) MockState.Idle else state, settings, actions.setTarget)
                    }
                },
            )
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
                        else -> (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { slidePx }) togetherWith
                            ExitTransition.KeepUntilTransitionsFinished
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
                    settings = settings,
                    actions = actions,
                    ui = ui,
                    placeSearch = placeSearch,
                    onOpenSettings = { dest = Dest.Settings },
                    mapState = homeMap,
                    styleError = (styleState as? StyleState.Failed)?.message,
                    onRetryStyle = { MapStyleLoader.invalidateCache(settings.mapStyleUrl); retryTick++ },
                    route = route,
                    activeRoute = activeRoute,
                    writes = settingsWriteStatus,
                    retryableWrites = retryableWrites,
                    backgroundRestricted = backgroundRestricted,
                    notificationMissing = notificationMissing,
                    permissionHelp = permissionHelp,
                    cleanupConfirmedAtMs = cleanupConfirmedAtMs,
                    lastImportedRouteFile = lastImportedRouteFile,
                    animationsActive = !anyOverlayOpen,
                    onMapInsets = { homeInsets = it },
                )
                return@AnimatedContent
            }
            // Opaque: Home's map is underneath.
            Column(Modifier.fillMaxSize().background(StuntColors.Background)) {
                TopStrip(stringResource(R.string.settings), state, onHome = home, animationsActive = !anyOverlayOpen)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    SettingsScreen(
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
