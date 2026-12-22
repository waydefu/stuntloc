package dev.stuntloc.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.PushFreshness
import dev.stuntloc.mock.evaluatePushFreshness
import dev.stuntloc.mock.formatUptime
import dev.stuntloc.ring.PushRing
import dev.stuntloc.ui.components.ArcKey
import dev.stuntloc.ui.components.DigitRoll
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.FlagIndicator
import dev.stuntloc.ui.components.KEY_MARGIN
import dev.stuntloc.ui.components.KeyLook
import dev.stuntloc.ui.components.MenuTile
import dev.stuntloc.ui.components.blockOverlayTouch
import dev.stuntloc.ui.components.focusOutline
import dev.stuntloc.ui.components.isStoppable
import dev.stuntloc.ui.components.machinedKey
import dev.stuntloc.ui.components.neonOutline
import dev.stuntloc.ui.components.onCap
import dev.stuntloc.ui.components.rememberFreshnessBadge
import dev.stuntloc.ui.components.rememberKeyPose
import dev.stuntloc.ui.theme.MainKeyBottom
import dev.stuntloc.ui.theme.MainKeyHeight
import dev.stuntloc.ui.theme.MainKeyShape
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.StuntStatus
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.mainKeyWidth
import dev.stuntloc.ui.theme.rememberIsResumed
import dev.stuntloc.ui.theme.rememberMonotonicElapsedMs
import dev.stuntloc.ui.theme.rememberReducedMotion
import dev.stuntloc.ui.theme.rememberRunningMotion
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MaplibreMap

/**
 * The home screen (DESIGN.md §6.12): the map full screen, the status plate and three readouts on top, one amber dot
 * in the middle of the free map that sends out a ring for every push, and the thumb arc at the bottom: four keys
 * around the half-octagon start / stop key.
 *
 * The map is [HomeMapLayer], drawn by the app shell under every page. The camera keeps the shown point (the target,
 * or the latest push) under the dot. On a short, wide screen the keys stand beside the map instead of under it, so
 * start and stop never leave the screen; a short and narrow one, or above 1.3× font, stacks everything in one
 * scrolling column with a full-width main key over a 2×2 grid ([homeLayout]).
 *
 * Motion (§6.8): the pulse and the push meter read their values in draw lambdas, and run only while running,
 * RESUMED and not covered by an overlay. Reduced motion drops the pulse.
 */
@Composable
fun HomeScreen(
    state: MockState,
    target: LatLng,
    mapState: MapState?,
    onOpenPicker: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenDevOptions: () -> Unit,
    backgroundRestricted: Boolean,
    onAllowBackground: () -> Unit,
    notificationMissing: Boolean,
    onAllowNotifications: () -> Unit,
    keys: List<MenuTile>,
    modifier: Modifier = Modifier,
    styleError: String? = null,
    onRetryStyle: (() -> Unit)? = null,
    animationsActive: Boolean = true,
    onMapInsets: (PaddingValues) -> Unit = {},
    cleanupConfirmedAtMs: Long = 0L,
    targetWriteFailed: Boolean = false,
    /** Null when there is nothing to resubmit: the notice then offers to pick the target again (issue #53). */
    onRetryWrite: (() -> Unit)? = {},
    permissionHelp: PermissionHelp = PermissionHelp.Ask,
    onCancelGate: () -> Unit = {},
) {
    val running = state as? MockState.Running
    val cleanupConfirmed = rememberCleanupConfirmation(state, cleanupConfirmedAtMs)
    val live = running != null && rememberIsResumed() && animationsActive
    val motion = rememberRunningMotion(running != null && animationsActive)
    val elapsedNowMs = rememberMonotonicElapsedMs(running != null && animationsActive)
    val meter = rememberPushMeter(running, live)
    val pulse = rememberPulse(running?.pushCount, live, rememberReducedMotion())
    val density = LocalDensity.current

    // Where the free map is, written by onGloballyPositioned. The map's viewport insets follow it, which centres the
    // camera on the dot and keeps the attribution above the arc.
    val rootBounds = remember { mutableStateOf(Rect.Zero) }
    val areaBounds = remember { mutableStateOf(Rect.Zero) }
    val reportInsets by rememberUpdatedState(onMapInsets)
    LaunchedEffect(Unit) {
        snapshotFlow {
            val root = rootBounds.value
            val area = areaBounds.value
            if (root.isEmpty || area.isEmpty) {
                null
            } else {
                Rect(area.left - root.left, area.top - root.top, root.right - area.right, root.bottom - area.bottom)
            }
        }.collect { insets ->
            if (insets != null) {
                with(density) {
                    reportInsets(
                        PaddingValues.Absolute(
                            left = insets.left.coerceAtLeast(0f).toDp(),
                            top = insets.top.coerceAtLeast(0f).toDp(),
                            right = insets.right.coerceAtLeast(0f).toDp(),
                            bottom = insets.bottom.coerceAtLeast(0f).toDp(),
                        ),
                    )
                }
            }
        }
    }

    val shown = running?.current ?: target
    val currentPoint by rememberUpdatedState(shown)
    if (mapState != null) {
        LaunchedEffect(mapState) {
            snapshotFlow { currentPoint }.collectLatest { point ->
                // Keep the zoom the user pinched to. A pinch in progress is left alone and the point is applied once
                // it ends, so the camera never stays on a point the dot no longer shows; a newer point replaces it.
                while (mapState.isCameraMoving && mapState.cameraMoveReason == CameraMoveReason.Gesture) {
                    delay(GESTURE_POLL_MS)
                }
                mapState.setCameraPosition(cameraAt(point).copy(zoom = mapState.cameraPosition.zoom))
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { rootBounds.value = it.boundsInRoot() }) {
        val layout = homeLayout(maxWidth, maxHeight, density.fontScale)
        val stacked = layout == HomeLayout.Stacked
        val alerts = @Composable { m: Modifier ->
            Alerts(
                state, cleanupConfirmed, backgroundRestricted, onAllowBackground, notificationMissing, onAllowNotifications, m,
                targetWriteFailed = if (targetWriteFailed) target else null,
                onRetryWrite = onRetryWrite,
                onRepick = onOpenPicker,
                permissionHelp = permissionHelp,
                onCancelGate = onCancelGate,
            )
        }
        val mainKey = @Composable { m: Modifier ->
            MainKey(state, cleanupConfirmed, onStart, onStop, onRequestPermission, onOpenLocationSettings, onOpenDevOptions, m, permissionHelp)
        }
        val mapFailed = mapState == null && styleError != null

        val map = @Composable { size: Modifier ->
            Box(
                size
                    .fillMaxWidth()
                    // shortcut: in the stacked layout a half-scrolled window clips these bounds, so the dot drifts off the
                    // camera point until it scrolls back; fine for the small-screen fallback, revisit if it is not.
                    .onGloballyPositioned { areaBounds.value = it.boundsInRoot() },
            ) {
                // A tap on the map opens the picker; two fingers zoom it (issue #19 follow-up, 2026-12-16). With a map
                // the touch must reach it, so this layer is semantics only and the map's own click opens the picker
                // (HomeMapLayer); without one (style failed) it is the tap target itself. A sibling under the cards,
                // not their ancestor, so a tap or a TalkBack focus on a card never lands on it.
                val pickerLabel = stringResource(R.string.tab_picker)
                Spacer(
                    Modifier
                        .fillMaxSize()
                        .then(
                            // The stacked layout is one verticalScroll column, whose scroll node takes every touch
                            // before the map under it can (sibling hit testing stops at the first pointer-input
                            // hit): there the Spacer stays the tap target and the map does not zoom.
                            if (mapState == null || stacked) {
                                Modifier
                                    .semantics { contentDescription = pickerLabel }
                                    .clickable(role = Role.Button, onClickLabel = pickerLabel, onClick = onOpenPicker)
                            } else {
                                Modifier.semantics {
                                    contentDescription = pickerLabel
                                    role = Role.Button
                                    onClick(label = pickerLabel) { onOpenPicker(); true }
                                }
                            },
                        ),
                )
                if (mapFailed) {
                    // The base map is only scenery: without it the point being (or about to be) pushed is still read
                    // out under the error, so it can be checked offline (issue #38).
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        StyleError(styleError.orEmpty(), onRetryStyle, Modifier)
                        Spacer(Modifier.height(8.dp))
                        CoordTag(shown, latest = running != null, Modifier)
                    }
                } else {
                    FocusDot(pulse, Modifier.fillMaxSize())
                    CoordTag(shown, latest = running != null, Modifier.belowMapCentre())
                }
                when (layout) {
                    HomeLayout.Arc -> alerts(Modifier.align(Alignment.TopCenter))
                    // Short: two cards can be taller than the map, and the last line of a card is the instruction.
                    HomeLayout.Side -> alerts(Modifier.align(Alignment.TopCenter).verticalScroll(rememberScrollState()))
                    HomeLayout.Stacked -> Unit
                }
            }
        }
        val hud = @Composable { Hud(state, elapsedNowMs, motion?.glow, meter) }

        when (layout) {
            HomeLayout.Arc -> Column(Modifier.fillMaxSize()) {
                hud()
                map(Modifier.weight(1f))
                ThumbArc(keys, mainKey)
            }
            HomeLayout.Side -> Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    hud()
                    map(Modifier.weight(1f))
                }
                SideKeys(keys, mainKey)
            }
            HomeLayout.Stacked -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                hud()
                alerts(Modifier)
                map(Modifier.height(COMPACT_MAP_HEIGHT))
                CompactKeys(keys, mainKey)
            }
        }
    }
}

/**
 * Home's map, full screen. The app shell keeps it composed under all pages, so leaving Home and coming back never
 * tears its renderer down (the black flash before the map reappeared). [viewportInsets] is the part HomeScreen covers
 * (its HUD and arc): the camera centres in what is left, and the data credit sits above the arc,
 * or at the top of the map window in the stacked layout.
 *
 * Two fingers zoom it and nothing else moves it: with panning off, maplibre-compose zooms about the viewport centre,
 * which is the dot, so the shown point stays under it. A tap on the free part (not under the HUD or arc) calls [onTap].
 * Only while [active] (Home shown); in Home's stacked layout its scroll column takes the touches, so the map gets none.
 */
@Composable
internal fun HomeMapLayer(
    mapState: MapState,
    viewportInsets: PaddingValues,
    active: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val tap by rememberUpdatedState(onTap)
    val insets by rememberUpdatedState(viewportInsets)
    val size by rememberUpdatedState(with(density) { DpSize(sizePx.width.toDp(), sizePx.height.toDp()) })
    // Rebuilt only when Home shows or hides (a new MapInteractions cancels input in progress). Off Home the map is
    // under another page: it must not zoom from a pinch there, nor take key focus.
    val interactions = remember(active) {
        if (!active) return@remember MapInteractions.None
        MapInteractions(MapInteractions.None) {
            camera { zoom { enabled = true } }
            callbacks {
                click {
                    onEvent { event ->
                        if (inFreeMap(event.screenOffset, size, insets)) {
                            tap()
                            ClickResult.Consume
                        } else {
                            ClickResult.Pass
                        }
                    }
                }
            }
        }
    }
    MaplibreMap(
        modifier.fillMaxSize().onSizeChanged { sizePx = it }.semantics { hideFromAccessibility() },
        mapState,
        viewportInsets = viewportInsets,
        interactions = interactions,
        uiOptions = TextureMapUi,
    ) {
        // In a low map window (stacked, or on its side at large fonts) the coordinates under the dot reach the bottom and
        // would cover the credit; the half above the dot is free there.
        val low = when (homeLayout(size.width, size.height, density.fontScale)) {
            HomeLayout.Stacked -> true
            HomeLayout.Side -> density.fontScale > 1.3f
            HomeLayout.Arc -> false
        }
        NeonAttribution(mapState, viewportInsets, atTop = low)
    }
}

/** Whether a tap at [at] falls in the part of a [size]d map that [covered] (the HUD and the keys) leaves free. */
internal fun inFreeMap(at: DpOffset, size: DpSize, covered: PaddingValues): Boolean =
    size.width > 0.dp && size.height > 0.dp &&
        at.y >= covered.calculateTopPadding() && at.y <= size.height - covered.calculateBottomPadding() &&
        at.x >= covered.calculateLeftPadding(LayoutDirection.Ltr) &&
        at.x <= size.width - covered.calculateRightPadding(LayoutDirection.Ltr)

/** How Home arranges the map and the keys. */
internal enum class HomeLayout {
    /** The thumb arc under the map: an upright phone. */
    Arc,

    /** The keys in a column beside the map: a phone on its side, a short window. */
    Side,

    /** One scrolling column: nothing else fits. */
    Stacked,
}

/**
 * Below 600dp the arc would leave the map no height. With the width for it the keys go beside the map: stacked, the HUD
 * and the map filled a phone on its side and start / stop could only be reached by scrolling (issue #20).
 */
internal fun homeLayout(width: Dp, height: Dp, fontScale: Float): HomeLayout = when {
    height < 600.dp && width >= SIDE_MIN_WIDTH -> HomeLayout.Side
    height < 600.dp || width < 352.dp || fontScale > 1.3f -> HomeLayout.Stacked
    else -> HomeLayout.Arc
}

/** The status plate (lamp, state, isMock token, source) over the push count (with the last 8 seconds), accuracy and uptime. */
@Composable
private fun Hud(state: MockState, elapsedNowMs: State<Long>, glow: State<Float>?, meter: PushMeter) {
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
        MockState.Idle -> stringResource(R.string.flag_off)
        MockState.Starting -> stringResource(R.string.flag_starting)
        MockState.Stopping -> stringResource(R.string.flag_stopping)
        is MockState.Running -> when (freshness) {
            PushFreshness.Stalled -> stringResource(R.string.push_stalled_age, badge?.staleAgeSeconds ?: 0L)
            PushFreshness.Stale -> stringResource(R.string.push_stale_age, badge?.staleAgeSeconds ?: 0L)
            else -> stringResource(if (state.verified) R.string.strip_running_ok else R.string.strip_running_unverified)
        }
        // The alert card below already shows the reason, and this plate is not a button: no "點此查看" here.
        is MockState.Failed -> stringResource(if (state.needsCleanup) R.string.status_cleanup_unconfirmed else R.string.hud_failed)
        MockState.NeedLocationPermission,
        MockState.NeedLocationEnabled,
        MockState.NeedDevOptionsSelection,
        -> stringResource(state.gateLabelRes()!!)
    }
    val token = stringResource(
        when {
            running == null -> R.string.token_mock_idle
            freshness == PushFreshness.Stalled || freshness == PushFreshness.Stale -> R.string.token_mock_unknown
            running.verified -> R.string.token_mock_true
            else -> R.string.token_mock_unknown
        },
    )
    val source = running?.let { r ->
        when {
            r.routeCompleted -> stringResource(R.string.source_route_completed)
            r.routeFraction != null -> stringResource(R.string.source_route_pct, (r.routeFraction * 100).toInt())
            else -> stringResource(r.source.labelRes())
        }
    }

    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().neonOutline().clip(PanelShape).background(HudFill).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlagIndicator(
                status = status,
                glow = glow?.takeIf { running?.verified == true && freshness == PushFreshness.Fresh },
                label = label,
                token = token,
                modifier = Modifier.weight(1f),
            )
            Column(Modifier.padding(start = 8.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.hud_source), style = UnitStyle, color = StuntColors.TextSecondary)
                Text(source ?: "—", style = UnitStyle, color = StuntColors.Content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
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
            .background(HudFill)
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
private class PushMeter {
    val ring = PushRing()
    val now = mutableLongStateOf(System.currentTimeMillis() / 1000)
    val version = mutableIntStateOf(0)
}

/** Ticks once per wall-clock second and watches the push count, only while [live]; otherwise the meter is still. */
@Composable
private fun rememberPushMeter(running: MockState.Running?, live: Boolean): PushMeter {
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
 * 0 → 1 once per new push while [live]; 1 means no ring. The count seen on (re)entering Home or on resuming is a
 * baseline, not a push, so coming back to a stalled run never shows a ring.
 */
@Composable
private fun rememberPulse(pushCount: Long?, live: Boolean, reducedMotion: Boolean): Animatable<Float, AnimationVector1D> {
    val pulse = remember { Animatable(1f) }
    val last = remember { longArrayOf(pushCount ?: -1L) }
    val animate = live && !reducedMotion
    LaunchedEffect(pushCount, animate) {
        val fresh = pushCount != null && pushCount != last[0]
        last[0] = pushCount ?: -1L
        if (fresh && animate) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(PULSE_MS, easing = LinearOutSlowInEasing))
        } else {
            pulse.snapTo(1f)
        }
    }
    return pulse
}

/** The plain dot at the centre, and the ring the last push sent out. Its own layer: the ring redraws per frame. */
@Composable
private fun FocusDot(pulse: Animatable<Float, AnimationVector1D>, modifier: Modifier) {
    Spacer(
        modifier.graphicsLayer().drawWithCache {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = DOT_RADIUS.toPx()
            val haloR = r * 3.2f
            val halo = Brush.radialGradient(listOf(StuntColors.Brand.copy(alpha = 0.35f), Color.Transparent), c, haloR)
            val maxR = PULSE_RADIUS.toPx()
            val ring = Stroke(2.dp.toPx())
            val ringGlow = Stroke(6.dp.toPx())
            val rim = r + 2.dp.toPx()
            onDrawBehind {
                drawCircle(halo, haloR, c)
                val p = pulse.value
                if (p < 1f) {
                    val pr = r + (maxR - r) * p
                    drawCircle(StuntColors.Brand.copy(alpha = 0.22f * (1f - p)), pr, c, style = ringGlow)
                    drawCircle(StuntColors.Brand.copy(alpha = 0.9f * (1f - p)), pr, c, style = ring)
                }
                drawCircle(StuntColors.Background, rim, c)
                drawCircle(StuntColors.Brand, r, c)
            }
        },
    )
}

/**
 * Under the dot: the latest pushed coordinates while running, the target otherwise.
 *
 * Label, latitude and longitude wrap as three pieces: at large font sizes the one line does not fit a phone and
 * the longitude's last digits were cut off (issue #39). Each number stays whole, sign and six decimals; the
 * coordinate is read out as one value.
 */
@Composable
internal fun CoordTag(shown: LatLng, latest: Boolean, modifier: Modifier) {
    val lat = shown.formatLat()
    val lon = shown.formatLon()
    FlowRow(
        modifier
            .testTag("home_coord_tag")
            .semantics(mergeDescendants = true) { contentDescription = "$lat, $lon" }
            .clip(PillShape)
            .background(HudFill)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(if (latest) R.string.band_latest else R.string.band_target),
            style = UnitStyle,
            color = StuntColors.TextSecondary,
        )
        DigitRoll("$lat,", CoordStyle, StuntColors.TextPrimary, Modifier.testTag("home_coord_lat").graphicsLayer(), describe = false)
        DigitRoll(lon, CoordStyle, StuntColors.TextPrimary, Modifier.testTag("home_coord_lon").graphicsLayer(), describe = false)
    }
}

/** What is wrong (a gate, a failure, a missing capability), or the idle quip, as cards over the top of the map. */
@Composable
private fun Alerts(
    state: MockState,
    cleanupConfirmed: CleanupConfirmation?,
    backgroundRestricted: Boolean,
    onAllowBackground: () -> Unit,
    notificationMissing: Boolean,
    onAllowNotifications: () -> Unit,
    modifier: Modifier,
    targetWriteFailed: LatLng? = null,
    onRetryWrite: (() -> Unit)? = {},
    onRepick: () -> Unit = {},
    permissionHelp: PermissionHelp = PermissionHelp.Ask,
    onCancelGate: () -> Unit = {},
) {
    val message = when (state) {
        MockState.NeedLocationPermission -> stringResource(permissionHelp.messageRes()) to StuntColors.Pending
        MockState.NeedLocationEnabled -> stringResource(R.string.need_location_enabled) to StuntColors.Pending
        MockState.NeedDevOptionsSelection -> stringResource(R.string.need_dev_options) to StuntColors.Pending
        // An unconfirmed cleanup is a warning with a fix the user can do, not a failure: no 失敗 prefix, not red.
        is MockState.Failed -> if (state.needsCleanup) {
            state.reason to StuntColors.Pending
        } else {
            stringResource(R.string.failed_prefix, state.reason) to StuntColors.Failed
        }
        MockState.Idle, MockState.Starting, MockState.Stopping, is MockState.Running -> null
    }
    // Only the idle screen gets a quip: under a gate's instruction a joke reads as part of it (device, 2026-12-15).
    val quip = if (state == MockState.Idle && cleanupConfirmed == null) CopyCatalog.quip(QuipContext.IDLE).text else null
    // The live region is the column, which is always there: a card inserted under a new live-region node may not be
    // announced (PR #51 review).
    Column(
        modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (cleanupConfirmed != null) AlertCard(stringResource(R.string.cleanup_confirmed), StuntColors.Running)
        if (targetWriteFailed != null) {
            AlertCard(
                stringResource(R.string.target_write_failed, targetWriteFailed.format()),
                StuntColors.Pending,
                action = onRetryWrite?.let { stringResource(R.string.settings_write_retry) to it }
                    ?: (stringResource(R.string.target_write_repick) to onRepick),
            )
        }
        if (message != null) {
            // A failure is never clipped: an unconfirmed cleanup carries both the reason the run ended and how to
            // restore location, and the last line is the instruction (issue #46 review).
            // A gate's card is an instruction: never clipped, and it can drop the push that is waiting on it (issue #44).
            val gate = state.gateLabelRes() != null
            AlertCard(
                message.first,
                message.second,
                detail = quip,
                action = if (gate) stringResource(R.string.gate_cancel_action) to onCancelGate else null,
                maxLines = if (state is MockState.Failed || gate) Int.MAX_VALUE else 3,
            )
        } else if (quip != null) {
            Text(
                quip,
                style = MaterialTheme.typography.bodySmall,
                color = StuntColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(PillShape).background(HudFill).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        // Not gates — pushing works while this app is on screen — but the tool's whole use is another app in front,
        // so these stay up until granted.
        if (backgroundRestricted) {
            AlertCard(
                stringResource(R.string.need_background),
                StuntColors.Pending,
                action = stringResource(R.string.need_background_action) to onAllowBackground,
            )
        }
        if (notificationMissing) {
            AlertCard(
                stringResource(R.string.need_notifications),
                StuntColors.Pending,
                action = stringResource(R.string.need_notifications_action) to onAllowNotifications,
            )
        }
    }
}

/** A chamfered card with a hazard stripe down its left edge, in [colour]. Taps on it never reach the map. */
@Composable
private fun AlertCard(
    message: String,
    colour: Color,
    detail: String? = null,
    action: Pair<String, () -> Unit>? = null,
    maxLines: Int = 3,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .blockOverlayTouch()
            .neonOutline(colour, PillShape, 1.dp)
            .clip(PillShape)
            .background(HudFill)
            .hazardStripe(colour)
            .padding(start = HAZARD_WIDTH + 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = colour,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = StuntColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (action != null) {
            Box(Modifier.padding(start = 8.dp).width(140.dp)) { EfButton(action.first, action.second) }
        }
    }
}

/** 45° stripes of [colour] and black down the left [HAZARD_WIDTH]. */
private fun Modifier.hazardStripe(colour: Color): Modifier = drawWithCache {
    val w = HAZARD_WIDTH.toPx()
    val band = 4.dp.toPx()
    val stripes = Path()
    var x = -size.height
    while (x < w) {
        stripes.moveTo(x, size.height)
        stripes.lineTo(x + size.height, 0f)
        stripes.lineTo(x + size.height + band, 0f)
        stripes.lineTo(x + band, size.height)
        stripes.close()
        x += band * 2
    }
    onDrawBehind {
        clipRect(right = w) {
            drawRect(Color.Black)
            drawPath(stripes, colour)
        }
    }
}

@Composable
private fun StyleError(message: String, onRetry: (() -> Unit)?, modifier: Modifier) {
    Column(
        modifier
            .padding(horizontal = 24.dp)
            .blockOverlayTouch()
            .neonOutline(StuntColors.Failed, PillShape, 1.dp)
            .clip(PillShape)
            .background(HudFill)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.picker_map_failed, message),
            style = UnitStyle,
            color = StuntColors.Failed,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (onRetry != null) {
            Spacer(Modifier.height(8.dp))
            EfButton(stringResource(R.string.picker_map_retry), onRetry)
        }
    }
}

/**
 * Start / stop, or for a gate its fix. Start is a glowing amber cap that stands up; while a run can be stopped it is a dark
 * one, latched in, with red light around it, so the two never look alike under a thumb.
 */
@Composable
private fun MainKey(
    state: MockState,
    cleanupConfirmed: CleanupConfirmation?,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenDevOptions: () -> Unit,
    modifier: Modifier,
    permissionHelp: PermissionHelp = PermissionHelp.Ask,
) {
    val gate: Pair<Int, () -> Unit>? = when (state) {
        MockState.NeedLocationPermission -> permissionHelp.actionRes() to onRequestPermission
        MockState.NeedLocationEnabled -> R.string.need_location_enabled_action to onOpenLocationSettings
        MockState.NeedDevOptionsSelection -> R.string.need_dev_options_action to onOpenDevOptions
        // The push has stopped but provider removal is unconfirmed (issue #46): the key retries the cleanup.
        is MockState.Failed -> if (state.needsCleanup) R.string.cleanup_retry to onStop else R.string.home_start to onStart
        MockState.Idle, MockState.Starting, MockState.Stopping, is MockState.Running -> null
    }
    val stoppable = state.isStoppable()
    // Right after a confirmed retry the key that said 重試清理 would be 開始 under the same thumb: it waits a moment.
    val locked = gate == null && !stoppable && cleanupConfirmed == CleanupConfirmation.Locked
    val disabled = state is MockState.Stopping || locked
    val label = if (locked) {
        stringResource(R.string.cleanup_confirmed_key)
    } else if (gate != null) {
        "▶ " + stringResource(gate.first)
    } else {
        stringResource(
            when (state) {
                MockState.Stopping -> R.string.band_stopping
                is MockState.Running, MockState.Starting -> R.string.band_stop
                else -> R.string.band_start
            },
        )
    }
    val onClick = gate?.second ?: if (stoppable) onStop else onStart
    val lit = gate != null || (!stoppable && !disabled)
    val look = when {
        lit -> KeyLook.Action
        disabled -> KeyLook.Off
        else -> KeyLook.Stop
    }
    val ink = when (look) {
        KeyLook.Action -> StuntColors.OnBrand
        KeyLook.Off -> StuntColors.TextSecondary // the lamp's grey is too dark for words
        else -> StuntColors.Failed
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pose = rememberKeyPose(look, pressed)
    Box(
        modifier
            .testTag("home_main_key")
            .machinedKey(pose, MainKeyShape)
            // The outline runs on the dark housing of a machined key, where the ink of the amber cap would not show.
            .focusOutline(interaction, if (look == KeyLook.Action && pose.shader != null) StuntColors.TextPrimary else ink, MainKeyShape)
            .clickable(interaction, indication = null, enabled = !disabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .onCap(pose),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MainKeyStyle,
            color = ink,
            textAlign = TextAlign.Center,
            // One line: two lines broke the label mid-word (開啟開發人／員選項, device 2026-12-15). Labels are kept
            // short; at large fonts they shrink rather than wrap.
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MainKeyStyle.fontSize),
        )
    }
}

/**
 * The main key at the bottom centre, two keys level with it at the edges and two raised on the same arc between:
 * every key's box at least [ARC_GAP] from the main key's, so a thumb aiming for one never lands on stop.
 * Screen readers get the main key first, then the keys in list order, not the geometric order.
 */
@Composable
private fun ThumbArc(keys: List<MenuTile>, mainKey: @Composable (Modifier) -> Unit) {
    Layout(
        content = {
            mainKey(Modifier.semantics { traversalIndex = -1f })
            keys.forEachIndexed { i, key -> ArcKey(key, Modifier.semantics { traversalIndex = i.toFloat() }) }
        },
        modifier = Modifier.fillMaxWidth().semantics { isTraversalGroup = true }.drawWithCache {
            val g = arcGeometry(size.width, this)
            val guide = Stroke(1.dp.toPx())
            val backdrop = keyBackdrop(size.height, (ARC_TOP + KEY / 2).toPx())
            val below = BACKDROP_BELOW.toPx()
            onDrawBehind {
                drawRect(backdrop, size = Size(size.width, size.height + below))
                drawArc(
                    StuntColors.NeonDim,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(g.cx - g.r, g.cy - g.r),
                    size = Size(g.r * 2, g.r * 2),
                    style = guide,
                )
            }
        },
    ) { measurables, constraints ->
        val g = arcGeometry(constraints.maxWidth.toFloat(), this)
        val main = measurables.first().measure(Constraints.fixed(g.mainW.roundToInt(), g.mainH.roundToInt()))
        val key = g.key.roundToInt()
        val placed = measurables.drop(1).map { it.measure(Constraints.fixed(key, key)) }
        // Outer-left, inner-left, inner-right, outer-right.
        val centres = listOf(
            Offset(g.cx - g.r, g.cy),
            Offset(g.cx - g.innerDx, g.cy - g.innerDy),
            Offset(g.cx + g.innerDx, g.cy - g.innerDy),
            Offset(g.cx + g.r, g.cy),
        )
        layout(constraints.maxWidth, g.height.roundToInt()) {
            main.place((g.cx - g.mainW / 2).roundToInt(), (g.cy - g.mainH / 2).roundToInt())
            placed.forEachIndexed { i, p ->
                val c = centres[i % centres.size]
                p.place((c.x - g.key / 2).roundToInt(), (c.y - g.key / 2).roundToInt())
            }
        }
    }
}

/** The arc's layout in px for a [width]-wide screen; the guide line and the placement share it. */
private class ArcGeometry(
    val cx: Float,
    val cy: Float,
    val r: Float,
    val innerDx: Float,
    val innerDy: Float,
    val mainW: Float,
    val mainH: Float,
    val key: Float,
    val height: Float,
)

private fun arcGeometry(width: Float, density: Density): ArcGeometry = with(density) {
    val key = KEY.toPx()
    val mainW = mainKeyWidth(width.toDp()).toPx()
    val mainH = MainKeyHeight.toPx()
    // Outer keys level with the main key, ARC_GAP beside it; inner keys on the same circle, ARC_GAP above it.
    val r = mainW / 2 + key / 2 + ARC_GAP.toPx()
    val innerDy = mainH / 2 + key / 2 + ARC_GAP.toPx()
    val innerDx = sqrt((r * r - innerDy * innerDy).coerceAtLeast(0f))
    val cy = ARC_TOP.toPx() + innerDy + key / 2
    ArcGeometry(width / 2, cy, r, innerDx, innerDy, mainW, mainH, key, cy + mainH / 2 + MainKeyBottom.toPx())
}

/**
 * The keys' backing: clear at the arc's top edge, dark from the middle of the raised keys down (and [BACKDROP_BELOW]
 * past the layout, over the gesture bar), so map labels never show between the keys while the map above stays in
 * view (issue #61).
 */
internal fun keyBackdrop(height: Float, solidFrom: Float): Brush {
    val dark = StuntColors.Background.copy(alpha = BACKDROP_ALPHA)
    val f = if (height > 0f) (solidFrom / height).coerceIn(0f, 1f) else 0f
    return Brush.verticalGradient(0f to Color.Transparent, f to dark, 1f to dark, startY = 0f, endY = height)
}

/**
 * The keys beside the map: the 2×2 grid over the main key, which stays at the bottom edge under the right thumb. Only
 * the grid scrolls, when it must, and [ARC_GAP] keeps it off the main key as on the arc.
 */
@Composable
private fun SideKeys(keys: List<MenuTile>, mainKey: @Composable (Modifier) -> Unit) {
    Column(
        Modifier
            .width(SIDE_KEYS_WIDTH)
            .fillMaxHeight()
            .blockOverlayTouch()
            .background(KeyPlate)
            .padding(start = 12.dp, end = 12.dp, bottom = MainKeyBottom),
    ) {
        Column(
            // The padding is inside the scroll, which clips: it leaves room for the first and last row's glow.
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = KEY_MARGIN),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeyGrid(keys)
        }
        Spacer(Modifier.height(ARC_GAP - KEY_MARGIN)) // with the room for the glow above it, the full gap
        mainKey(Modifier.fillMaxWidth().height(MainKeyHeight).semantics { traversalIndex = -1f })
    }
}

/** The four keys, two to a row; the parent column spaces the rows. */
@Composable
private fun KeyGrid(keys: List<MenuTile>) {
    keys.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { ArcKey(it, Modifier.weight(1f).heightIn(min = KEY)) }
        }
    }
}

/** The fallback for small screens and large fonts: the main key full width over a 2×2 grid. */
@Composable
private fun CompactKeys(keys: List<MenuTile>, mainKey: @Composable (Modifier) -> Unit) {
    // The plate runs on past the keys to the bottom of the screen: the stacked layout is shorter than the screen,
    // and the full-screen map showed its labels in the space left under the keys (issue #61, at 2× font).
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(KeyPlate, size = Size(size.width, size.height + COMPACT_PLATE_BELOW.toPx())) }
            .padding(12.dp),
        // As far from the main key as on the arc: a thumb after a tile must not hit stop.
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        mainKey(Modifier.fillMaxWidth().heightIn(min = 56.dp))
        KeyGrid(keys)
    }
}

/** How long after a confirmed cleanup retry the home screen says so, and the first part of it the main key waits. */
internal const val CLEANUP_CONFIRMED_SHOW_MS = 6_000L
internal const val CLEANUP_CONFIRMED_LOCK_MS = 1_500L

internal enum class CleanupConfirmation { Locked, Shown }

/** Where the confirmation of a retry at [confirmedAtMs] is at [nowMs] (both `elapsedRealtime`); null once over. */
internal fun cleanupConfirmation(state: MockState, confirmedAtMs: Long, nowMs: Long): CleanupConfirmation? {
    if (confirmedAtMs <= 0L || state != MockState.Idle) return null
    val age = nowMs - confirmedAtMs
    return when {
        age < 0L -> null
        age < CLEANUP_CONFIRMED_LOCK_MS -> CleanupConfirmation.Locked
        age < CLEANUP_CONFIRMED_SHOW_MS -> CleanupConfirmation.Shown
        else -> null
    }
}

/**
 * The clock is read in composition, not kept from an effect: the frame that first sees Idle must already be Locked,
 * or the key is 開始 for a frame (PR #51 review). The effect only wakes the screen at each boundary.
 */
@Composable
private fun rememberCleanupConfirmation(state: MockState, confirmedAtMs: Long): CleanupConfirmation? {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(state, confirmedAtMs) {
        while (true) {
            val now = SystemClock.elapsedRealtime()
            cleanupConfirmation(state, confirmedAtMs, now) ?: break
            val age = now - confirmedAtMs
            delay(if (age < CLEANUP_CONFIRMED_LOCK_MS) CLEANUP_CONFIRMED_LOCK_MS - age else CLEANUP_CONFIRMED_SHOW_MS - age)
            tick++
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    tick // read so each boundary recomposes
    return cleanupConfirmation(state, confirmedAtMs, SystemClock.elapsedRealtime())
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

private fun MockSource.labelRes(): Int = when (this) {
    MockSource.Fixed -> R.string.source_fixed
    MockSource.Route -> R.string.source_route
    MockSource.Joystick -> R.string.source_joystick
    MockSource.Scenario -> R.string.source_scenario
}

private val HudFill = StuntColors.Surface.copy(alpha = 0.92f)
private val CellShape = CutCornerShape(5.dp)
private val CoordStyle = ReadoutStyle.copy(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp)
private val MainKeyStyle = ReadoutStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)

private val KEY = 64.dp
private val ARC_GAP = 24.dp
private val ARC_TOP = 6.dp
private const val GESTURE_POLL_MS = 100L
private const val BACKDROP_ALPHA = 0.94f
private val BACKDROP_BELOW = 64.dp
private val KeyPlate = StuntColors.Background.copy(alpha = BACKDROP_ALPHA)

/** Past any screen height; the scrolling column clips it at the screen's bottom edge. */
private val COMPACT_PLATE_BELOW = 2000.dp
private val COMPACT_MAP_HEIGHT = 200.dp
private val SIDE_KEYS_WIDTH = 208.dp

/** The keys column plus the 352dp the HUD needs. */
private val SIDE_MIN_WIDTH = SIDE_KEYS_WIDTH + 352.dp
private val HAZARD_WIDTH = 8.dp
private val DOT_RADIUS = 6.dp

/** From the map's centre to the top of the coordinate tag: the dot's rim (8dp) and a gap, as the 1x tag always sat. */
private val COORD_TAG_GAP = 17.dp

/**
 * Fills the map and puts the content's TOP a fixed gap below the centre, horizontally centred. Centring the tag and
 * offsetting it (as before) let a tag wrapped to two rows at large font grow upward over the dot (PR #59 review).
 */
internal fun Modifier.belowMapCentre(): Modifier = fillMaxSize().layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place((constraints.maxWidth - placeable.width) / 2, constraints.maxHeight / 2 + COORD_TAG_GAP.roundToPx())
    }
}
private val PULSE_RADIUS = 44.dp
private const val PULSE_MS = 900
private const val METER_CELLS = 8
private val METER_CELL = 7.dp
private val METER_GAP = 2.dp
