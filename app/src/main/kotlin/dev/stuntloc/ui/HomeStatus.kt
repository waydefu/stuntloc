package dev.stuntloc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.data.Settings
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.PushFreshness
import dev.stuntloc.mock.evaluatePushFreshness
import dev.stuntloc.mock.formatUptime
import dev.stuntloc.ring.PushRing
import dev.stuntloc.ui.components.DigitRoll
import dev.stuntloc.ui.components.FlagIndicator
import dev.stuntloc.ui.components.Glyph
import dev.stuntloc.ui.components.GlyphKey
import dev.stuntloc.ui.components.blockOverlayTouch
import dev.stuntloc.ui.components.neonOutline
import dev.stuntloc.ui.components.rememberFreshnessBadge
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.StuntStatus
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.statusColor
import java.util.Locale
import kotlinx.coroutines.delay



/**
 * The top of Home during a run (DESIGN.md §6.13): lamp, state and the isMock token, which are never hidden, and 詳細 with the
 * rest of the numbers.
 */
@Composable
internal fun StatusPlate(
    state: MockState,
    elapsedNowMs: State<Long>,
    glow: State<Float>?,
    meter: PushMeter,
    speed: String?,
    open: Boolean,
    onToggle: () -> Unit,
    onSettings: () -> Unit,
    maxDetails: Dp,
    modifier: Modifier = Modifier,
) {
    val running = state as? MockState.Running
    val badge by rememberFreshnessBadge(running, elapsedNowMs)
    val freshness = badge?.freshness
    val status = when {
        running == null -> state.toStatus()
        freshness == PushFreshness.Stalled -> StuntStatus.Pending
        freshness == PushFreshness.Stale -> StuntStatus.Failed
        running.verified -> StuntStatus.Running
        else -> StuntStatus.Pending
    }
    val label = when (state) {
        MockState.Starting -> stringResource(R.string.flag_starting)
        MockState.Stopping -> stringResource(R.string.flag_stopping)
        is MockState.Running -> when (freshness) {
            PushFreshness.Stalled -> stringResource(R.string.push_stalled_age, badge?.staleAgeSeconds ?: 0L)
            PushFreshness.Stale -> stringResource(R.string.push_stale_age, badge?.staleAgeSeconds ?: 0L)
            else -> stringResource(if (state.verified) R.string.strip_running_ok else R.string.strip_running_unverified)
        }
        else -> stringResource(R.string.flag_off)
    }
    val token = stringResource(
        when {
            running == null -> R.string.token_mock_idle
            freshness == PushFreshness.Stalled || freshness == PushFreshness.Stale -> R.string.token_mock_unknown
            running.verified -> R.string.token_mock_true
            else -> R.string.token_mock_unknown
        },
    )
    Column(
        modifier
            .fillMaxWidth()
            .blockOverlayTouch()
            .neonOutline(statusColor(status), PanelShape)
            .clip(PanelShape)
            .background(PlateFill),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FlagIndicator(
                status = status,
                glow = glow?.takeIf { running?.verified == true && freshness == PushFreshness.Fresh },
                label = label,
                token = token,
                modifier = Modifier.weight(1f).padding(vertical = 6.dp),
            )
            val opened = stringResource(if (open) R.string.state_expanded else R.string.state_collapsed)
            Box(
                Modifier
                    .testTag("home_details")
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics { stateDescription = opened }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.home_details) + if (open) " ▴" else " ▾",
                    style = UnitStyle,
                    color = StuntColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }
        if (open) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = maxDetails).verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReadoutCell(stringResource(R.string.hud_pushes), Modifier.weight(1.3f), extra = { PushMeterCells(meter, running != null) }) {
                        // The rolling digits cannot auto-size as CellValue does, so above 1.3× the count is set in 12sp.
                        val style = if (LocalDensity.current.fontScale > 1.3f) ReadoutStyle.copy(fontSize = 12.sp) else ReadoutStyle
                        DigitRoll(running?.let { String.format(Locale.ROOT, "%,d", it.pushCount) } ?: "—", style, StuntColors.TextPrimary)
                    }
                    val metres = stringResource(R.string.unit_metres)
                    ReadoutCell(stringResource(R.string.hud_accuracy), Modifier.weight(1f)) {
                        CellValue(running?.let { String.format(Locale.ROOT, "±%.1f %s", it.accuracyM, metres) } ?: "—")
                    }
                    ReadoutCell(stringResource(R.string.hud_uptime), Modifier.weight(1f)) { UptimeValue(running, elapsedNowMs) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (running != null) CoordTag(running.current)
                        if (speed != null) {
                            Text(
                                speed,
                                style = UnitStyle,
                                color = StuntColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp).testTag("route_now_playing_rate"),
                            )
                        }
                    }
                    GlyphKey(Glyph.Settings, stringResource(R.string.settings), onSettings)
                }
            }
        }
    }
}

/** A chamfered readout: head (and [extra], right-aligned) over a value drawn in its own layer. */
@Composable
private fun ReadoutCell(head: String, modifier: Modifier, extra: (@Composable () -> Unit)? = null, value: @Composable () -> Unit) {
    Column(
        modifier
            .semantics(mergeDescendants = true) {}
            .neonOutline(StuntColors.NeonDim, CellShape, 1.dp)
            .clip(CellShape)
            .background(PlateFill)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(head, style = UnitStyle, color = StuntColors.TextSecondary, modifier = Modifier.weight(1f))
            extra?.invoke()
        }
        // Own layer: the value changes every second, and must not re-record the glowing outline around it.
        Box(Modifier.graphicsLayer()) { value() }
    }
}

/** At large fonts the value shrinks to the cell instead of losing its last digits; it never gets below 12dp. */
@Composable
private fun CellValue(text: String) {
    Text(
        text,
        style = ReadoutStyle,
        color = StuntColors.TextPrimary,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = ReadoutStyle.fontSize, stepSize = 0.5.sp),
    )
}

/** Isolated so only this value recomposes on each monotonic second. */
@Composable
private fun UptimeValue(running: MockState.Running?, elapsedNowMs: State<Long>) {
    CellValue(
        running?.let {
            formatUptime(
                evaluatePushFreshness(
                    nowElapsedMs = elapsedNowMs.value,
                    startedAtElapsedMs = it.startedAtElapsedMs,
                    lastPushElapsedMs = it.lastPushElapsedMs,
                ).uptimeSeconds,
            )
        } ?: "—",
    )
}

/**
 * The last [METER_CELLS] wall-clock seconds, oldest first: amber = a push was seen in that second, red = part of a
 * silence of two seconds or more, outline = not watched or a single quiet second.
 */
@Composable
private fun PushMeterCells(meter: PushMeter, running: Boolean) {
    Spacer(
        Modifier
            .size(width = METER_CELL * METER_CELLS + METER_GAP * (METER_CELLS - 1), height = METER_CELL)
            .graphicsLayer()
            .drawBehind {
                meter.version.intValue // redraw when a push lands mid-second
                val now = meter.now.longValue
                val cell = size.height
                val step = cell + METER_GAP.toPx()
                val outline = Stroke(1.dp.toPx())
                for (k in 0 until METER_CELLS) {
                    val s = now - (METER_CELLS - 1) + k
                    val at = Offset(k * step, 0f)
                    val box = Size(cell, cell)
                    when (if (running) meter.ring.cellAt(Math.floorMod(s, 60L).toInt(), now) else PushRing.Cell.Unseen) {
                        PushRing.Cell.Lit -> drawRect(StuntColors.Brand, at, box)
                        PushRing.Cell.Gap -> drawRect(StuntColors.Failed, at, box)
                        else -> drawRect(StuntColors.NeonDim, at + Offset(0.5f, 0.5f), Size(cell - 1f, cell - 1f), style = outline)
                    }
                }
            },
    )
}

/** The push meter's clock: the current epoch second, and a counter bumped when a push is observed. */
internal class PushMeter {
    val ring = PushRing()
    val now = mutableLongStateOf(System.currentTimeMillis() / 1000)
    val version = mutableIntStateOf(0)
}

/** Ticks once per wall-clock second and watches the push count, only while [live]; otherwise the meter is still. */
@Composable
internal fun rememberPushMeter(running: MockState.Running?, live: Boolean): PushMeter {
    val meter = remember { PushMeter() }
    val count = rememberUpdatedState(running?.pushCount)
    if (live) {
        LaunchedEffect(Unit) {
            try {
                while (true) {
                    val ms = System.currentTimeMillis()
                    meter.now.longValue = ms / 1000
                    count.value?.let { meter.ring.observe(ms / 1000, it) }
                    delay(1000 - ms % 1000)
                }
            } finally {
                meter.ring.pause()
            }
        }
        LaunchedEffect(Unit) {
            snapshotFlow { count.value }.collect { c ->
                if (c != null) {
                    meter.ring.observe(System.currentTimeMillis() / 1000, c)
                    meter.version.intValue++
                }
            }
        }
    }
    return meter
}

/**
 * The latest pushed coordinates.
 *
 * Label, latitude and longitude wrap as three pieces: at large font sizes the one line does not fit a phone and
 * the longitude's last digits were cut off (issue #39). Each number stays whole, sign and six decimals; the
 * coordinate is read out as one value.
 */
@Composable
internal fun CoordTag(shown: LatLng, modifier: Modifier = Modifier) {
    val lat = shown.formatLat()
    val lon = shown.formatLon()
    FlowRow(
        modifier
            .testTag("home_coord_tag")
            .semantics(mergeDescendants = true) { contentDescription = "$lat, $lon" }
            .clip(PillShape)
            .background(PlateFill)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.band_latest),
            style = UnitStyle,
            color = StuntColors.TextSecondary,
        )
        DigitRoll("$lat,", CoordStyle, StuntColors.TextPrimary, Modifier.testTag("home_coord_lat").graphicsLayer(), describe = false)
        DigitRoll(lon, CoordStyle, StuntColors.TextPrimary, Modifier.testTag("home_coord_lon").graphicsLayer(), describe = false)
    }
}

private fun MockState.toStatus(): StuntStatus = when (this) {
    MockState.Idle -> StuntStatus.Idle
    MockState.Starting,
    MockState.Stopping,
    MockState.NeedLocationPermission,
    MockState.NeedLocationEnabled,
    MockState.NeedDevOptionsSelection,
    -> StuntStatus.Pending
    is MockState.Running -> if (verified) StuntStatus.Running else StuntStatus.Pending
    is MockState.Failed -> if (needsCleanup) StuntStatus.Pending else StuntStatus.Failed
}

/** Behind words that stand on the map. */
internal val PlateFill = StuntColors.Surface.copy(alpha = 0.92f)
private val CellShape = CutCornerShape(5.dp)
private val CoordStyle = ReadoutStyle.copy(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp)
private const val METER_CELLS = 8
private val METER_CELL = 7.dp
private val METER_GAP = 2.dp
