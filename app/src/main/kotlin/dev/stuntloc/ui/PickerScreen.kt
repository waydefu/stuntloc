package dev.stuntloc.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.data.Place
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.SavedPlaces
import dev.stuntloc.data.SearchOutcome
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsWrite
import dev.stuntloc.data.WritePhase
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.SegmentedLoader
import dev.stuntloc.ui.components.inkFieldColors
import dev.stuntloc.ui.components.panelChrome
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.components.reveal
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.overlay.DisappearingCompassButton
import org.maplibre.spatialk.geojson.Position

/**
 * Choose the target: by place name first (nobody knows coordinates), then fine-tune on the map under a fixed
 * crosshair. Coordinate entry stays, tucked behind a toggle.
 *
 * [mapState] is owned by the app shell, not this screen, so switching tabs does not rebuild the map; it is null
 * while the style is still loading. The map SDK is touched only here, in HomeScreen, MapLayers and StuntApp.
 */
@Composable
fun PickerScreen(
    settings: Settings,
    mapState: MapState?,
    placeSearch: PlaceSearch,
    /** The point and the name it was picked by. */
    onSetTarget: (LatLng, String) -> String,
    modifier: Modifier = Modifier,
    styleState: StyleState = if (mapState != null) StyleState.Ready("") else StyleState.Loading,
    onRetryStyle: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    targetWrite: SettingsWrite? = null,
    /** Null when this screen has no failed request to resubmit (issue #53). */
    onRetryWrite: (() -> Unit)? = {},
    animationsActive: Boolean = true,
    onSaveFavourite: (LatLng, String) -> Unit = { _, _ -> },
    onDeleteFavourite: (LatLng) -> Unit = {},
    onClearRecents: () -> Unit = {},
    placesWriteFailed: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    val searchResults = remember { SearchResults() }
    val results = searchResults.places
    var status by remember { mutableStateOf<String?>(null) }
    var searchQuip by remember { mutableStateOf<QuipContext?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val searching = searchJob != null
    var showCoords by rememberSaveable { mutableStateOf(false) }
    var coords by rememberSaveable { mutableStateOf("") }
    var coordsError by rememberSaveable { mutableStateOf(false) }
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedToken by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedLat by rememberSaveable { mutableStateOf<Double?>(null) }
    var selectedLon by rememberSaveable { mutableStateOf<Double?>(null) }
    val matchingWrite = targetWrite?.takeIf { it.token == selectedToken }
    val savedName = selectedName?.takeIf {
        matchingWrite?.phase == WritePhase.Saved &&
            settings.target.lat == selectedLat && settings.target.lon == selectedLon
    }

    val places = settings.places
    var managing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = PlaceDraftSaver) { mutableStateOf<PlaceDraft?>(null) }
    var refusedFull by remember { mutableStateOf(false) }
    // Only with nothing typed: a search needs the height for its answer.
    val showPlaces = query.isBlank() && !places.isEmpty
    LaunchedEffect(places.isEmpty) { if (places.isEmpty) managing = false }

    fun picked(): LatLng? = selectedLat?.let { lat -> selectedLon?.let { lon -> LatLng(lat, lon) } }
    fun underCrosshair(): LatLng? = pointUnderCrosshair(mapState?.let(::centreOf), picked(), settings.target)

    // The camera moves every frame of a drag; only a change of these two redraws anything.
    val starred by remember(mapState, settings) { derivedStateOf { underCrosshair()?.let(places::favouriteAt) != null } }
    val canStar by remember(mapState, settings) { derivedStateOf { underCrosshair() != null } }

    val noResults = stringResource(R.string.picker_no_results, "%s")
    val failed = stringResource(R.string.picker_search_failed, "%s")
    val searchingMsg = stringResource(R.string.picker_searching)
    val timeoutMsg = stringResource(R.string.picker_search_timeout)
    val cancelledMsg = stringResource(R.string.picker_search_cancelled)

    DisposableEffect(Unit) {
        onDispose {
            searchJob?.cancel()
            searchJob = null
        }
    }

    fun choose(position: LatLng, name: String) {
        mapState?.setCameraPosition(cameraAt(position)) // a function, not a setter: cameraPosition is a val in 0.20.0
        selectedName = name
        selectedLat = position.lat
        selectedLon = position.lon
        selectedToken = onSetTarget(position, name)
        draft = null
        managing = false
        refusedFull = false
    }

    fun star() {
        val point = underCrosshair() ?: return
        refusedFull = places.full && places.favouriteAt(point) == null
        if (refusedFull) return
        val name = places.nameAt(point) ?: selectedName?.takeIf { point == picked() } ?: point.format()
        draft = PlaceDraft(point, name)
    }

    fun cancelSearch() {
        val active = searchJob ?: return
        searchResults.drop()
        active.cancel()
        searchJob = null
        status = cancelledMsg
        searchQuip = null
    }

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        focus.clearFocus()
        searchJob?.cancel()
        draft = null
        val ticket = searchResults.begin(q)
        status = searchingMsg
        searchQuip = QuipContext.SEARCHING
        lateinit var job: Job
        job = scope.launch {
            try {
                val outcome = placeSearch.search(q)
                // A search that was cancelled, superseded or edited away says nothing, even if its answer still came.
                if (!searchResults.deliver(ticket, (outcome as? SearchOutcome.Found)?.places.orEmpty())) return@launch
                when (outcome) {
                    is SearchOutcome.Found -> {
                        status = null
                        searchQuip = null
                    }
                    SearchOutcome.Empty -> {
                        status = noResults.replace("%s", q)
                        searchQuip = QuipContext.SEARCH_NO_RESULTS
                    }
                    SearchOutcome.TimedOut -> {
                        status = timeoutMsg
                        searchQuip = QuipContext.NETWORK_TIMEOUT
                    }
                    is SearchOutcome.Error -> {
                        status = failed.replace("%s", outcome.cause.message ?: outcome.cause.javaClass.simpleName)
                        searchQuip = QuipContext.UNKNOWN_ERROR
                    }
                }
            } finally {
                if (searchJob === job) {
                    searchJob = null
                }
            }
        }
        if (job.isActive) {
            searchJob = job
        }
    }

    // Heights of what sits above and below the map, for the compact layout's map height (issue #61).
    var searchPx by remember { mutableIntStateOf(0) }
    var footPx by remember { mutableIntStateOf(0) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val outerHeight = maxHeight
        val density = LocalDensity.current
        val fontScale = density.fontScale
        val compact = outerHeight < 640.dp || fontScale > 1.3f || results.isNotEmpty() || showCoords || (managing && showPlaces)
        val split = pickerSplits(maxWidth, outerHeight)
        val searchPanel = @Composable {
            EfPanel(
                index = "01",
                title = stringResource(R.string.picker_search_title),
                modifier = Modifier.onSizeChanged { searchPx = it.height },
                order = 0,
                // On its side the column is barely as tall as the search row, the saved places and 設為目標 together.
                titleBar = !split,
            ) {
                val ink = LocalInk.current
                // One row: field, search and the coordinates toggle, so the map gets the height. At large font
                // scales the row would squeeze the field, so the button and the toggle go under it instead.
                val stacked = LocalDensity.current.fontScale > 1.6f
                val coordsLabel = stringResource(R.string.picker_coords_toggle)
                val coordsState = stringResource(if (showCoords) R.string.state_expanded else R.string.state_collapsed)
                val coordsToggle: @Composable (Modifier, String) -> Unit = { m, text ->
                    Box(
                        m
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = coordsLabel
                                stateDescription = coordsState // the ▾/▴ the label hides
                            }
                            .clickable(role = Role.Button) { showCoords = !showCoords },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text + if (showCoords) " ▴" else " ▾", style = UnitStyle, color = ink.text2, maxLines = 1)
                    }
                }
                if (!placeSearch.available) {
                    Text(stringResource(R.string.picker_no_geocoder), style = MaterialTheme.typography.bodySmall, color = ink.text)
                } else {
                    val field: @Composable (Modifier) -> Unit = { m ->
                        OutlinedTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                // Results and an in-flight search answer the old words, not these (issue #40).
                                if (searchResults.edited(it)) {
                                    searchJob?.cancel()
                                    searchJob = null
                                    status = null
                                    searchQuip = null
                                }
                            },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    stringResource(R.string.picker_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { search() }),
                            colors = inkFieldColors(),
                            modifier = m,
                        )
                    }
                    val button: @Composable (Modifier) -> Unit = { m ->
                        EfButton(
                            stringResource(if (searching) R.string.picker_search_cancel else R.string.picker_search),
                            onClick = if (searching) ::cancelSearch else ::search,
                            modifier = m,
                            style = if (searching) EfButtonStyle.Secondary else EfButtonStyle.Primary,
                            enabled = searching || query.isNotBlank(),
                        )
                    }
                    if (stacked) {
                        field(Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        button(Modifier)
                    } else {
                        // A fixed height, not IntrinsicSize.Min: EfButton is a BoxWithConstraints (SubcomposeLayout),
                        // which throws when asked for intrinsics. 56dp is the OutlinedTextField's own height.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            field(Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.width(88.dp).height(56.dp)) { button(Modifier.fillMaxHeight()) }
                            coordsToggle(Modifier.padding(start = 4.dp), stringResource(R.string.picker_coords_short))
                        }
                    }
                }
                status?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = UnitStyle, color = ink.text)
                    searchQuip?.let { quip ->
                        Spacer(Modifier.height(2.dp))
                        Text(CopyCatalog.quip(quip).text, style = MaterialTheme.typography.bodySmall, color = ink.text2)
                    }
                }
                results.forEachIndexed { i, place ->
                    Spacer(Modifier.height(6.dp))
                    ResultRow(i + 1, place, onClick = { searchResults.take(place)?.let { choose(it.position, it.name) } })
                }

                draft?.let { d ->
                    Spacer(Modifier.height(8.dp))
                    PlaceForm(
                        draft = d,
                        existing = places.favouriteAt(d.position) != null,
                        onName = { draft = d.copy(name = it) },
                        onSave = {
                            focus.clearFocus()
                            onSaveFavourite(d.position, d.name)
                            draft = null
                        },
                        onDelete = {
                            focus.clearFocus()
                            onDeleteFavourite(d.position)
                            draft = null
                        },
                        onCancel = {
                            focus.clearFocus()
                            draft = null
                        },
                    )
                }
                if (showPlaces && draft == null) {
                    SavedPlacesRow(
                        places = places,
                        managing = managing,
                        onPick = {
                            focus.clearFocus()
                            choose(it.position, it.label)
                        },
                        onManage = { managing = !managing },
                    )
                    if (managing) {
                        ManagePlaces(places, onEdit = { draft = PlaceDraft(it.position, it.label) }, onClearRecents = onClearRecents)
                    }
                }
                if (placesWriteFailed) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.places_write_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = StuntColors.Failed,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                // Its own line only when the row has no room for it (no geocoder, or large font).
                if (!placeSearch.available || stacked) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        coordsToggle(Modifier, coordsLabel)
                    }
                }
                if (showCoords) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = coords,
                            onValueChange = { coords = it; coordsError = false },
                            singleLine = true,
                            isError = coordsError,
                            label = { Text(stringResource(R.string.picker_input), style = UnitStyle) },
                            textStyle = ReadoutStyle,
                            colors = inkFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.width(124.dp)) {
                            EfButton(stringResource(R.string.picker_go), onClick = {
                                // LatLng.parse never throws; null means it could not read the text.
                                val parsed = LatLng.parse(coords)
                                if (parsed == null) coordsError = true else choose(parsed, parsed.format())
                            })
                        }
                    }
                    if (coordsError) {
                        Text(stringResource(R.string.picker_bad_input), style = UnitStyle, color = StuntColors.Failed)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            CopyCatalog.quip(QuipContext.COORDINATE_ERROR).text,
                            style = MaterialTheme.typography.bodySmall,
                            color = ink.text2,
                        )
                    }
                }
            }

        }

        val map = @Composable { size: Modifier ->
            // The map, framed like a panel. Loader while the style is still being fetched and rewritten.
            Box(
                size
                    .reveal(1)
                    .panelChrome()
                    .clip(PanelShape),
            ) {
                if (mapState != null) {
                    // The texture map is transparent until its first frame, so the loader shows while it warms up. Static:
                    // once the map draws it covers the loader, which must not keep animating unseen underneath.
                    MapLoading(animationsActive = false, Modifier.align(Alignment.Center))
                    MaplibreMap(Modifier.fillMaxSize(), mapState, uiOptions = TextureMapUi) {
                        NeonAttribution(mapState)
                        // Shows once the map is rotated; a tap turns it back to north.
                        DisappearingCompassButton(Modifier.align(Alignment.TopEnd).padding(8.dp))
                    }
                    Crosshair(Modifier.align(Alignment.Center))
                } else if (styleState is StyleState.Failed) {
                    Column(
                        Modifier.align(Alignment.Center).padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            stringResource(R.string.picker_map_failed, styleState.message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StuntColors.Failed,
                            maxLines = 3,
                        )
                        Text(
                            CopyCatalog.quip(QuipContext.MAP_LOAD_FAILED).text,
                            style = MaterialTheme.typography.bodySmall,
                            color = StuntColors.TextSecondary,
                            maxLines = 2,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) {
                                EfButton(
                                    stringResource(R.string.picker_map_retry),
                                    onClick = onRetryStyle,
                                    style = EfButtonStyle.Primary,
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                EfButton(
                                    stringResource(R.string.picker_map_settings),
                                    onClick = onOpenSettings,
                                )
                            }
                        }
                    }
                } else {
                    MapLoading(animationsActive, Modifier.align(Alignment.Center))
                }
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 10.dp)
                        .clip(PillShape)
                        .background(StuntColors.Background.copy(alpha = 0.82f))
                        .border(1.dp, StuntColors.GridLine, PillShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        "02  " + stringResource(R.string.picker_map_title),
                        style = UnitStyle,
                        color = StuntColors.Brand,
                    )
                }
            }

        }

        val foot = @Composable {
            Column(Modifier.reveal(2).onSizeChanged { footPx = it.height }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EfButton(
                        stringResource(R.string.picker_set),
                        style = EfButtonStyle.Primary,
                        enabled = mapState != null,
                        onClick = { underCrosshair()?.let { choose(it, it.format()) } },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    StarKey(starred = starred, enabled = canStar, onClick = ::star)
                }
                Spacer(Modifier.height(8.dp))
                if (refusedFull && places.full) {
                    Text(
                        stringResource(R.string.places_full, SavedPlaces.MAX_FAVOURITES),
                        style = MaterialTheme.typography.bodySmall,
                        color = StuntColors.Pending,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (targetWrite?.phase == WritePhase.Failed) {
                    // The failed value no longer counts (issue #41): say which target does, and resubmit the one that
                    // failed rather than the map centre, which may have moved or have no map at all.
                    Text(
                        stringResource(R.string.target_write_failed, settings.target.format()),
                        style = UnitStyle,
                        color = StuntColors.Failed,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (onRetryWrite != null) {
                        val lat = selectedLat
                        val lon = selectedLon
                        EfButton(stringResource(R.string.settings_write_retry), onClick = {
                            // The failed write is this screen's own pick: resubmit it here, so the new token is the
                            // one 已設為目標 waits for (issue #53); otherwise the shared retry.
                            if (matchingWrite?.phase == WritePhase.Failed && lat != null && lon != null) {
                                selectedToken = onSetTarget(LatLng(lat, lon), selectedName.orEmpty())
                            } else {
                                onRetryWrite()
                            }
                        })
                    }
                    Spacer(Modifier.height(6.dp))
                } else if (targetWrite?.phase == WritePhase.Pending ||
                    (matchingWrite?.phase == WritePhase.Saved && savedName == null)) {
                    Text(stringResource(R.string.settings_write_pending), style = UnitStyle, color = StuntColors.Pending)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        savedName?.let { stringResource(R.string.picker_saved) + "：" + it } ?: stringResource(R.string.picker_target),
                        style = UnitStyle,
                        color = if (savedName != null) StuntColors.Running else StuntColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    // No maxLines: at 2× font a long coordinate is wider than a 360dp phone, and it wraps rather than being cut.
                    Text(settings.target.format(), style = UnitStyle, color = StuntColors.TextPrimary)
                }
            }
        }

        if (split) {
            // A phone on its side: the map keeps the full height, and dragging it never fights the page's scroll.
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    searchPanel()
                    Spacer(Modifier.height(10.dp))
                    foot()
                }
                Spacer(Modifier.width(10.dp))
                map(Modifier.weight(1f).fillMaxHeight())
            }
        } else if (compact) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                searchPanel()
                Spacer(Modifier.height(10.dp))
                map(Modifier.fillMaxWidth().height(pickerMapHeight(outerHeight, with(density) { (searchPx + footPx).toDp() })))
                Spacer(Modifier.height(10.dp))
                foot()
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                searchPanel()
                Spacer(Modifier.height(10.dp))
                map(Modifier.weight(1f).heightIn(min = 180.dp).fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                foot()
            }
        }
    }
}

@Composable
private fun ResultRow(n: Int, place: Place, onClick: () -> Unit) {
    val ink = LocalInk.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("%02d".format(n), style = UnitStyle.copy(fontWeight = FontWeight.Bold), color = ink.text2)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(place.name, style = MaterialTheme.typography.bodyLarge, color = ink.text, maxLines = 1)
            if (place.detail.isNotBlank()) {
                Text(place.detail, style = MaterialTheme.typography.bodySmall, color = ink.text2, maxLines = 1)
            }
        }
        Text("›", style = ReadoutStyle, color = ink.text2)
    }
}

/** Whether the search panel stands beside the map: too short for one above the other, wide enough for both. */
internal fun pickerSplits(width: Dp, height: Dp): Boolean = height < 480.dp && width >= 560.dp

/**
 * The compact layout's map height: all that [rest] (the search panel and the rows under the map) and the page's gaps
 * leave, so the current target under the map stays on screen when results open (issue #61). Never under 180dp: below that
 * the page scrolls instead. Until the first layout has measured [rest], 45% of the page within 180–320dp.
 */
internal fun pickerMapHeight(outer: Dp, rest: Dp): Dp =
    if (rest <= 0.dp) (outer * 0.45f).coerceIn(180.dp, 320.dp) else (outer - rest - PICKER_GAPS).coerceAtLeast(180.dp)

/** The page's vertical padding (8 + 8) and the two 10dp spacers around the map. */
private val PICKER_GAPS = 36.dp

/** spatialk's Position is longitude first (GeoJSON order) — checked against the jar: getLongitude reads index 0. */
internal fun cameraAt(target: LatLng) = CameraPosition(center = Position(target.lon, target.lat), zoom = 16.0)

/** The coordinate under the crosshair, or null if the map reports something that is not a valid coordinate. */
private fun centreOf(state: MapState): LatLng? {
    val c = state.cameraPosition.center
    return runCatching { LatLng(c.latitude, c.longitude) }.getOrNull()
}

/** Fixed crosshair: white ticks and an amber centre ring — the target is content, not chrome (§6.11.1). */
@Composable
private fun Crosshair(modifier: Modifier = Modifier) {
    Canvas(modifier.size(44.dp)) {
        val c = center
        val r = size.minDimension / 2
        val gap = r * 0.35f
        val w = 2.dp.toPx()
        // Dark halo under every stroke so the crosshair reads on light and dark map styles alike.
        val halo = w + 2.dp.toPx()
        drawCircle(StuntColors.Background, radius = r * 0.18f, center = c, style = Stroke(halo))
        drawLine(StuntColors.Background, Offset(c.x, c.y - r), Offset(c.x, c.y - gap), halo)
        drawLine(StuntColors.Background, Offset(c.x, c.y + gap), Offset(c.x, c.y + r), halo)
        drawLine(StuntColors.Background, Offset(c.x - r, c.y), Offset(c.x - gap, c.y), halo)
        drawLine(StuntColors.Background, Offset(c.x + gap, c.y), Offset(c.x + r, c.y), halo)
        drawCircle(StuntColors.Content, radius = r * 0.18f, center = c, style = Stroke(w))
        drawLine(StuntColors.TextPrimary, Offset(c.x, c.y - r), Offset(c.x, c.y - gap), w)
        drawLine(StuntColors.TextPrimary, Offset(c.x, c.y + gap), Offset(c.x, c.y + r), w)
        drawLine(StuntColors.TextPrimary, Offset(c.x - r, c.y), Offset(c.x - gap, c.y), w)
        drawLine(StuntColors.TextPrimary, Offset(c.x + gap, c.y), Offset(c.x + r, c.y), w)
    }
}

/** The picker map's loading state: shown while the style loads, and under the map until it draws its first frame. */
@Composable
private fun MapLoading(animationsActive: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SegmentedLoader(stringResource(R.string.picker_map_loading), Modifier.fillMaxWidth(), active = animationsActive)
        Spacer(Modifier.height(8.dp))
        Text(
            CopyCatalog.quip(QuipContext.MAP_LOADING).text,
            style = MaterialTheme.typography.bodySmall,
            color = StuntColors.TextSecondary,
            maxLines = 2,
        )
    }
}
