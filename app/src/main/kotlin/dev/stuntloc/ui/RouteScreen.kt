package dev.stuntloc.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.data.Settings
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.RouteWalker
import dev.stuntloc.route.GpxParser
import dev.stuntloc.route.GpxTrack
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfChip
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    settings: Settings,
    onSpeedChange: (Double) -> Unit,
    onLoopChange: (Boolean) -> Unit,
    onStart: (points: List<LatLng>, speedMps: Double, loop: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tracks by remember { mutableStateOf<List<GpxTrack>>(emptyList()) }
    var selected by remember { mutableIntStateOf(-1) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { GpxParser.parse(it) }
                        ?: error("cannot open file")
                }.getOrElse { Result.failure(it) }
            }
            result.fold(
                onSuccess = { tracks = it; selected = 0; error = null },
                onFailure = { error = it.message ?: it.javaClass.simpleName },
            )
        }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
        EfPanel(index = "01", code = "ROUTE // GPX IMPORT", title = stringResource(R.string.route_import_title), order = 0) {
            // GPX has no reliable MIME type across file managers: accept anything and let the parser decide.
            EfButton(stringResource(R.string.route_import), onClick = { picker.launch(arrayOf("*/*")) })
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.route_parse_failed, it), style = UnitStyle, color = StuntColors.Failed)
            }
            Spacer(Modifier.height(10.dp))
            if (tracks.isEmpty()) {
                Text(stringResource(R.string.route_empty), style = MaterialTheme.typography.bodyMedium, color = StuntColors.TextSecondary)
            } else {
                tracks.forEachIndexed { i, track ->
                    TrackRow(i + 1, track, settings.speedKmh, selected = i == selected, onClick = { selected = i })
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        EfPanel(index = "02", code = "PLAYBACK // RATE", title = stringResource(R.string.route_playback_title), order = 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.route_speed), style = UnitStyle, color = StuntColors.TextSecondary, modifier = Modifier.weight(1f))
                Text(String.format(Locale.ROOT, "%.0f km/h", settings.speedKmh), style = ReadoutStyle.copy(fontWeight = FontWeight.Bold), color = StuntColors.Brand)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PRESETS.forEach { (label, kmh) ->
                    EfChip(
                        label = stringResource(label),
                        value = String.format(Locale.ROOT, "%.0f", kmh),
                        selected = settings.speedKmh == kmh,
                        onClick = { onSpeedChange(kmh) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.route_loop), style = UnitStyle, color = StuntColors.TextSecondary, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.loopRoute,
                    onCheckedChange = onLoopChange,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = StuntColors.Brand,
                        checkedThumbColor = StuntColors.OnBrand,
                    ),
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        EfButton(
            stringResource(R.string.route_start),
            style = EfButtonStyle.Primary,
            enabled = selected in tracks.indices,
            onClick = { onStart(tracks[selected].positions, settings.speedKmh / 3.6, settings.loopRoute) },
        )
    }
}

@Composable
private fun TrackRow(n: Int, track: GpxTrack, speedKmh: Double, selected: Boolean, onClick: () -> Unit) {
    val metres = remember(track) { RouteWalker(track.positions).totalMetres }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("%02d".format(n), style = UnitStyle, color = if (selected) StuntColors.Brand else StuntColors.TextSecondary)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.name ?: stringResource(R.string.route_unnamed),
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) StuntColors.Brand else StuntColors.TextPrimary,
            )
            Text(
                stringResource(R.string.route_points, track.points.size) + "  ·  " +
                    stringResource(R.string.route_length, String.format(Locale.ROOT, "%.2f", metres / 1000)) + "  ·  " +
                    stringResource(R.string.route_duration, duration(metres, speedKmh)),
                style = UnitStyle,
                color = StuntColors.TextSecondary,
            )
        }
        if (selected) Text("◆", style = UnitStyle, color = StuntColors.Brand)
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
