package dev.stuntloc.ui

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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import kotlin.math.abs

/** The favourite being named: a new one or, when [position] is a favourite already, that one. */
internal data class PlaceDraft(val position: LatLng, val name: String)

/** One point, so it may go into the Activity's saved state (a route's points may not). */
internal val PlaceDraftSaver = listSaver<PlaceDraft?, Any>(
    save = { d -> if (d == null) emptyList() else listOf(d.position.lat, d.position.lon, d.name) },
    restore = { v -> if (v.size == 3) PlaceDraft(LatLng(v[0] as Double, v[1] as Double), v[2] as String) else null },
)

/**
 * The point the star saves and 設為目標 sets. The map gives its centre back with rounding noise, which could turn the
 * last decimal shown and make one place two, so a camera still on [picked] or [target] means that very point. Without a
 * map it is only a point picked on this visit.
 */
internal fun pointUnderCrosshair(centre: LatLng?, picked: LatLng?, target: LatLng): LatLng? =
    if (centre == null) picked else listOfNotNull(picked, target).firstOrNull { it.isAbout(centre) } ?: centre

/** Within half of the last decimal shown, about 5 cm. */
private fun LatLng.isAbout(other: LatLng): Boolean = abs(lat - other.lat) < 5e-7 && abs(lon - other.lon) < 5e-7

/** Favourites then recents on one line that scrolls sideways; 管理 stays at its end. 48dp high at normal font size. */
@Composable
internal fun SavedPlacesRow(places: SavedPlaces, managing: Boolean, onPick: (SavedPlace) -> Unit, onManage: () -> Unit) {
    val ink = LocalInk.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            places.favourites.forEach { key(it.key) { PlaceChip(it, favourite = true) { onPick(it) } } }
            places.recents.forEach { key(it.key) { PlaceChip(it, favourite = false) { onPick(it) } } }
        }
        val label = stringResource(R.string.places_manage_a11y)
        val state = stringResource(if (managing) R.string.state_expanded else R.string.state_collapsed)
        Box(
            Modifier
                .padding(start = 4.dp)
                .widthIn(min = 48.dp)
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = state
                }
                .clickable(role = Role.Button, onClick = onManage),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.places_manage) + if (managing) " ▴" else " ▾",
                style = UnitStyle,
                color = ink.text2,
                maxLines = 1,
            )
        }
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

/** What 管理 opens: every favourite with its way to rename and delete, and 清除最近. */
@Composable
internal fun ManagePlaces(places: SavedPlaces, onEdit: (SavedPlace) -> Unit, onClearRecents: () -> Unit) {
    val ink = LocalInk.current
    Text(
        stringResource(R.string.places_favourites_title, places.favourites.size, SavedPlaces.MAX_FAVOURITES),
        style = MaterialTheme.typography.titleSmall,
        color = ink.text,
        modifier = Modifier.padding(vertical = 4.dp).semantics { heading() },
    )
    if (places.favourites.isEmpty()) {
        Text(stringResource(R.string.places_favourites_none), style = MaterialTheme.typography.bodySmall, color = ink.text2)
    }
    places.favourites.forEach { place ->
        key(place.key) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.places_edit_a11y)) { onEdit(place) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(place.label, style = MaterialTheme.typography.bodyLarge, color = ink.text)
                    if (place.name.isNotEmpty()) Text(place.position.format(), style = UnitStyle, color = ink.text2)
                }
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.places_edit) + " ›", style = UnitStyle, color = ink.text2)
            }
        }
    }
    if (places.recents.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        EfButton(stringResource(R.string.places_clear_recents), onClick = onClearRecents)
    }
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.places_stored_note), style = MaterialTheme.typography.bodySmall, color = ink.text2)
}

/**
 * Names a favourite. In the page, not a dialog: a dialog would lie over the stop key. For the same reason it does not
 * open the keyboard by itself; the name is filled in already, so 儲存 is often all that is left to do.
 */
@Composable
internal fun PlaceForm(
    draft: PlaceDraft,
    existing: Boolean,
    onName: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    val ink = LocalInk.current
    // The star is under the map and this opens above it, out of sight where the page scrolls.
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
        val cancel = @Composable { m: Modifier -> EfButton(stringResource(R.string.places_cancel), onCancel, m) }
        val keys = listOfNotNull(save, delete.takeIf { existing }, cancel)
        // Large font: two characters no longer fit a third of the panel.
        if (LocalDensity.current.fontScale > 1.6f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { keys.forEach { it(Modifier) } }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { keys.forEach { it(Modifier.weight(1f)) } }
        }
    }
}

/** Why the star did nothing. Under the star, so out of sight where the page scrolls: it scrolls itself into view. */
@Composable
internal fun FavouritesFull() {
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
internal fun StarKey(starred: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(if (starred) R.string.places_star_edit else R.string.places_star_add)
    Box(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .then(if (enabled) Modifier.neonOutline(StuntColors.Brand, PillShape) else Modifier.border(1.dp, StuntColors.Idle, PillShape))
            .clip(PillShape)
            .background(StuntColors.Surface)
            .semantics { contentDescription = description }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (starred) "★" else "☆",
            style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
            color = if (enabled) StuntColors.Brand else StuntColors.TextSecondary,
        )
    }
}
