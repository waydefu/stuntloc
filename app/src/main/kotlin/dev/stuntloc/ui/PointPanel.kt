package dev.stuntloc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.data.SavedPlace
import dev.stuntloc.data.SavedPlaces
import dev.stuntloc.geo.LatLng
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.inkFieldColors
import dev.stuntloc.ui.components.neonOutline
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle



/** The favourite being named: a new one or, when [position] is a favourite already, that one. */
internal data class PlaceDraft(val position: LatLng, val name: String)

/** One point, so it may go into the Activity's saved state (a route's points may not). */
internal val PlaceDraftSaver = listSaver<PlaceDraft?, Any>(
    save = { d -> if (d == null) emptyList() else listOf(d.position.lat, d.position.lon, d.name) },
    restore = { v -> if (v.size == 3) PlaceDraft(LatLng(v[0] as Double, v[1] as Double), v[2] as String) else null },
)

/** The name shown for [point]: the one it is saved under, the one it was found by, or what it is. */
@Composable
internal fun placeTitle(places: SavedPlaces, point: LatLng, foundAs: String): String =
    places.nameAt(point)?.ifEmpty { null } ?: foundAs.ifEmpty { null } ?: stringResource(R.string.point_unnamed)

/**
 * 定點: the point under the crosshair, by name and coordinates, and the star that saves it. [live] gives the middle of the
 * map while it is dragged; only the lines that show it follow it frame by frame.
 */
@Composable
internal fun PointPanel(
    point: LatLng,
    live: () -> LatLng?,
    name: String,
    places: SavedPlaces,
    actions: StuntActions,
    /** The name form, while it is open. */
    draft: PlaceDraft?,
    onDraft: (PlaceDraft?) -> Unit,
    placesWriteFailed: Boolean,
    /** Back closes the name form; not while something else is on top. */
    backEnabled: Boolean,
) {
    var refusedFull by remember { mutableStateOf(false) }
    val title = placeTitle(places, point, name)
    BackHandler(enabled = backEnabled && draft != null) { onDraft(null) }
    // Another point: the form was about the one before.
    LaunchedEffect(point) { if (draft?.position != point) onDraft(null) }
    if (draft != null) {
        PlaceForm(
            draft = draft,
            existing = places.favouriteAt(draft.position) != null,
            onName = { onDraft(draft.copy(name = it)) },
            actions = actions,
            onDone = { onDraft(null) },
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) { LivePoint(point, live, title) }
            Spacer(Modifier.width(12.dp))
            StarKey(starred = places.favouriteAt(point) != null) {
                refusedFull = places.full && places.favouriteAt(point) == null
                if (!refusedFull) onDraft(PlaceDraft(point, places.nameAt(point)?.ifEmpty { null } ?: name.ifEmpty { point.format() }))
            }
        }
    }
    if (refusedFull && places.full) FavouritesFull()
    if (placesWriteFailed) PlacesNotSaved()
}

@Composable
private fun LivePoint(point: LatLng, live: () -> LatLng?, title: String) {
    val now = live()
    PointLines(if (now == null) title else stringResource(R.string.point_unnamed), now ?: point)
}

/** A change to the saved places did not reach the disk. */
@Composable
internal fun PlacesNotSaved() {
    Spacer(Modifier.height(6.dp))
    Text(
        stringResource(R.string.places_write_failed),
        style = MaterialTheme.typography.bodySmall,
        color = StuntColors.Failed,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Favourites then recents over the map, on one line that scrolls sideways. 48dp high at normal font size. */
@Composable
internal fun PlaceChips(places: SavedPlaces, onPick: (SavedPlace) -> Unit) {
    if (places.isEmpty) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        places.favourites.forEach { key(it.key) { PlaceChip(it, favourite = true) { onPick(it) } } }
        places.recents.forEach { key(it.key) { PlaceChip(it, favourite = false) { onPick(it) } } }
    }
}

/** 36dp to look at, 48dp to touch. The name is never cut: the row scrolls. */
@Composable
private fun PlaceChip(place: SavedPlace, favourite: Boolean, onClick: () -> Unit) {
    val ink = LocalInk.current
    val description = stringResource(if (favourite) R.string.places_favourite_a11y else R.string.places_recent_a11y, place.label)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.places_pick_a11y), onClick = onClick)
            .padding(vertical = 6.dp)
            .clip(PillShape)
            .background(PlateFill)
            .border(1.dp, StuntColors.ControlLine, PillShape),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (favourite) {
                Text("★", style = MaterialTheme.typography.bodySmall, color = StuntColors.Brand)
                Spacer(Modifier.width(4.dp))
            }
            Text(place.label, style = MaterialTheme.typography.bodySmall, color = ink.text, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * Names a favourite, in the sheet or the search page. It does not open the keyboard by itself: the name is filled in already,
 * so 儲存 is often all that is left to do.
 */
@Composable
internal fun PlaceForm(
    draft: PlaceDraft,
    existing: Boolean,
    onName: (String) -> Unit,
    actions: StuntActions,
    onDone: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val done = {
        focus.clearFocus()
        onDone()
    }
    val onSave = {
        actions.saveFavourite(draft.position, draft.name)
        done()
    }
    val onDelete = {
        actions.deleteFavourite(draft.position)
        done()
    }
    val ink = LocalInk.current
    // It may open out of sight where the page scrolls.
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(draft.position) { requester.bringIntoView() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        Text(
            stringResource(if (existing) R.string.places_form_edit else R.string.places_form_add),
            style = MaterialTheme.typography.titleSmall,
            color = ink.text,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(draft.position.format(), style = UnitStyle, color = ink.text2)
        OutlinedTextField(
            value = draft.name,
            onValueChange = { onName(it.take(SavedPlaces.MAX_NAME_LENGTH)) },
            singleLine = true,
            label = { Text(stringResource(R.string.places_name), style = UnitStyle) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSave() }),
            colors = inkFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        val save = @Composable { m: Modifier ->
            EfButton(stringResource(R.string.settings_save), onSave, m, style = EfButtonStyle.Primary)
        }
        val delete = @Composable { m: Modifier -> EfButton(stringResource(R.string.places_delete), onDelete, m) }
        val cancel = @Composable { m: Modifier -> EfButton(stringResource(R.string.places_cancel), done, m) }
        val keys = listOfNotNull(save, delete.takeIf { existing }, cancel)
        // Large font: two characters no longer fit a third of the panel.
        if (LocalDensity.current.fontScale > 1.6f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { keys.forEach { it(Modifier) } }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { keys.forEach { it(Modifier.weight(1f)) } }
        }
    }
}

/** Why the star did nothing. It may be out of sight where the sheet scrolls: it scrolls itself into view. */
@Composable
private fun FavouritesFull() {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { requester.bringIntoView() }
    Text(
        stringResource(R.string.places_full, SavedPlaces.MAX_FAVOURITES),
        style = MaterialTheme.typography.bodySmall,
        color = StuntColors.Pending,
        modifier = Modifier.bringIntoViewRequester(requester).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** ☆ saves the point under the crosshair, ★ means it is saved and opens it for renaming or deleting. */
@Composable
private fun StarKey(starred: Boolean, onClick: () -> Unit) {
    val description = stringResource(if (starred) R.string.places_star_edit else R.string.places_star_add)
    Box(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .neonOutline(StuntColors.Brand, PillShape)
            .clip(PillShape)
            .background(StuntColors.Surface)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (starred) "★" else "☆",
            style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
            color = StuntColors.Brand,
        )
    }
}
