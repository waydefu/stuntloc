package dev.stuntloc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stuntloc.R
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.SavedPlaces
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsField
import dev.stuntloc.data.SettingsWriteStatus
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.Scenario
import dev.stuntloc.geo.scenarios
import dev.stuntloc.mock.ActiveRoute
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.EfSegmented
import dev.stuntloc.ui.components.Glyph
import dev.stuntloc.ui.components.GlyphKey
import dev.stuntloc.ui.components.Segment
import dev.stuntloc.ui.components.blockOverlayTouch
import dev.stuntloc.ui.theme.MainKeyBottom
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StopKeyGap
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.rememberIsResumed
import dev.stuntloc.ui.theme.rememberMonotonicElapsedMs
import dev.stuntloc.ui.theme.rememberReducedMotion
import dev.stuntloc.ui.theme.rememberRunningMotion
import org.maplibre.compose.map.MapState
import org.maplibre.spatialk.geojson.Position



/**
 * The home screen (DESIGN.md §6.13): the whole tool on one map. Choosing: the search box and the saved places over the map,
 * a crosshair in the middle of it, and under it the sheet with the three things that can be pushed (a point, a route, a
 * geofence test) and one key that starts what is shown. Running: the search and the tabs make room for the state, the mock
 * flag, what is pushed, and the same key, which now stops it.
 *
 * The map is [HomeMapLayer], drawn by the app shell under every page; this draws over it and tells it, through
 * [onMapInsets], what stays free. On a phone on its side the sheet stands beside the map. The sheet scrolls when it must; the
 * key under it never does, so start and stop never leave the screen.
 *
 * Motion (§6.8): the pulse and the push meter read their values in draw lambdas, and run only while running,
 * RESUMED and not covered by an overlay. Reduced motion drops the pulse.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeScreen(
    state: MockState,
    settings: Settings,
    actions: StuntActions,
    ui: HomeUi,
    placeSearch: PlaceSearch,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    mapState: MapState? = null,
    styleError: String? = null,
    onRetryStyle: () -> Unit = {},
    /** The route on the map: the chosen one, or the one the run plays. */
    route: RouteShape? = null,
    activeRoute: ActiveRoute? = null,
    writes: SettingsWriteStatus = SettingsWriteStatus(),
    /** Fields whose failed write a retry can resubmit (see RequestedSettings.retryable). */
    retryableWrites: Set<SettingsField> = emptySet(),
    backgroundRestricted: Boolean = false,
    notificationMissing: Boolean = false,
    permissionHelp: PermissionHelp = PermissionHelp.Ask,
    cleanupConfirmedAtMs: Long = 0L,
    lastImportedRouteFile: String? = null,
    animationsActive: Boolean = true,
    onMapInsets: (PaddingValues) -> Unit = {},
) {
    val running = state as? MockState.Running
    val run = state.isRun()
    val cleanupConfirmed = rememberCleanupConfirmation(state, cleanupConfirmedAtMs)
    val live = running != null && rememberIsResumed() && animationsActive
    val motion = rememberRunningMotion(running != null && animationsActive)
    val elapsedNowMs = rememberMonotonicElapsedMs(running != null && animationsActive)
    val meter = rememberPushMeter(running, live)
    val pulse = rememberPulse(running?.pushCount, live, rememberReducedMotion())

    val fence = rememberFenceForm(settings.radiusM, writes[SettingsField.Radius], writes.sessionId, actions.setRadius)
    val draft by RouteDraftStore.state.collectAsStateWithLifecycle()
    val routeStart = remember(draft, settings.speedKmh, settings.loopRoute) { routeStartOf(draft, settings) }
    val playing = activeRoute?.takeIf { running?.source == MockSource.Route }
    val point = ui.point(settings)
    val tests = remember(point, fence.usableRadius) { scenarios(point, fence.usableRadius) }

    // What waits at a gate is what the screen showed when 開始 was pressed: anything chosen after that drops it, or fixing
    // the gate would push something else than what is on screen. The point alone may still change (see place).
    fun chosenElse() {
        if (state.gateLabelRes() != null) actions.cancelGate()
    }
    fun place(at: LatLng, name: String) {
        // 定點 alone lets its waiting push follow the point; for the others another point is another push.
        val waits = ui.tab == HomeTab.Point
        if (!waits) chosenElse()
        ui.tab = if (ui.tab == HomeTab.Route) HomeTab.Point else ui.tab
        ui.place(at, name, if (waits) state else MockState.Idle, settings, actions.setTarget)
    }
    fun begin() {
        ui.following = true
        // A drag that has not settled yet still moves the map: what is under the crosshair now is what was meant.
        val at = mapState?.takeIf { it.isDragged }?.centre()?.let { pointUnderCrosshair(it, point, settings.target) } ?: point
        val name = if (at == point) ui.pinName else ""
        ui.chose()
        when (ui.tab) {
            HomeTab.Point -> {
                actions.startTarget(at, name)
                ui.dropPin()
            }
            HomeTab.Fence -> {
                if (at != settings.target) actions.setTarget(at, name)
                val test = scenarios(at, fence.usableRadius).first { it.kind == ui.fence }
                actions.startPoints(listOf(test.position), MockSource.Scenario, 0.0, false, null)
                // The points were worked out around this centre, and stay so even if saving it as the target fails.
                ui.pinAt(at, name)
            }
            HomeTab.Route -> routeStart?.let(actions.startRoute)
        }
    }
    val canBegin = when (ui.tab) {
        HomeTab.Point -> true
        HomeTab.Route -> routeStart != null
        HomeTab.Fence -> isScenarioCardEnabled(ui.fence, fence.radius != null, state)
    }

    /** The middle of the map while it is dragged, for the lines that follow it. */
    fun draggedTo(): LatLng? = mapState?.takeIf { it.isDragged }?.centre()

    // Where the free map is, written by onGloballyPositioned. The map's viewport insets follow it, which centres the
    // camera there and keeps the data credit above the sheet.
    val rootBounds = remember { mutableStateOf(Rect.Zero) }
    val areaBounds = remember { mutableStateOf(Rect.Zero) }
    val area = remember { derivedStateOf { areaBounds.value.translate(-rootBounds.value.topLeft) } }
    ReportInsets(rootBounds, area, onMapInsets)

    if (mapState != null) {
        val goal = when {
            running != null -> CameraGoal.Run(running.current)
            run -> null
            ui.tab == HomeTab.Point -> CameraGoal.Pin(point)
            ui.tab == HomeTab.Fence -> CameraGoal.Fence(point, fence.usableRadius)
            else -> route?.let { CameraGoal.Whole(it.box) }
        }
        HomeCamera(ui, mapState, goal, area) { centre ->
            when {
                running != null ->
                    if (leavesPosition(offsetOnMap(centre, mapState.cameraPosition.zoom, running.current))) {
                        ui.following = false
                    } else {
                        ui.following = true
                        mapState.setCameraPosition(cameraAt(running.current, mapState.cameraPosition.zoom))
                    }
                !run && ui.tab != HomeTab.Route -> {
                    val at = pointUnderCrosshair(centre, point, settings.target)
                    if (at != point) place(at, "")
                }
                // Nothing on this tab holds the camera: the next goal must move it even if it is the one from before.
                goal == null -> ui.lastGoal = null
            }
        }
    }
    val mark = when {
        mapState == null -> null
        running != null -> MapMark.Position(running.current, running.verified)
        run || ui.tab == HomeTab.Route -> null
        ui.tab == HomeTab.Fence -> MapMark.Fence(
            fence.usableRadius,
            tests.first { it.kind == ui.fence }.position.takeIf { isScenarioCardEnabled(ui.fence, fence.radius != null, state) },
        )
        else -> MapMark.Crosshair
    }

    Box(modifier.fillMaxSize().onGloballyPositioned { rootBounds.value = it.boundsInRoot() }) {
        MapMarks(mark, ui, mapState, area, pulse)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Not from what the keyboard leaves: that would move the sheet, and the field being typed in, while it opens.
            val side = homeBeside(maxWidth, maxHeight)
            val sideWidth = (maxWidth * 0.42f).coerceIn(264.dp, 360.dp)
            BoxWithConstraints(Modifier.fillMaxSize().then(if (ui.searching) Modifier else Modifier.imePadding())) {
                val height = maxHeight
                // With the keyboard over half of a low screen, a key that stays put would leave no room for the field.
                val typing = !run && height < 400.dp && WindowInsets.isImeVisible

                val top = @Composable {
                    if (run) {
                        StatusPlate(
                            state = state,
                            elapsedNowMs = elapsedNowMs,
                            glow = motion?.glow,
                            meter = meter,
                            speed = playing?.let { rateLabel(it) },
                            open = ui.details,
                            onToggle = { ui.details = !ui.details },
                            onSettings = onOpenSettings,
                            maxDetails = height * 0.35f,
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                        )
                    } else {
                        SearchBox(onOpen = { ui.searching = true }, onSettings = onOpenSettings)
                        if (ui.tab != HomeTab.Route && height >= CHIPS_MIN_HEIGHT) {
                            PlaceChips(settings.places) { saved ->
                                place(saved.position, saved.name)
                                ui.recentre()
                            }
                        }
                    }
                }
                val alerts = @Composable {
                    Alerts(
                        state, cleanupConfirmed, backgroundRestricted, actions.allowBackground, notificationMissing, actions.allowNotifications,
                        Modifier.heightIn(max = height * 0.3f).verticalScroll(rememberScrollState()),
                        // Without a retry the card only reports; once another point is chosen that is no longer worth the room.
                        targetWriteFailed = settings.target.takeIf {
                            SettingsField.Target in writes.failures && (ui.pin == null || SettingsField.Target in retryableWrites)
                        },
                        onRetryWrite = {
                            if (ui.tab != HomeTab.Point) chosenElse()
                            actions.retryFailedWrites()
                        }.takeIf { SettingsField.Target in retryableWrites },
                        permissionHelp = permissionHelp,
                        onCancelGate = actions.cancelGate,
                    )
                }
                val map = @Composable { size: Modifier ->
                    Box(size.fillMaxWidth().testTag("home_map").onGloballyPositioned { areaBounds.value = it.boundsInRoot() }) {
                        if (mapState != null) {
                            val canLocate = run || ui.tab != HomeTab.Route || route != null
                            if (canLocate) {
                                GlyphKey(
                                    Glyph.Locate,
                                    stringResource(
                                        when {
                                            run -> R.string.locate_run
                                            ui.tab == HomeTab.Point -> R.string.locate_target
                                            ui.tab == HomeTab.Fence -> R.string.locate_fence
                                            else -> R.string.locate_route
                                        },
                                    ),
                                    onClick = {
                                        if (!run && ui.tab == HomeTab.Point) ui.dropPin()
                                        ui.recentre()
                                    },
                                    // Over the data credit, which takes one line at normal font sizes.
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 30.dp),
                                )
                            }
                        } else if (styleError != null) {
                            // The base map is only scenery: without it the point being (or about to be) pushed is still read
                            // out, here or in the sheet, so it can be checked offline (issue #38).
                            Column(
                                Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                StyleError(styleError, onRetryStyle, Modifier)
                                if (running != null && running.source != MockSource.Fixed) {
                                    Spacer(Modifier.height(8.dp))
                                    CoordTag(running.current)
                                }
                            }
                        } else {
                            MapLoading(animationsActive, Modifier.align(Alignment.Center))
                        }
                    }
                }
                val sheet = @Composable { size: Modifier, fill: Boolean ->
                    HomeSheet(
                        size,
                        fill = fill,
                        keyScrolls = typing,
                        // Test points that can be tapped during a run keep their distance from the key that stops it.
                        keyGap = if (run) StopKeyGap else 14.dp,
                        key = { MainKey(state, cleanupConfirmed, ::begin.takeIf { canBegin }, actions, permissionHelp) },
                    ) {
                        if (run) {
                            RunPanel(
                                running = running,
                                places = settings.places,
                                route = playing,
                                metres = route?.takeIf { playing != null && it.points === playing.points }?.metres,
                                tab = ui.tab,
                            routeName = routeStart?.label,
                            point = point,
                                tests = tests,
                                radiusValid = fence.radius != null,
                                onTest = {
                                    // What 圍欄測試 shows should the run stop, or this push meet a gate.
                                    ui.tab = HomeTab.Fence
                                    ui.fence = it.kind
                                    actions.startPoints(listOf(it.position), MockSource.Scenario, 0.0, false, null)
                                },
                            )
                        } else {
                            EfSegmented(
                                HomeTab.entries.map { Segment(stringResource(it.label), tag = it.tag) },
                                selected = ui.tab.ordinal,
                                onSelect = {
                                    val to = HomeTab.entries[it]
                                    if (to != ui.tab) {
                                        chosenElse()
                                        ui.tab = to
                                    }
                                },
                                role = Role.Tab,
                            )
                            Spacer(Modifier.height(12.dp))
                            when (ui.tab) {
                                HomeTab.Point -> PointPanel(
                                    point = point,
                                    live = ::draggedTo,
                                    name = ui.pinName,
                                    places = settings.places,
                                    actions = actions,
                                    draft = ui.naming,
                                    onDraft = { ui.naming = it },
                                    placesWriteFailed = SettingsField.Places in writes.failures,
                                    backEnabled = animationsActive && !ui.searching,
                                )
                                HomeTab.Route -> RoutePanel(
                                    draft = draft,
                                    settings = settings,
                                    actions = actions,
                                    writes = writes,
                                    retryableWrites = retryableWrites,
                                    lastImportedFile = lastImportedRouteFile,
                                    onChosen = ::chosenElse,
                                )
                                HomeTab.Fence -> FencePanel(
                                    form = fence,
                                    tests = tests,
                                    centre = point,
                                    live = ::draggedTo,
                                    selected = ui.fence,
                                    onRadius = {
                                        chosenElse()
                                        fence.onText(it)
                                    },
                                    onSelect = {
                                        chosenElse()
                                        ui.fence = it
                                    },
                                )
                            }
                        }
                    }
                }

                if (side) {
                    Row(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            top()
                            alerts()
                            map(Modifier.weight(1f))
                        }
                        sheet(Modifier.width(sideWidth).fillMaxHeight(), true)
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        top()
                        alerts()
                        map(Modifier.weight(1f))
                        sheet(Modifier.fillMaxWidth().sheetHeight(height), false)
                    }
                }
            }
        }
        if (ui.searching && !run) {
            SearchPage(
                places = settings.places,
                placeSearch = placeSearch,
                actions = actions,
                placesWriteFailed = SettingsField.Places in writes.failures,
                onPick = { at, name ->
                    place(at, name)
                    ui.recentre()
                    ui.searching = false
                },
                onClose = { ui.searching = false },
            )
        }
    }
}

/** Beside the map instead of under it: a phone on its side, a short window. */
internal fun homeBeside(width: Dp, height: Dp): Boolean = height < 600.dp && width >= 560.dp

/**
 * The most an upright sheet may take of a screen [height] high of which the search box and the alerts leave [left]: past
 * that it scrolls. Some map stays to be dragged, and the sheet always has room for its key.
 */
internal fun sheetMaxHeight(height: Dp, left: Dp): Dp =
    minOf(height * 0.6f, maxOf(left - MAP_MIN_HEIGHT, SHEET_MIN_HEIGHT), left)

/** In a Column an unweighted child is given what the ones before it left, so whatever alerts are up count by themselves. */
private fun Modifier.sheetHeight(height: Dp): Modifier = layout { measurable, constraints ->
    val max = sheetMaxHeight(height, constraints.maxHeight.toDp()).roundToPx()
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = max.coerceAtMost(constraints.maxHeight)))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Tells the map how much of it is covered on each side. */
@Composable
private fun ReportInsets(root: State<Rect>, area: State<Rect>, onMapInsets: (PaddingValues) -> Unit) {
    val density = LocalDensity.current
    val report by rememberUpdatedState(onMapInsets)
    LaunchedEffect(density) {
        snapshotFlow { root.value.size to area.value }.collect { (size, free) ->
            if (size.isEmpty() || free.isEmpty) return@collect
            with(density) {
                report(
                    PaddingValues.Absolute(
                        left = free.left.coerceAtLeast(0f).toDp(),
                        top = free.top.coerceAtLeast(0f).toDp(),
                        right = (size.width - free.right).coerceAtLeast(0f).toDp(),
                        bottom = (size.height - free.bottom).coerceAtLeast(0f).toDp(),
                    ),
                )
            }
        }
    }
}

/** Looks like a search field and opens the page that is one; the settings key stands in its end. */
@Composable
private fun SearchBox(onOpen: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
            .height(IntrinsicSize.Min)
            .clip(PanelShape)
            .background(PlateFill)
            .border(1.dp, StuntColors.ControlLine, PanelShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .testTag("home_search")
                .heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium, color = StuntColors.TextSecondary)
        }
        Spacer(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 8.dp).background(StuntColors.ControlLine))
        GlyphKey(Glyph.Settings, stringResource(R.string.settings), onSettings, Modifier.testTag("home_settings"), framed = false)
    }
}

/**
 * The panel under the map, or beside it: [content] scrolls when it is too tall, [key] stays under it. [fill] keeps the key at
 * the bottom edge when there is height to spare; [keyScrolls] lets it go with the rest.
 */
@Composable
private fun HomeSheet(
    modifier: Modifier,
    fill: Boolean,
    keyScrolls: Boolean,
    keyGap: Dp,
    key: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .blockOverlayTouch()
            .clip(SheetShape)
            .background(StuntColors.Surface.copy(alpha = 0.97f))
            .border(1.dp, StuntColors.ControlLine, SheetShape)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = MainKeyBottom),
    ) {
        Column(Modifier.weight(1f, fill = fill).verticalScroll(rememberScrollState())) {
            content()
            if (keyScrolls) {
                Spacer(Modifier.height(keyGap))
                key()
            }
        }
        if (!keyScrolls) {
            Spacer(Modifier.height(keyGap))
            key()
        }
    }
}

/** What is being pushed: a name, how far it has come, and for a geofence test the other points to switch to. */
@Composable
private fun RunPanel(
    running: MockState.Running?,
    places: SavedPlaces,
    route: ActiveRoute?,
    metres: Double?,
    tab: HomeTab,
    routeName: String?,
    /** The chosen point; for a geofence test its centre. */
    point: LatLng,
    tests: List<Scenario>,
    radiusValid: Boolean,
    onTest: (Scenario) -> Unit,
) {
    when {
        // Starting or stopping: the same lines as during the run, so the sheet does not jump twice.
        running == null -> when (tab) {
            HomeTab.Point -> PointLines(placeTitle(places, point, ""), point)
            HomeTab.Route -> PanelTitle(routeName ?: stringResource(R.string.route_unnamed))
            HomeTab.Fence -> PanelTitle(stringResource(R.string.tab_fence))
        }
        route != null -> RouteRun(route, running, metres)
        running.source == MockSource.Scenario -> {
            PanelTitle(stringResource(R.string.tab_fence), Modifier.padding(bottom = 8.dp))
            FenceGrid(
                tests = tests,
                centre = point,
                radiusValid = radiusValid,
                isOn = { it.position == running.current },
                enabled = { isScenarioCardEnabled(it, radiusValid, running) },
                pushCount = running.pushCount,
                onTap = onTest,
            )
        }
        else -> PointLines(placeTitle(places, running.current, ""), running.current)
    }
}

/** A point by name and coordinates. */
@Composable
internal fun PointLines(title: String, point: LatLng) {
    PanelTitle(title)
    Text(point.format(), style = ReadoutStyle, color = StuntColors.TextSecondary, modifier = Modifier.testTag("home_point"))
}

/** The bold first line of a sheet. */
@Composable
internal fun PanelTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = StuntColors.TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

private val SheetShape = CutCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 0.dp, bottomStart = 0.dp)
/** Below it the row of saved places costs more map than it is worth; the search page has them too. */
private val CHIPS_MIN_HEIGHT = 480.dp

private val MAP_MIN_HEIGHT = 96.dp

/** The sheet's key and a line or two over it. */
private val SHEET_MIN_HEIGHT = 170.dp
