package dev.stuntloc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.data.PlaceSearch
import dev.stuntloc.data.SavedPlace
import dev.stuntloc.data.SavedPlaces
import dev.stuntloc.data.SearchOutcome
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.SegmentedLoader
import dev.stuntloc.ui.components.blockOverlayTouch
import dev.stuntloc.ui.components.inkFieldColors
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch



/** "25.0339, 121.5645" as a map app copies it, with a full-width comma or in brackets too. */
internal fun coordinatesIn(text: String): LatLng? = LatLng.parse(text.replace('，', ',').trim().trim('(', ')', '（', '）'))

/** Two numbers and nothing else: meant as coordinates, so a place search would only say it found nothing. */
internal fun looksLikeCoordinates(text: String): Boolean = TWO_NUMBERS.matches(text)

private val TWO_NUMBERS = Regex("""\s*[（(]?\s*[+-]?\d+(\.\d*)?\s*[,，;\s]\s*[+-]?\d+(\.\d*)?\s*[)）]?\s*""")

/**
 * What the search box on Home opens: find a point by name or paste its coordinates; with nothing typed, the saved places.
 * Picking puts the point under Home's crosshair and closes the page. It covers Home whole, so nothing under it is hit.
 */
@Composable
internal fun SearchPage(
    places: SavedPlaces,
    placeSearch: PlaceSearch,
    actions: StuntActions,
    placesWriteFailed: Boolean,
    onPick: (LatLng, String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val ink = LocalInk.current
    var query by rememberSaveable { mutableStateOf("") }
    val searchResults = remember { SearchResults() }
    val results = searchResults.places
    var status by remember { mutableStateOf<String?>(null) }
    var searchQuip by remember { mutableStateOf<QuipContext?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val searching = searchJob != null
    var badCoordinates by remember { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = PlaceDraftSaver) { mutableStateOf<PlaceDraft?>(null) }

    val found = stringResource(R.string.search_found)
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

    fun pick(position: LatLng, name: String) {
        focus.clearFocus()
        onPick(position, name)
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
        coordinatesIn(q)?.let {
            pick(it, "")
            return
        }
        badCoordinates = looksLikeCoordinates(q)
        if (badCoordinates || !placeSearch.available) return
        focus.clearFocus()
        searchJob?.cancel()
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
                        // Said for TalkBack too: the results themselves are outside the live region.
                        status = found.format(outcome.places.size)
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

    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    Column(modifier.fillMaxSize().blockOverlayTouch().background(StuntColors.Background).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val back = stringResource(R.string.search_close)
            Box(
                Modifier.size(48.dp).semantics { contentDescription = back }.clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Text("‹", style = ReadoutStyle.copy(fontSize = 28.sp), color = StuntColors.Brand)
            }
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    badCoordinates = false
                    draft = null // typing means searching, not naming
                    // Results and an in-flight search answer the old words, not these (issue #40).
                    if (searchResults.edited(it)) {
                        searchJob?.cancel()
                        searchJob = null
                        status = null
                        searchQuip = null
                    }
                },
                singleLine = true,
                isError = badCoordinates,
                placeholder = {
                    Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                colors = inkFieldColors(),
                modifier = Modifier.weight(1f).focusRequester(field).testTag("search_field"),
            )
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            val form = draft
            if (form != null) {
                BackHandler { draft = null }
                PlaceForm(
                    draft = form,
                    existing = places.favouriteAt(form.position) != null,
                    onName = { draft = form.copy(name = it) },
                    actions = actions,
                    onDone = { draft = null },
                )
                return@Column
            }
            val coordinates = remember(query) { coordinatesIn(query) }
            when {
                coordinates != null -> ResultRow(stringResource(R.string.search_go_to), coordinates.format()) { pick(coordinates, "") }
                query.isNotBlank() && (placeSearch.available || looksLikeCoordinates(query)) -> EfButton(
                    stringResource(if (searching) R.string.picker_search_cancel else R.string.picker_search),
                    onClick = if (searching) ::cancelSearch else ::search,
                    style = if (searching) EfButtonStyle.Secondary else EfButtonStyle.Primary,
                )
                !placeSearch.available ->
                    Text(stringResource(R.string.picker_no_geocoder), style = MaterialTheme.typography.bodySmall, color = ink.text)
            }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                if (badCoordinates) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(if (looksLikeCoordinates(query)) R.string.search_out_of_range else R.string.picker_bad_input), style = UnitStyle, color = StuntColors.Failed)
                    Spacer(Modifier.height(2.dp))
                    Text(CopyCatalog.quip(QuipContext.COORDINATE_ERROR).text, style = MaterialTheme.typography.bodySmall, color = ink.text2)
                }
                status?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = UnitStyle, color = ink.text)
                    searchQuip?.let { quip ->
                        Spacer(Modifier.height(2.dp))
                        Text(CopyCatalog.quip(quip).text, style = MaterialTheme.typography.bodySmall, color = ink.text2)
                    }
                }
            }
            results.forEach { place ->
                ResultRow(place.name, place.detail) { searchResults.take(place)?.let { pick(it.position, it.name) } }
            }
            if (query.isBlank()) {
                PlaceList(
                    places = places,
                    onPick = { pick(it.position, it.name) },
                    onEdit = {
                        focus.clearFocus()
                        draft = PlaceDraft(it.position, it.label)
                    },
                    onClearRecents = actions.clearRecents,
                )
            }
            if (placesWriteFailed) PlacesNotSaved()
        }
    }
}

/** Every saved place: a tap picks it, 編輯 renames or deletes a favourite. */
@Composable
private fun PlaceList(places: SavedPlaces, onPick: (SavedPlace) -> Unit, onEdit: (SavedPlace) -> Unit, onClearRecents: () -> Unit) {
    val ink = LocalInk.current
    val heading = @Composable { text: String ->
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = ink.text,
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() },
        )
    }
    heading(stringResource(R.string.places_favourites_title, places.favourites.size, SavedPlaces.MAX_FAVOURITES))
    if (places.favourites.isEmpty()) {
        Text(stringResource(R.string.places_favourites_none), style = MaterialTheme.typography.bodySmall, color = ink.text2)
    }
    places.favourites.forEach { place ->
        key(place.key) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { PlaceRow(place, favourite = true) { onPick(place) } }
                val edit = stringResource(R.string.places_edit_a11y, place.label)
                Box(
                    Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = edit }
                        .clickable(role = Role.Button) { onEdit(place) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.places_edit), style = UnitStyle, color = StuntColors.Brand)
                }
            }
        }
    }
    if (places.recents.isNotEmpty()) {
        heading(stringResource(R.string.places_recents_title))
        places.recents.forEach { place -> key(place.key) { PlaceRow(place, favourite = false) { onPick(place) } } }
        Spacer(Modifier.height(8.dp))
        EfButton(stringResource(R.string.places_clear_recents), onClick = onClearRecents)
    }
    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.places_stored_note), style = MaterialTheme.typography.bodySmall, color = ink.text2)
}

@Composable
private fun PlaceRow(place: SavedPlace, favourite: Boolean, onClick: () -> Unit) =
    ResultRow((if (favourite) "★ " else "") + place.label, if (place.name.isEmpty()) "" else place.position.format(), onClick)

@Composable
private fun ResultRow(name: String, detail: String, onClick: () -> Unit) {
    val ink = LocalInk.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = ink.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = ink.text2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("›", style = ReadoutStyle, color = ink.text2)
    }
}

/** Where the map will be, while its style loads. */
@Composable
internal fun MapLoading(animationsActive: Boolean, modifier: Modifier = Modifier) {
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
