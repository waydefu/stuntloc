package dev.stuntloc.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.data.Settings
import dev.stuntloc.mock.MockService
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.ActiveRoute
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.RoutePayloadStore
import dev.stuntloc.route.GpxTrack
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.EfSegmented
import dev.stuntloc.ui.components.Segment
import dev.stuntloc.ui.components.inkSwitchColors
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.statusText
import dev.stuntloc.ui.theme.UnitStyle
import java.util.Locale

/** Speed presets in km/h. Presets instead of a free slider: the useful speeds are a handful, and a tap is faster. */
private val PRESETS = listOf(
    R.string.route_walk to 5.0,
    R.string.route_run to 10.0,
    R.string.route_bike to 20.0,
    R.string.route_car to 50.0,
    R.string.route_fast to 100.0,
)

/** What 沿路線推送 starts: a track with its elevations and times, and how to play it. */
data class RouteStart(
    val track: GpxTrack,
    /** The constant speed, or the recording's average with [recordedPace]. */
    val speedMps: Double,
    val loop: Boolean,
    val label: String?,
    val recordedPace: Boolean,
)

/**
 * Import a GPX file and play one of its tracks back.
 *
 * Parsing goes through core's GpxParser, which treats the file as untrusted input: DOCTYPE rejected (XXE), size
 * capped, malformed points skipped. Reading happens on the IO dispatcher.
 */
@Composable
fun RouteScreen(
    state: MockState,
    settings: Settings,
    onSpeedChange: (Double) -> Unit,
    onLoopChange: (Boolean) -> Unit,
    onStart: (RouteStart) -> Unit,
    modifier: Modifier = Modifier,
    onStop: (() -> Unit)? = null,
    lastImportedRouteFile: String? = null,
    playbackWriteError: Boolean = false,
    playbackWritePending: Boolean = false,
    /** Null when this Activity has no failed request to resubmit (issue #53). */
    onRetryWrite: (() -> Unit)? = {},
    activeRoute: ActiveRoute? = null,
) {
    val context = LocalContext.current
    val running = state as? MockState.Running
    // What plays is the run's own route, never the draft below it: the draft may be another file by now (issue #42).
    val playing = activeRoute?.takeIf { running?.source == MockSource.Route }
    val draft by RouteDraftStore.state.collectAsStateWithLifecycle()
    val tracks = draft.tracks
    val selected = draft.selectedIndex
    val loadedFileName = draft.loadedFileName
    val importError = draft.importError
    val importing = draft.importing
    // Only a track with usable times can follow them; the switch is offered for those alone.
    val recordedMs = tracks.getOrNull(selected)?.recordedMs
    val recordedPace = draft.recordedPace && recordedMs != null
    val clearedFile = clearedAfterProcessDeathFile(lastImportedRouteFile, draft)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        RouteDraftStore.importGpx(context.applicationContext, uri)
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (playing != null && running != null) {
            NowPlaying(playing, running, onStop = { onStop?.invoke() ?: MockService.stop(context) })
            Spacer(Modifier.height(14.dp))
        }
        EfPanel(index = "01", code = "ROUTE // GPX IMPORT", title = stringResource(R.string.route_import_title), order = 0) {
            val ink = LocalInk.current
            if (clearedFile != null) {
                Text(
                    stringResource(R.string.route_cleared_after_reclaim, clearedFile),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink.statusText(StuntColors.Pending),
                )
                Spacer(Modifier.height(6.dp))
            }
            if (tracks.isEmpty()) {
                Text(stringResource(R.string.route_empty), style = MaterialTheme.typography.bodyMedium, color = ink.text2)
            } else {
                loadedFileName?.let { file ->
                    Text(stringResource(R.string.route_loaded_file, file), style = UnitStyle, color = ink.text2)
                    Spacer(Modifier.height(6.dp))
                }
                // Bound the nested scrolling viewport; only visible route rows are composed.
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).selectableGroup(),
                ) {
                    itemsIndexed(tracks) { i, item ->
                        TrackRow(
                            n = i + 1,
                            item = item,
                            speedKmh = settings.speedKmh,
                            recordedPace = draft.recordedPace,
                            selected = i == selected,
                            onClick = {
                                RouteDraftStore.update { prev ->
                                    if (i in prev.tracks.indices) prev.copy(selectedIndex = i) else prev
                                }
                            },
                        )
                    }
                }
            }
            importError?.let { (failedFile, reason) ->
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.route_parse_failed_file, failedFile, reason),
                    style = UnitStyle,
                    color = StuntColors.Failed,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    CopyCatalog.quip(QuipContext.GPX_PARSE_FAILED).text,
                    style = MaterialTheme.typography.bodySmall,
                    color = ink.text2,
                )
                if (tracks.isNotEmpty()) {
                    Text(
                        stringResource(
                            R.string.route_keeping_previous,
                            loadedFileName ?: stringResource(R.string.route_unnamed),
                        ),
                        style = UnitStyle,
                        color = ink.text2,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            // GPX has no reliable MIME type across file managers: accept anything and let the parser decide.
            EfButton(
                stringResource(if (importing) R.string.route_import_cancel else R.string.route_import),
                onClick = {
                    if (importing) RouteDraftStore.cancelImport()
                    else picker.launch(arrayOf("*/*"))
                },
            )
        }

        Spacer(Modifier.height(14.dp))

        EfPanel(
            index = "02",
            code = "PLAYBACK // RATE",
            title = stringResource(if (playing != null) R.string.route_playback_next_title else R.string.route_playback_title),
            order = 1,
        ) {
            val ink = LocalInk.current
            if (playing != null) {
                Text(stringResource(R.string.route_next_applies), style = UnitStyle, color = ink.text2)
                Spacer(Modifier.height(6.dp))
            }
            if (playbackWriteError) {
                // The failed value no longer counts (issue #41): the readout below is what a route will use.
                Text(stringResource(R.string.playback_write_failed), style = UnitStyle, color = StuntColors.Failed)
                if (onRetryWrite != null) {
                    Spacer(Modifier.height(6.dp))
                    EfButton(stringResource(R.string.settings_write_retry), onClick = onRetryWrite)
                }
                Spacer(Modifier.height(6.dp))
            }
            if (playbackWritePending) {
                Text(stringResource(R.string.settings_write_pending), style = UnitStyle, color = StuntColors.Pending)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (recordedPace) R.string.route_speed_average else R.string.route_speed),
                    style = UnitStyle,
                    color = ink.text2,
                    modifier = Modifier.weight(1f),
                )
                val shownKmh = if (recordedPace) averageKmh(tracks[selected]) else settings.speedKmh
                Text(String.format(Locale.ROOT, "%.0f km/h", shownKmh), style = ReadoutStyle.copy(fontWeight = FontWeight.Bold), color = ink.text)
            }
            Spacer(Modifier.height(10.dp))
            if (recordedPace) {
                Text(stringResource(R.string.route_recorded_pace_note), style = MaterialTheme.typography.bodySmall, color = ink.text2)
            } else {
                val labels = PRESETS.map { (label, kmh) -> Segment(stringResource(label), String.format(Locale.ROOT, "%.0f", kmh)) }
                EfSegmented(
                    options = labels,
                    selected = PRESETS.indexOfFirst { it.second == settings.speedKmh },
                    onSelect = { onSpeedChange(PRESETS[it].second) },
                )
            }
            Spacer(Modifier.height(12.dp))
            if (recordedMs != null) {
                SwitchRow(
                    stringResource(R.string.route_recorded_pace),
                    checked = recordedPace,
                    onChange = { on -> RouteDraftStore.update { it.copy(recordedPace = on) } },
                    modifier = Modifier.testTag("route_recorded_pace"),
                )
            }
            SwitchRow(stringResource(R.string.route_loop), checked = settings.loopRoute, onChange = onLoopChange)
        }

        val selectedTrack = tracks.getOrNull(selected)?.track
        val tooManyPoints = selectedTrack != null && selectedTrack.points.size > RoutePayloadStore.MAX_ROUTE_POINTS
        if (tooManyPoints) {
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.route_too_many_points, selectedTrack.points.size, RoutePayloadStore.MAX_ROUTE_POINTS),
                style = UnitStyle,
                color = StuntColors.Failed,
            )
        }
        Spacer(Modifier.height(14.dp))
        EfButton(
            // While a route plays, starting the selection replaces it from the beginning: the label says so.
            stringResource(if (playing != null) R.string.route_replace_start else R.string.route_start),
            style = EfButtonStyle.Primary,
            enabled = !importing && selected in tracks.indices && !tooManyPoints &&
                state !is MockState.Starting && state !is MockState.Stopping && !state.needsCleanup,
            onClick = {
                val item = tracks[selected]
                val (speedMps, loop) = routePlayback(settings)
                onStart(
                    RouteStart(
                        track = item.track,
                        speedMps = if (recordedPace) averageKmh(item) / 3.6 else speedMps,
                        loop = loop,
                        label = routeLabel(loadedFileName, selected + 1, item.track.name),
                        recordedPace = recordedPace,
                    ),
                )
            },
            modifier = Modifier.testTag("route_start_button"),
        )
        if (running != null && playing == null) {
            Spacer(Modifier.height(10.dp))
            EfButton(
                stringResource(R.string.route_stop),
                onClick = { onStop?.invoke() ?: MockService.stop(context) },
                modifier = Modifier.testTag("route_stop_button"),
            )
        }
    }
}

/**
 * File, track number and track name, as the route page lists them, for the run that plays them. The number is the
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

/** The route the current run plays, with its own speed and loop, its progress, and stop. */
@Composable
private fun NowPlaying(route: ActiveRoute, running: MockState.Running, onStop: () -> Unit) {
    EfPanel(index = "00", code = "ROUTE // NOW PLAYING", title = stringResource(R.string.route_now_playing_title), order = 0) {
        val ink = LocalInk.current
        Text(
            route.label ?: stringResource(R.string.route_unnamed),
            style = MaterialTheme.typography.bodyMedium,
            color = ink.text,
            modifier = Modifier.testTag("route_now_playing_label"),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(
                if (route.recordedPace) R.string.route_now_playing_recorded else R.string.route_now_playing_rate,
                String.format(Locale.ROOT, "%.0f", route.speedMps * 3.6),
                stringResource(if (route.loop) R.string.route_loop_on else R.string.route_loop_off),
            ),
            style = UnitStyle,
            color = ink.text2,
            modifier = Modifier.testTag("route_now_playing_rate"),
        )
        running.routeFraction?.let { fraction ->
            Spacer(Modifier.height(10.dp))
            RouteProgress(fraction, completed = running.routeCompleted)
        }
        Spacer(Modifier.height(12.dp))
        EfButton(
            stringResource(R.string.route_stop),
            onClick = onStop,
            modifier = Modifier.testTag("route_stop_button"),
        )
    }
}

/** "■ 進度 ■■■□□□ 58%": lemon, on the page background, only while a route plays. Same value as Home's SOURCE tile. */
@Composable
private fun RouteProgress(fraction: Float, completed: Boolean) {
    val label = stringResource(if (completed) R.string.route_completed else R.string.route_progress)
    val clamped = if (completed) 1f else fraction.coerceIn(0f, 1f)
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text("■ $label", style = UnitStyle, color = StuntColors.TextSecondary)
        Spacer(Modifier.width(10.dp))
        Spacer(
            Modifier.weight(1f).height(PROGRESS_CELL).drawBehind {
                // Square cells as many as fit: lit Brand for done, a NeonDim outline for the rest.
                val cell = PROGRESS_CELL.toPx()
                val gap = PROGRESS_GAP.toPx()
                val count = ((size.width + gap) / (cell + gap)).toInt().coerceAtLeast(1)
                val lit = (clamped * count).toInt()
                val stroke = Stroke(1.dp.toPx())
                val half = stroke.width / 2
                for (i in 0 until count) {
                    val x = i * (cell + gap)
                    if (i < lit) {
                        drawRect(StuntColors.Brand, Offset(x, 0f), Size(cell, cell))
                    } else {
                        drawRect(StuntColors.NeonDim, Offset(x + half, half), Size(cell - stroke.width, cell - stroke.width), style = stroke)
                    }
                }
            },
        )
        Spacer(Modifier.width(10.dp))
        Text(String.format(Locale.ROOT, "%d%%", (clamped * 100).toInt()), style = ReadoutStyle, color = StuntColors.TextPrimary)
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
    val metres = item.metres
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
                stringResource(R.string.route_points, track.points.size) + "  ·  " +
                    stringResource(R.string.route_length, String.format(Locale.ROOT, "%.2f", metres / 1000)) + "  ·  " +
                    stringResource(
                        R.string.route_duration,
                        duration(metres, if (recordedPace && item.recordedMs != null) averageKmh(item) else speedKmh),
                    ),
                style = UnitStyle,
                color = ink.text2,
            )
        }
        // Selected = amber end block (ref. 07), not amber text: amber on a light panel is unreadable.
        if (selected) Spacer(Modifier.width(6.dp).fillMaxHeight().background(StuntColors.Content))
    }
}

/** "1:05:30" style, for one traversal at the given speed. */
private fun duration(metres: Double, speedKmh: Double): String {
    if (speedKmh <= 0) return "—"
    val total = (metres / (speedKmh / 3.6)).toLong()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
}

/** Distance over the time the recording took, stops included. */
internal fun averageKmh(item: TrackSummary): Double =
    item.recordedMs?.let { ms -> item.metres / (ms / 1000.0) * 3.6 } ?: 0.0

private val PROGRESS_CELL = 8.dp
private val PROGRESS_GAP = 3.dp

/** Speed (m/s) and loop a route starts with: the console's settings, requested values included (issue #53). */
internal fun routePlayback(settings: Settings): Pair<Double, Boolean> = settings.speedKmh / 3.6 to settings.loopRoute
