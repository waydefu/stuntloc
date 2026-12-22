package dev.stuntloc.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsField
import dev.stuntloc.data.SettingsWriteStatus
import dev.stuntloc.data.WritePhase
import dev.stuntloc.mock.ActiveRoute
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.RoutePayloadStore
import dev.stuntloc.route.GpxTrack
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfSegmented
import dev.stuntloc.ui.components.Segment
import dev.stuntloc.ui.components.inkSwitchColors
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.statusText
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.launch



/** Speed presets in km/h. Presets instead of a free slider: the useful speeds are a handful, and a tap is faster. */
private val PRESETS = listOf(
    R.string.route_walk to 5.0,
    R.string.route_run to 10.0,
    R.string.route_bike to 20.0,
    R.string.route_car to 50.0,
    R.string.route_fast to 100.0,
)

/** What 開始 plays: a track with its elevations and times, and how to play it. */
data class RouteStart(
    val track: GpxTrack,
    /** The constant speed, or the recording's average with [recordedPace]. */
    val speedMps: Double,
    val loop: Boolean,
    val label: String?,
    val recordedPace: Boolean,
)

/** What 開始 plays with this [draft], or null while there is nothing it could play. */
internal fun routeStartOf(draft: RouteDraftState, settings: Settings): RouteStart? {
    val item = draft.tracks.getOrNull(draft.selectedIndex) ?: return null
    if (draft.importing || item.track.points.isEmpty() || item.track.points.size > RoutePayloadStore.MAX_ROUTE_POINTS) return null
    // Only a track with usable times can follow them.
    val recorded = draft.recordedPace && item.recordedMs != null
    val (speedMps, loop) = routePlayback(settings)
    return RouteStart(
        track = item.track,
        speedMps = if (recorded) averageKmh(item) / 3.6 else speedMps,
        loop = loop,
        label = routeLabel(draft.loadedFileName, draft.selectedIndex + 1, item.track.name),
        recordedPace = recorded,
    )
}

/**
 * 路線: import a GPX file, choose its track and how fast to play it.
 *
 * Parsing goes through core's GpxParser, which treats the file as untrusted input: DOCTYPE rejected (XXE), size
 * capped, malformed points skipped. Reading happens on the IO dispatcher.
 */
@Composable
internal fun RoutePanel(
    draft: RouteDraftState,
    settings: Settings,
    actions: StuntActions,
    writes: SettingsWriteStatus,
    retryableWrites: Set<SettingsField>,
    lastImportedFile: String?,
    /** Anything here was changed. */
    onChosen: () -> Unit,
) {
    val context = LocalContext.current
    val ink = LocalInk.current
    val tracks = draft.tracks
    val item = tracks.getOrNull(draft.selectedIndex)
    val recordedPace = draft.recordedPace && item?.recordedMs != null
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        onChosen()
        RouteDraftStore.importGpx(context.applicationContext, uri)
    }
    // GPX has no reliable MIME type across file managers: accept anything and let the parser decide.
    val import = { if (draft.importing) RouteDraftStore.cancelImport() else picker.launch(arrayOf("*/*")) }

    if (item == null) {
        clearedAfterProcessDeathFile(lastImportedFile, draft)?.let {
            Text(
                stringResource(R.string.route_cleared_after_reclaim, it),
                style = MaterialTheme.typography.bodyMedium,
                color = ink.statusText(StuntColors.Pending),
            )
            Spacer(Modifier.height(6.dp))
        }
        Text(
            stringResource(if (draft.importing) R.string.route_importing else R.string.route_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = ink.text2,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(10.dp))
        EfButton(
            stringResource(if (draft.importing) R.string.route_import_cancel else R.string.route_import),
            onClick = import,
            style = if (draft.importing) EfButtonStyle.Secondary else EfButtonStyle.Primary,
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                PanelTitle(draft.loadedFileName ?: item.track.name ?: stringResource(R.string.route_unnamed), Modifier.testTag("route_file"))
                Text(
                    if (draft.importing) stringResource(R.string.route_importing) else lengthAndTime(item, settings.speedKmh, recordedPace),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink.text2,
                )
            }
            Spacer(Modifier.width(12.dp))
            SmallKey(stringResource(if (draft.importing) R.string.route_import_cancel else R.string.route_change_file), import)
        }
    }
    draft.importError?.let { (failedFile, reason) ->
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.route_parse_failed_file, failedFile, reason), style = UnitStyle, color = StuntColors.Failed)
        Spacer(Modifier.height(2.dp))
        Text(CopyCatalog.quip(QuipContext.GPX_PARSE_FAILED).text, style = MaterialTheme.typography.bodySmall, color = ink.text2)
        if (tracks.isNotEmpty()) {
            Text(
                stringResource(R.string.route_keeping_previous, draft.loadedFileName ?: stringResource(R.string.route_unnamed)),
                style = UnitStyle,
                color = ink.text2,
            )
        }
    }
    if (item == null) return

    if (tracks.size > 1) {
        Spacer(Modifier.height(6.dp))
        // Bound the nested scrolling viewport; only visible route rows are composed.
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 180.dp).selectableGroup()) {
            itemsIndexed(tracks) { i, track ->
                TrackRow(
                    n = i + 1,
                    item = track,
                    speedKmh = settings.speedKmh,
                    recordedPace = draft.recordedPace,
                    selected = i == draft.selectedIndex,
                    onClick = {
                        if (i != draft.selectedIndex) onChosen()
                        RouteDraftStore.update { prev -> if (i in prev.tracks.indices) prev.copy(selectedIndex = i) else prev }
                    },
                )
            }
        }
    }
    if (item.track.points.size > RoutePayloadStore.MAX_ROUTE_POINTS) {
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.route_too_many_points, item.track.points.size, RoutePayloadStore.MAX_ROUTE_POINTS),
            style = UnitStyle,
            color = StuntColors.Failed,
        )
    }
    Spacer(Modifier.height(10.dp))
    if (recordedPace) {
        Text(
            stringResource(R.string.route_recorded_pace_note, String.format(Locale.ROOT, "%.0f", averageKmh(item))),
            style = MaterialTheme.typography.bodySmall,
            color = ink.text2,
        )
    } else {
        Text(stringResource(R.string.route_speed), style = UnitStyle, color = ink.text2, modifier = Modifier.padding(bottom = 4.dp))
        EfSegmented(
            options = PRESETS.map { (label, kmh) -> Segment(stringResource(label), String.format(Locale.ROOT, "%.0f", kmh)) },
            selected = PRESETS.indexOfFirst { it.second == settings.speedKmh },
            onSelect = {
                onChosen()
                actions.setSpeedKmh(PRESETS[it].second)
            },
        )
    }
    if (item.recordedMs != null) {
        SwitchRow(
            stringResource(R.string.route_recorded_pace),
            checked = recordedPace,
            onChange = { on ->
                onChosen()
                RouteDraftStore.update { it.copy(recordedPace = on) }
            },
            modifier = Modifier.testTag("route_recorded_pace"),
        )
    }
    SwitchRow(
        stringResource(R.string.route_loop),
        checked = settings.loopRoute,
        onChange = {
            onChosen()
            actions.setLoopRoute(it)
        },
    )
    val playback = setOf(SettingsField.Speed, SettingsField.Loop)
    if (playback.any { it in writes.failures }) {
        // The failed value no longer counts (issue #41): what is lit above is what a route will use.
        Text(stringResource(R.string.playback_write_failed), style = UnitStyle, color = StuntColors.Failed)
        if (playback.any { it in retryableWrites }) {
            Spacer(Modifier.height(6.dp))
            EfButton(stringResource(R.string.settings_write_retry), onClick = {
                onChosen()
                actions.retryFailedWrites()
            })
        }
    }
    if (playback.any { writes[it]?.phase == WritePhase.Pending }) {
        Text(stringResource(R.string.settings_write_pending), style = UnitStyle, color = StuntColors.Pending)
    }
}

/** A second action beside a line of text, no wider than its words. */
@Composable
private fun SmallKey(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(PillShape)
            .border(1.dp, StuntColors.ControlLine, PillShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = StuntColors.TextPrimary)
    }
}

/** The route a run plays: its name, how far it has come and how long it still takes. */
@Composable
internal fun RouteRun(route: ActiveRoute, running: MockState.Running, metres: Double?) {
    val fraction = if (running.routeCompleted) 1f else (running.routeFraction ?: 0f).coerceIn(0f, 1f)
    PanelTitle(route.label ?: stringResource(R.string.route_unnamed), Modifier.testTag("route_now_playing_label"))
    val left = metres?.let { secondsLeft(it, fraction, route.speedMps) }
    Text(
        when {
            running.routeCompleted -> stringResource(R.string.route_completed)
            left == null -> String.format(Locale.ROOT, "%d%%", (fraction * 100).toInt())
            else -> stringResource(R.string.route_left, (fraction * 100).toInt(), timeLabel(left))
        },
        style = MaterialTheme.typography.bodyLarge,
        color = StuntColors.TextSecondary,
        modifier = Modifier.testTag("route_progress"),
    )
    Spacer(Modifier.height(8.dp))
    Spacer(
        Modifier.fillMaxWidth().height(10.dp).drawBehind {
            val line = 1.dp.toPx()
            drawRect(StuntColors.Brand, size = Size(size.width * fraction, size.height))
            drawRect(StuntColors.ControlLine, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), style = Stroke(line))
        },
    )
}

/** Speed and loop of the route that plays, for 詳細. */
@Composable
internal fun rateLabel(route: ActiveRoute): String = stringResource(
    if (route.recordedPace) R.string.route_now_playing_recorded else R.string.route_now_playing_rate,
    String.format(Locale.ROOT, "%.0f", route.speedMps * 3.6),
    stringResource(if (route.loop) R.string.route_loop_on else R.string.route_loop_off),
)

/** Of this traversal, at its (average) speed; null when it does not move. */
internal fun secondsLeft(metres: Double, fraction: Float, speedMps: Double): Double? =
    if (speedMps > 0) metres * (1 - fraction) / speedMps else null

/**
 * File, track number and track name, as the panel lists them, for the run that plays them. The number is the
 * row's ("02"): unnamed or same-named tracks in one file are told apart by it alone (PR #55 review).
 */
internal fun routeLabel(fileName: String?, trackNumber: Int, trackName: String?): String =
    listOfNotNull(fileName?.takeIf { it.isNotBlank() }, "%02d".format(trackNumber), trackName?.takeIf { it.isNotBlank() })
        .joinToString(" · ")

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val ink = LocalInk.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = UnitStyle, color = ink.text2, modifier = Modifier.weight(1f))
        // The state in words too, not only in colour and thumb position (issue #64). TalkBack already reads
        // the switch's state from toggleable, so this word stays out of the reading.
        Text(
            stringResource(if (checked) R.string.switch_on else R.string.switch_off),
            style = UnitStyle,
            color = if (checked) StuntColors.Brand else StuntColors.SwitchOff,
            modifier = Modifier.padding(end = 8.dp).clearAndSetSemantics {},
        )
        Switch(checked = checked, onCheckedChange = null, colors = inkSwitchColors())
    }
}

@Composable
private fun TrackRow(
    n: Int,
    item: TrackSummary,
    speedKmh: Double,
    recordedPace: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val track = item.track
    val ink = LocalInk.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).height(IntrinsicSize.Min)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("%02d".format(n), style = UnitStyle.copy(fontWeight = FontWeight.Bold), color = if (selected) ink.text else ink.text2)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.name ?: stringResource(R.string.route_unnamed),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                color = ink.text,
            )
            Text(
                lengthAndTime(item, speedKmh, recordedPace),
                style = MaterialTheme.typography.bodySmall,
                color = ink.text2,
            )
        }
        // Selected = amber end block (ref. 07), not amber text: amber on a light panel is unreadable.
        if (selected) Spacer(Modifier.width(6.dp).fillMaxHeight().background(StuntColors.Content))
    }
}

/** "5.2 公里・約 31 分鐘", for one traversal. */
@Composable
private fun lengthAndTime(item: TrackSummary, speedKmh: Double, recordedPace: Boolean): String {
    val length = if (item.metres < 1000) {
        stringResource(R.string.length_metres, item.metres.roundToInt())
    } else {
        stringResource(R.string.length_km, String.format(Locale.ROOT, "%,.1f", item.metres / 1000))
    }
    val kmh = if (recordedPace && item.recordedMs != null) averageKmh(item) else speedKmh
    if (kmh <= 0) return length
    return stringResource(R.string.route_length_time, length, timeLabel(item.metres / (kmh / 3.6)))
}

/** Whole minutes, rounded up: "31 分鐘", "1 小時 5 分", and "不到 1 分鐘" for the last one. */
@Composable
private fun timeLabel(seconds: Double): String {
    if (seconds < 60) return stringResource(R.string.time_under_minute)
    val minutes = ceil(seconds / 60).toLong()
    return if (minutes < 60) stringResource(R.string.time_minutes, minutes) else stringResource(R.string.time_hours, minutes / 60, minutes % 60)
}

/** Distance over the time the recording took, stops included. */
internal fun averageKmh(item: TrackSummary): Double =
    item.recordedMs?.let { ms -> item.metres / (ms / 1000.0) * 3.6 } ?: 0.0

/** Speed (m/s) and loop a route starts with: the console's settings, requested values included (issue #53). */
internal fun routePlayback(settings: Settings): Pair<Double, Boolean> = settings.speedKmh / 3.6 to settings.loopRoute
