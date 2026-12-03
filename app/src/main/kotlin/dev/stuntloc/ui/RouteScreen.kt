package dev.stuntloc.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.data.Settings
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.RouteWalker
import dev.stuntloc.mock.MockService
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.RoutePayloadStore
import dev.stuntloc.route.GpxParser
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
import dev.stuntloc.ui.theme.UnitStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Precomputed summary so TrackRow never constructs a RouteWalker during Composition. */
private data class TrackSummary(
    val track: GpxTrack,
    val metres: Double,
)

/** Speed presets in km/h. Presets instead of a free slider: the useful speeds are a handful, and a tap is faster. */
private val PRESETS = listOf(
    R.string.route_walk to 5.0,
    R.string.route_run to 10.0,
    R.string.route_bike to 20.0,
    R.string.route_car to 50.0,
    R.string.route_fast to 100.0,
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
    onStart: (points: List<LatLng>, speedMps: Double, loop: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tracks by remember { mutableStateOf<List<TrackSummary>>(emptyList()) }
    var selected by remember { mutableIntStateOf(-1) }
    var loadedFileName by remember { mutableStateOf<String?>(null) }
    var importError by remember { mutableStateOf<Pair<String, String>?>(null) }
    var importing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        if (importing) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            try {
                val (fileName, result) = withContext(Dispatchers.IO) {
                    val name = resolveDisplayName(context, uri)
                    val parsed = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { GpxParser.parse(it) }
                            ?: Result.failure(IllegalStateException("cannot open file"))
                    }.getOrElse { Result.failure(it) }
                    val summaries = parsed.map { list ->
                        list.map { track -> TrackSummary(track, RouteWalker(track.positions).totalMetres) }
                    }
                    name to summaries
                }
                result.fold(
                    onSuccess = {
                        tracks = it
                        selected = if (it.isNotEmpty()) 0 else -1
                        loadedFileName = fileName
                        importError = null
                    },
                    onFailure = {
                        // Keep the previously loaded valid tracks intact while surfacing which file failed.
                        importError = fileName to (it.message ?: it.javaClass.simpleName)
                    },
                )
            } finally {
                importing = false
            }
        }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
        EfPanel(index = "01", code = "ROUTE // GPX IMPORT", title = stringResource(R.string.route_import_title), order = 0) {
            val ink = LocalInk.current
            if (tracks.isEmpty()) {
                Text(stringResource(R.string.route_empty), style = MaterialTheme.typography.bodyMedium, color = ink.text2)
            } else {
                loadedFileName?.let { file ->
                    Text(stringResource(R.string.route_loaded_file, file), style = UnitStyle, color = ink.text2)
                    Spacer(Modifier.height(6.dp))
                }
                tracks.forEachIndexed { i, item ->
                    TrackRow(i + 1, item, settings.speedKmh, selected = i == selected, onClick = { selected = i })
                }
            }
            importError?.let { (failedFile, reason) ->
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.route_parse_failed_file, failedFile, reason),
                    style = UnitStyle,
                    color = StuntColors.Failed,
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
                stringResource(if (importing) R.string.route_importing else R.string.route_import),
                enabled = !importing,
                onClick = { picker.launch(arrayOf("*/*")) },
            )
        }

        Spacer(Modifier.height(14.dp))

        EfPanel(index = "02", code = "PLAYBACK // RATE", title = stringResource(R.string.route_playback_title), order = 1) {
            val ink = LocalInk.current
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.route_speed), style = UnitStyle, color = ink.text2, modifier = Modifier.weight(1f))
                Text(String.format(Locale.ROOT, "%.0f km/h", settings.speedKmh), style = ReadoutStyle.copy(fontWeight = FontWeight.Bold), color = ink.text)
            }
            Spacer(Modifier.height(10.dp))
            val labels = PRESETS.map { (label, kmh) -> Segment(stringResource(label), String.format(Locale.ROOT, "%.0f", kmh)) }
            EfSegmented(
                options = labels,
                selected = PRESETS.indexOfFirst { it.second == settings.speedKmh },
                onSelect = { onSpeedChange(PRESETS[it].second) },
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.route_loop), style = UnitStyle, color = ink.text2, modifier = Modifier.weight(1f))
                Switch(checked = settings.loopRoute, onCheckedChange = onLoopChange, colors = inkSwitchColors())
            }
        }

        val running = state as? MockState.Running
        running?.routeFraction?.let { fraction ->
            Spacer(Modifier.height(14.dp))
            RouteProgress(fraction, completed = running.routeCompleted)
        }
        val selectedTrack = tracks.getOrNull(selected)?.track
        val tooManyPoints = selectedTrack != null && selectedTrack.positions.size > RoutePayloadStore.MAX_ROUTE_POINTS
        if (tooManyPoints) {
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.route_too_many_points, selectedTrack.positions.size, RoutePayloadStore.MAX_ROUTE_POINTS),
                style = UnitStyle,
                color = StuntColors.Failed,
            )
        }
        Spacer(Modifier.height(14.dp))
        EfButton(
            stringResource(R.string.route_start),
            style = EfButtonStyle.Primary,
            enabled = !importing && selected in tracks.indices && !tooManyPoints &&
                state !is MockState.Starting && state !is MockState.Stopping,
            onClick = { onStart(tracks[selected].track.positions, settings.speedKmh / 3.6, settings.loopRoute) },
        )
        if (running != null) {
            Spacer(Modifier.height(10.dp))
            EfButton(
                stringResource(R.string.route_stop),
                onClick = { MockService.stop(context) },
            )
        }
    }
}

/** "■ 進度 ▇▇▇░░░ 58%": lemon, on the page background, only while a route plays. Same value as Home's SOURCE tile. */
@Composable
private fun RouteProgress(fraction: Float, completed: Boolean) {
    val label = stringResource(if (completed) R.string.route_completed else R.string.route_progress)
    val clamped = if (completed) 1f else fraction.coerceIn(0f, 1f)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("■ $label", style = UnitStyle, color = StuntColors.TextSecondary)
        Spacer(Modifier.width(10.dp))
        Spacer(
            Modifier.weight(1f).height(6.dp).drawBehind {
                drawRect(StuntColors.GridLine)
                drawRect(StuntColors.Brand, size = Size(size.width * clamped, size.height))
            },
        )
        Spacer(Modifier.width(10.dp))
        Text(String.format(Locale.ROOT, "%d%%", (clamped * 100).toInt()), style = ReadoutStyle, color = StuntColors.TextPrimary)
    }
}

@Composable
private fun TrackRow(n: Int, item: TrackSummary, speedKmh: Double, selected: Boolean, onClick: () -> Unit) {
    val track = item.track
    val metres = item.metres
    val ink = LocalInk.current
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(onClick = onClick).padding(vertical = 8.dp),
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
                    stringResource(R.string.route_duration, duration(metres, speedKmh)),
                style = UnitStyle,
                color = ink.text2,
            )
        }
        // Selected = amber end block (ref. 07), not amber text: amber on a light panel is unreadable.
        if (selected) Spacer(Modifier.width(6.dp).fillMaxHeight().background(StuntColors.Content))
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    cursor.getString(idx)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
                }
            }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: uri.toString()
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
