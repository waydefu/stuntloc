package dev.stuntloc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.PushFreshness
import dev.stuntloc.mock.evaluatePushFreshness
import dev.stuntloc.mock.formatUptime
import dev.stuntloc.mock.toFreshnessBadge
import dev.stuntloc.ring.PushRing
import dev.stuntloc.ui.components.DigitRoll
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.FlagIndicator
import dev.stuntloc.ui.components.ScrambleText
import dev.stuntloc.ui.components.isStoppable
import dev.stuntloc.ui.theme.BigNumberStyle
import dev.stuntloc.ui.theme.DisplayStyle
import dev.stuntloc.ui.theme.PanelRadius
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.LocalPanelInk
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.StuntStatus
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.rememberIsResumed
import dev.stuntloc.ui.theme.rememberMonotonicElapsedMs
import dev.stuntloc.ui.theme.rememberReducedMotion
import dev.stuntloc.ui.theme.rememberRunningMotion
import java.util.Locale
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.util.DpPadding

private val EnterEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** From the ring's outer edge in to where the map shows through. */
private val HOLE_INSET = 26.dp
/** §6.11.2's 64dp, scaled with the system font size so the coordinates still fit inside the disc segment. */
private val BAND_HEIGHT = 64.dp

/** Where the 2dp seam sits, right of centre: the coordinates need the width, the action is one short word. */
private val SEAM_OFFSET = 44.dp

/** Cables plus the readout row, kept out of the ring's height budget. */
private val BELOW_RING = 84.dp

/**
 * The home screen (DESIGN.md §6.11.3): the push count, the status lamp, and the 60-cell clock ring around a dark
 * map, with the amber band (coordinates, main action) at the bottom of the disc and three readouts under it.
 *
 * The map fills the screen behind a `bg.field` mask with a round hole, so the map's renderer is irrelevant: the
 * mask is plain Compose drawing on top. Opening the picker grows the hole to the screen diagonal (320ms); coming
 * back from it shrinks it again (280ms).
 *
 * Motion rules (§6.8): nothing here reads an animated value in composition — the ring, the head and the mask
 * read theirs in draw lambdas; the second ticker and the push watcher exist only while running and RESUMED.
 */
@Composable
fun HomeScreen(
    state: MockState,
    target: LatLng,
    mapState: MapState?,
    enteringFromPicker: Boolean,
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
    tiles: @Composable (openPicker: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    styleError: String? = null,
    onRetryStyle: (() -> Unit)? = null,
    animationsActive: Boolean = true,
) {
    val running = state as? MockState.Running
    val resumed = rememberIsResumed()
    val reducedMotion = rememberReducedMotion()
    val motion = rememberRunningMotion(running != null && animationsActive)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val band = BAND_HEIGHT * density.fontScale.coerceIn(1f, 1.35f)

    val elapsedNowMs = rememberMonotonicElapsedMs(running != null && animationsActive)
    val effectiveBand = remember { mutableStateOf(band) }

    // Layout facts the mask and the camera need, written by onGloballyPositioned and read in draw / effects only.
    val rootInRoot = remember { mutableStateOf(Offset.Unspecified) }
    val rootSize = remember { mutableStateOf(Size.Zero) }
    val ringCentreInRoot = remember { mutableStateOf(Offset.Unspecified) }
    val holeRadius = remember { mutableFloatStateOf(0f) }

    // 0 = hole at the ring, 1 = hole past the screen corners.
    val reveal = remember { Animatable(if (enteringFromPicker && !reducedMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (enteringFromPicker) {
            if (reducedMotion) reveal.snapTo(0f) else reveal.animateTo(0f, tween(280, easing = EnterEasing))
        }
    }
    val openPicker: () -> Unit = {
        if (reducedMotion) {
            onOpenPicker()
        } else {
            scope.launch {
                reveal.animateTo(1f, tween(320, easing = EnterEasing))
                onOpenPicker()
            }
        }
    }

    val clock = rememberClockRing(running, resumed && animationsActive, reducedMotion)

    // The camera centres the point in the visible part of the disc: the ring centre, raised by half the band.
    val point = running?.current ?: target
    val currentPoint by rememberUpdatedState(point)
    if (mapState != null) {
        LaunchedEffect(mapState) {
            snapshotFlow {
                Triple(ringCentreInRoot.value - rootInRoot.value, rootSize.value, effectiveBand.value) to currentPoint
            }.collect { (layout, targetPoint) ->
                val (c, size, currentBand) = layout
                if (!c.isSpecified || size == Size.Zero) return@collect
                if (c.y < 0f || c.y > size.height) return@collect
                val h = with(density) { size.height.toDp() }
                if (h <= 1.dp) return@collect
                val maxPad = (h - 1.dp).coerceAtLeast(0.dp)
                val focusY = (with(density) { c.y.toDp() } - currentBand / 2).coerceIn(0.dp, h)
                val padding = if (focusY * 2 <= h) {
                    DpPadding(bottom = (h - focusY * 2).coerceIn(0.dp, maxPad))
                } else {
                    DpPadding(top = (focusY * 2 - h).coerceIn(0.dp, maxPad))
                }
                mapState.setCameraPosition(cameraAt(targetPoint).copy(padding = padding))
            }
        }
    }

    Box(
        modifier.fillMaxSize().onGloballyPositioned {
            rootInRoot.value = it.positionInRoot()
            rootSize.value = Size(it.size.width.toFloat(), it.size.height.toFloat())
        },
    ) {
        if (mapState != null) {
            MaplibreMap(
                Modifier.fillMaxSize().semantics { hideFromAccessibility() },
                mapState,
                interactions = MapInteractions.None,
            )
        }

        // Cached low-frequency industrial environment outside the map aperture.
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val ambient = Brush.linearGradient(
                    listOf(Color(0xFF23262A), Color(0xFF101214), Color(0xFF1A1C1F)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
                val wash = Brush.radialGradient(
                    listOf(Color(0x247DA5B0), Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.22f),
                    radius = size.maxDimension.coerceAtLeast(1f) * 0.56f,
                )
                val warm = Brush.radialGradient(
                    listOf(Color(0x1EFFC469), Color.Transparent),
                    center = Offset(size.width * 0.94f, size.height * 0.80f),
                    radius = size.maxDimension.coerceAtLeast(1f) * 0.42f,
                )
                val vignette = Brush.radialGradient(
                    0.50f to Color.Transparent,
                    0.85f to Color(0x36050608),
                    1.00f to Color(0x6E040506),
                    center = Offset(size.width * 0.5f, size.height * 0.48f),
                    radius = size.maxDimension.coerceAtLeast(1f) * 0.78f,
                )
                val seamPx = 1.dp.toPx()
                val seamDark = Color(0x40000000)
                val seamLight = Color(0x0AFFFFFF)
                val hSeam1Y = size.height * 0.27f
                val hSeam2Y = size.height * 0.78f
                val vSeamLeftX = 16.dp.toPx()
                val vSeamRightX = size.width - 16.dp.toPx()
                val aoInnerOffset = 5.dp.toPx()
                val aoInnerWidth = 14.dp.toPx()
                val aoOuterOffset = 12.dp.toPx()
                val aoOuterWidth = 26.dp.toPx()
                val hole = Path()
                onDrawBehind {
                    val c = ringCentreInRoot.value - rootInRoot.value
                    if (!c.isSpecified) {
                        drawRect(ambient)
                        drawRect(vignette)
                    } else {
                        val r = lerp(holeRadius.floatValue, hypot(size.width, size.height), reveal.value)
                        hole.reset()
                        hole.addOval(Rect(c, r))
                        clipPath(hole, ClipOp.Difference) {
                            drawRect(ambient)
                            drawRect(wash)
                            drawRect(warm)
                            // Ultra-subtle chassis panel micro-seams (dark groove + 4% top/left highlight).
                            drawLine(seamDark, Offset(0f, hSeam1Y), Offset(size.width, hSeam1Y), seamPx)
                            drawLine(seamLight, Offset(0f, hSeam1Y + seamPx), Offset(size.width, hSeam1Y + seamPx), seamPx)
                            drawLine(seamDark, Offset(0f, hSeam2Y), Offset(size.width, hSeam2Y), seamPx)
                            drawLine(seamLight, Offset(0f, hSeam2Y + seamPx), Offset(size.width, hSeam2Y + seamPx), seamPx)
                            if (vSeamRightX > vSeamLeftX) {
                                drawLine(seamDark, Offset(vSeamLeftX, 0f), Offset(vSeamLeftX, size.height), seamPx)
                                drawLine(seamLight, Offset(vSeamLeftX + seamPx, 0f), Offset(vSeamLeftX + seamPx, size.height), seamPx)
                                drawLine(seamDark, Offset(vSeamRightX, 0f), Offset(vSeamRightX, size.height), seamPx)
                                drawLine(seamLight, Offset(vSeamRightX + seamPx, 0f), Offset(vSeamRightX + seamPx, size.height), seamPx)
                            }
                            drawRect(vignette)
                            // Ambient occlusion dark ring hugging outside the aperture perimeter.
                            drawCircle(Color(0x40040507), radius = r + aoInnerOffset, center = c, style = Stroke(aoInnerWidth))
                            drawCircle(Color(0x24040507), radius = r + aoOuterOffset, center = c, style = Stroke(aoOuterWidth))
                        }
                    }
                }
            },
        )

        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - reveal.value }) {
            val outerWidth = maxWidth
            val outerHeight = maxHeight
            val compactScroll = outerHeight < 600.dp || outerWidth < 352.dp || density.fontScale > 1.3f
            val columnModifier = if (compactScroll) {
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            } else {
                Modifier.fillMaxSize()
            }

            Column(columnModifier) {
                StatusBlock(state, elapsedNowMs, motion?.glow)

                if (backgroundRestricted) {
                    // Not a gate — pushing works while this app is on screen — but the tool's whole use is another app
                    // in front, so the warning stays up until the exemption is granted.
                    CapabilityBanner(
                        message = stringResource(R.string.need_background),
                        action = stringResource(R.string.need_background_action),
                        onAction = onAllowBackground,
                    )
                }

                if (notificationMissing) {
                    CapabilityBanner(
                        message = stringResource(R.string.need_notifications),
                        action = stringResource(R.string.need_notifications_action),
                        onAction = onAllowNotifications,
                    )
                }

                if (compactScroll) {
                    val d = minOf(outerWidth - 32.dp, (outerHeight * 0.56f).coerceAtLeast(180.dp)).coerceAtLeast(180.dp)
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        RingCluster(
                            d = d,
                            baseBand = band,
                            effectiveBand = effectiveBand,
                            state = state,
                            running = running,
                            elapsedNowMs = elapsedNowMs,
                            target = target,
                            clock = clock,
                            mapState = mapState,
                            styleError = styleError,
                            onRetryStyle = onRetryStyle,
                            openPicker = openPicker,
                            onStart = onStart,
                            onStop = onStop,
                            onRequestPermission = onRequestPermission,
                            onOpenLocationSettings = onOpenLocationSettings,
                            onOpenDevOptions = onOpenDevOptions,
                            ringCentreInRoot = ringCentreInRoot,
                            holeRadius = holeRadius,
                        )
                    }
                } else {
                    // Diameter = min(width − 32dp, what is left): the ring takes the slack, so small screens shrink it. Ring,
                    // cables and readouts stay together, centred in whatever height is left over.
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        val d = minOf(maxWidth - 32.dp, maxHeight - BELOW_RING).coerceAtLeast(180.dp)
                        RingCluster(
                            d = d,
                            baseBand = band,
                            effectiveBand = effectiveBand,
                            state = state,
                            running = running,
                            elapsedNowMs = elapsedNowMs,
                            target = target,
                            clock = clock,
                            mapState = mapState,
                            styleError = styleError,
                            onRetryStyle = onRetryStyle,
                            openPicker = openPicker,
                            onStart = onStart,
                            onStop = onStop,
                            onRequestPermission = onRequestPermission,
                            onOpenLocationSettings = onOpenLocationSettings,
                            onOpenDevOptions = onOpenDevOptions,
                            ringCentreInRoot = ringCentreInRoot,
                            holeRadius = holeRadius,
                        )
                    }
                }

                tiles(openPicker)
            }
        }
    }
}

@Composable
private fun RingCluster(
    d: Dp,
    baseBand: Dp,
    effectiveBand: MutableState<Dp>,
    state: MockState,
    running: MockState.Running?,
    elapsedNowMs: State<Long>,
    target: LatLng,
    clock: ClockRing,
    mapState: MapState?,
    styleError: String?,
    onRetryStyle: (() -> Unit)?,
    openPicker: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenDevOptions: () -> Unit,
    ringCentreInRoot: MutableState<Offset>,
    holeRadius: MutableFloatState,
) {
    val density = LocalDensity.current
    val holeR = d / 2 - HOLE_INSET
    val band = baseBand.coerceAtMost(holeR * 0.92f)
    LaunchedEffect(band) { effectiveBand.value = band }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(d).onGloballyPositioned {
                val p = it.positionInRoot()
                ringCentreInRoot.value = Offset(p.x + it.size.width / 2f, p.y + it.size.height / 2f)
                holeRadius.floatValue = it.size.width / 2f - with(density) { HOLE_INSET.toPx() }
            },
        ) {
            RingHousing(Modifier.fillMaxSize())
            ClockRingCanvas(clock, running != null, Modifier.fillMaxSize())
            // The map itself does not take gestures; a tap anywhere in the hole opens the picker.
            Box(
                Modifier.align(Alignment.Center).size(holeR * 2).clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.tab_picker), onClick = openPicker),
            )
            if (mapState == null && styleError != null) {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .size(holeR * 2)
                        .clip(CircleShape)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = band),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        stringResource(R.string.picker_map_failed, styleError),
                        style = UnitStyle,
                        color = StuntColors.Failed,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (onRetryStyle != null) {
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(PillShape)
                                .background(StuntColors.Row)
                                .border(1.dp, StuntColors.GridLine, PillShape)
                                .clickable(role = Role.Button, onClick = onRetryStyle)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(R.string.picker_map_retry),
                                style = UnitStyle.copy(fontWeight = FontWeight.Bold),
                                color = StuntColors.Brand,
                            )
                        }
                    }
                }
            }
            Band(
                state = state,
                target = target,
                onStart = onStart,
                onStop = onStop,
                onRequestPermission = onRequestPermission,
                onOpenLocationSettings = onOpenLocationSettings,
                onOpenDevOptions = onOpenDevOptions,
                modifier = Modifier.align(Alignment.Center).offset(y = holeR - band / 2).width(holeR * 2).height(band),
            )
        }
        Cables(Modifier.fillMaxWidth().height(14.dp).padding(horizontal = 16.dp))
        Readouts(running, elapsedNowMs)
    }
}

/** Header, big push count, status lamp; and for a gate or a failure, what is wrong. */
@Composable
private fun StatusBlock(state: MockState, elapsedNowMs: State<Long>, glow: State<Float>?) {
    val running = state as? MockState.Running
    val startedAtElapsedMs = running?.startedAtElapsedMs
    val lastPushElapsedMs = running?.lastPushElapsedMs
    val badge by remember(startedAtElapsedMs, lastPushElapsedMs) {
        derivedStateOf {
            if (startedAtElapsedMs != null && lastPushElapsedMs != null) {
                evaluatePushFreshness(
                    nowElapsedMs = elapsedNowMs.value,
                    startedAtElapsedMs = startedAtElapsedMs,
                    lastPushElapsedMs = lastPushElapsedMs,
                ).toFreshnessBadge()
            } else {
                null
            }
        }
    }
    val freshness = badge?.freshness
    val indicatorStatus = when {
        running == null -> state.toStatus()
        freshness == PushFreshness.Stalled -> StuntStatus.Pending
        freshness == PushFreshness.Stale -> StuntStatus.Failed
        running.verified -> StuntStatus.Running
        else -> StuntStatus.Pending
    }
    val indicatorGlow = glow?.takeIf { running?.verified == true && freshness == PushFreshness.Fresh }
    val indicatorLabel = when (state) {
        MockState.Idle -> stringResource(R.string.flag_off)
        MockState.Starting -> stringResource(R.string.flag_starting)
        MockState.Stopping -> stringResource(R.string.flag_stopping)
        is MockState.Running -> when (freshness) {
            PushFreshness.Stalled -> stringResource(R.string.push_stalled_age, badge?.staleAgeSeconds ?: 0L)
            PushFreshness.Stale -> stringResource(R.string.push_stale_age, badge?.staleAgeSeconds ?: 0L)
            else -> stringResource(if (state.verified) R.string.strip_running_ok else R.string.strip_running_unverified)
        }
        is MockState.Failed -> stringResource(R.string.strip_failed)
        MockState.NeedLocationPermission,
        MockState.NeedLocationEnabled,
        MockState.NeedDevOptionsSelection,
        -> stringResource(R.string.strip_pending)
    }
    val indicatorToken = stringResource(
        when {
            running == null -> R.string.token_mock_idle
            freshness == PushFreshness.Stalled || freshness == PushFreshness.Stale -> R.string.token_mock_unknown
            running.verified -> R.string.token_mock_true
            else -> R.string.token_mock_unknown
        },
    )

    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp)) {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            ScrambleText("// STUNTLOC", style = DisplayStyle.copy(fontSize = 14.sp), color = StuntColors.TextPrimary)
            Text("  替身", style = MaterialTheme.typography.bodyMedium, color = StuntColors.TextSecondary)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("PUSH", style = UnitStyle, color = StuntColors.TextSecondary)
                DigitRoll(running?.let { String.format(Locale.ROOT, "%,d", it.pushCount) } ?: "—", BigNumberStyle, StuntColors.TextPrimary)
            }
            FlagIndicator(
                status = indicatorStatus,
                glow = indicatorGlow,
                label = indicatorLabel,
                token = indicatorToken,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        val (message, colour) = when (state) {
            MockState.NeedLocationPermission -> stringResource(R.string.need_permission) to StuntColors.Pending
            MockState.NeedLocationEnabled -> stringResource(R.string.need_location_enabled) to StuntColors.Pending
            MockState.NeedDevOptionsSelection -> stringResource(R.string.need_dev_options) to StuntColors.Pending
            is MockState.Failed -> stringResource(R.string.failed_prefix, state.reason) to StuntColors.Failed
            MockState.Idle,
            MockState.Starting,
            MockState.Stopping,
            is MockState.Running,
            -> null to Color.Unspecified
        }
        if (message != null) Text(message, style = MaterialTheme.typography.bodySmall, color = colour, maxLines = 3)
        val secondaryQuip = when (state) {
            MockState.Idle -> CopyCatalog.quip(QuipContext.IDLE).text
            MockState.NeedLocationPermission,
            MockState.NeedLocationEnabled,
            MockState.NeedDevOptionsSelection,
            -> CopyCatalog.quip(QuipContext.PERMISSION_DENIED).text
            MockState.Starting,
            MockState.Stopping,
            is MockState.Running,
            is MockState.Failed,
            -> null
        }
        if (secondaryQuip != null) {
            Text(
                secondaryQuip,
                style = MaterialTheme.typography.bodySmall,
                color = StuntColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The amber band: the bottom segment of the disc. Left of the seam the coordinates (latest pushed, or the target
 * when idle), right of it start / stop. A gate or a failure has no coordinates worth showing, so its fix takes the
 * whole band.
 */
@Composable
private fun Band(
    state: MockState,
    target: LatLng,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenDevOptions: () -> Unit,
    modifier: Modifier,
) {
    val gate: Pair<Int, () -> Unit>? = when (state) {
        MockState.NeedLocationPermission -> R.string.need_permission_action to onRequestPermission
        MockState.NeedLocationEnabled -> R.string.need_location_enabled_action to onOpenLocationSettings
        MockState.NeedDevOptionsSelection -> R.string.need_dev_options_action to onOpenDevOptions
        is MockState.Failed -> R.string.home_start to onStart
        MockState.Idle,
        MockState.Starting,
        MockState.Stopping,
        is MockState.Running,
        -> null
    }
    BoxWithConstraints(
        modifier
            .clip(BandShape)
            .drawWithContent {
                drawContent()
                val stroke = 1.dp.toPx()
                drawLine(Color(0x6608090B), Offset(0f, stroke * 0.5f), Offset(size.width, stroke * 0.5f), stroke)
                drawLine(Color(0x88FFF1B8), Offset(0f, stroke * 1.5f), Offset(size.width, stroke * 1.5f), stroke)
            },
    ) {
        val density = LocalDensity.current
        val scaleFactor = (maxWidth.value / 306f).coerceIn(0.6f, 1f)
        val fontCap = density.fontScale.coerceAtLeast(1f)
        val effectiveScale = fontCap.coerceAtMost(1.2f)
        val fontRatio = effectiveScale / fontCap
        val coordFontSp = (15f * scaleFactor * fontRatio).coerceIn(8.5f, 15f).sp
        val coordStyle = BandCoordStyle.copy(fontSize = coordFontSp, lineHeight = (coordFontSp.value * 1.2f).sp)
        val labelStyle = UnitStyle.copy(fontSize = (9f * scaleFactor * fontRatio).coerceIn(7f, 9f).sp, letterSpacing = 0.sp)
        val actionStyle = BandActionStyle.copy(fontSize = (14f * scaleFactor * fontRatio).coerceIn(9f, 14f).sp)

        if (gate != null) {
            val gateInteraction = remember { MutableInteractionSource() }
            val gatePressed by gateInteraction.collectIsPressedAsState()
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val amberMetal = Brush.linearGradient(
                            0f to Color(0xFFFFD447),
                            0.55f to Color(0xFFFAC700),
                            1f to Color(0xFFD5A100),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        )
                        onDrawBehind {
                            drawRect(amberMetal)
                            if (gatePressed) {
                                drawRect(Color.White.copy(alpha = 0.24f))
                            }
                        }
                    }
                    .clickable(
                        interactionSource = gateInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = gate.second,
                    ),
            ) {
                Text(
                    "▶ " + stringResource(gate.first),
                    style = actionStyle,
                    color = StuntColors.OnBrand,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }
            return@BoxWithConstraints
        }
        val running = state as? MockState.Running
        val shown = running?.current ?: target
        val seamOffset = (maxWidth * 0.13f).coerceAtMost(SEAM_OFFSET)
        val leftWidth = (maxWidth / 2 + seamOffset - 1.dp).coerceAtMost(maxWidth * 0.68f)
        Row(Modifier.fillMaxSize()) {
            // Left part spans centre + seamOffset; its text is right-aligned against the seam, where the disc is
            // still wide enough at the band's bottom for a 10-character longitude.
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(leftWidth)
                    .drawWithCache {
                        val amberMetal = Brush.linearGradient(
                            0f to Color(0xFFFFD447),
                            0.55f to Color(0xFFFAC700),
                            1f to Color(0xFFD5A100),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        )
                        onDrawBehind { drawRect(amberMetal) }
                    },
            ) {
                // The label shares the latitude's line: stacked, the longitude would sink to where the disc narrows.
                Column(Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = 5.dp), horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(if (running != null) R.string.band_latest else R.string.band_target),
                            style = labelStyle,
                            color = StuntColors.OnBrand,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(4.dp))
                        DigitRoll(shown.formatLat(), coordStyle, StuntColors.OnBrand)
                    }
                    DigitRoll(shown.formatLon(), coordStyle, StuntColors.OnBrand)
                }
            }
            Spacer(
                Modifier
                    .fillMaxHeight()
                    .width(2.dp)
                    .drawWithCache {
                        val half = size.width / 2f
                        onDrawBehind {
                            drawRect(Color(0xFF121315), size = Size(half, size.height))
                            drawRect(Color(0xFF332D1E), topLeft = Offset(half, 0f), size = Size(half, size.height))
                        }
                    },
            )
            val stoppable = state.isStoppable()
            val disabled = state is MockState.Stopping
            val actionInteraction = remember { MutableInteractionSource() }
            val actionPressed by actionInteraction.collectIsPressedAsState()
            Box(
                Modifier.fillMaxHeight().weight(1f)
                    .drawWithCache {
                        val amberMetal = Brush.linearGradient(
                            0f to Color(0xFFFFD447),
                            0.55f to Color(0xFFFAC700),
                            1f to Color(0xFFD5A100),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        )
                        onDrawBehind {
                            if (disabled) {
                                drawRect(StuntColors.Idle)
                            } else {
                                drawRect(amberMetal)
                                if (actionPressed) {
                                    drawRect(Color.White.copy(alpha = 0.24f))
                                }
                            }
                        }
                    }
                    .clickable(
                        interactionSource = actionInteraction,
                        indication = null,
                        enabled = !disabled,
                        role = Role.Button,
                        onClick = if (stoppable) onStop else onStart,
                    ),
            ) {
                Text(
                    stringResource(
                        when (state) {
                            MockState.Stopping -> R.string.band_stopping
                            is MockState.Running, MockState.Starting -> R.string.band_stop
                            else -> R.string.band_start
                        },
                    ),
                    style = actionStyle,
                    color = if (disabled) StuntColors.TextSecondary else StuntColors.OnBrand,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp, top = 12.dp, end = 6.dp),
                )
            }
        }
    }
}

/** A disc segment: the box's own width is the disc's diameter, and the disc's bottom is the box's bottom. */
private val BandShape = GenericShape { size, _ ->
    val r = size.width / 2
    val disc = Path().apply { addOval(Rect(Offset(r, size.height - r), r)) }
    val box = Path().apply { addRect(Rect(Offset.Zero, size)) }
    op(disc, box, PathOperation.Intersect)
}

private val BandCoordStyle = ReadoutStyle.copy(fontSize = 15.sp, lineHeight = 18.sp, letterSpacing = 0.sp)
private val BandActionStyle = ReadoutStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)

/** Three twin-toned metallic harness strands with top and bottom terminal blocks joining each readout to the ring. */
@Composable
private fun Cables(modifier: Modifier) {
    Spacer(
        modifier.drawWithCache {
            val gap = 8.dp.toPx()
            val tile = (size.width - 2 * gap) / 3f
            val step = 3.5.dp.toPx()
            val blockW = 13.dp.toPx()
            val blockH = 2.5.dp.toPx()
            val strandW = 1.4.dp.toPx()
            val sheenW = 0.65.dp.toPx()
            val sheenShift = -0.35.dp.toPx()
            val socketFill = Color(0xFF1A1C1F)
            val socketBorder = Color(0xFF474B50)
            val socketHighlight = Color(0x2EFFFFFF)
            val strandDark = Color(0xFF2B2E33)
            val strandLight = Color(0xFF7D8389)
            val borderStroke = 0.6.dp.toPx()
            val centers = List(3) { k -> k * (tile + gap) + tile / 2f }
            onDrawBehind {
                for (x in centers) {
                    val bx = x - blockW / 2f
                    // Top terminal socket under ring housing.
                    drawRect(socketFill, topLeft = Offset(bx, 0f), size = Size(blockW, blockH))
                    drawRect(socketBorder, topLeft = Offset(bx, 0f), size = Size(blockW, blockH), style = Stroke(borderStroke))
                    drawLine(socketHighlight, Offset(bx, 0.5f), Offset(bx + blockW, 0.5f), borderStroke)
                    // Three twin-toned harness strands.
                    for (s in -1..1) {
                        val sx = x + s * step
                        drawLine(strandDark, Offset(sx, blockH), Offset(sx, size.height - blockH), strandW, StrokeCap.Butt)
                        drawLine(
                            strandLight,
                            Offset(sx + sheenShift, blockH),
                            Offset(sx + sheenShift, size.height - blockH),
                            sheenW,
                            StrokeCap.Butt,
                        )
                    }
                    // Bottom terminal socket above readout tile.
                    val bottomY = (size.height - blockH).coerceAtLeast(0f)
                    drawRect(socketFill, topLeft = Offset(bx, bottomY), size = Size(blockW, blockH))
                    drawRect(socketBorder, topLeft = Offset(bx, bottomY), size = Size(blockW, blockH), style = Stroke(borderStroke))
                    drawLine(socketHighlight, Offset(bx, bottomY + 0.5f), Offset(bx + blockW, bottomY + 0.5f), borderStroke)
                }
            }
        },
    )
}

/** 1×3 light readouts: SOURCE / ACC / UP. Only fields MockState.Running already has. */
@Composable
private fun Readouts(running: MockState.Running?, elapsedNowMs: State<Long>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val metres = stringResource(R.string.unit_metres)
        val source = running?.let { r ->
            when {
                r.routeCompleted -> stringResource(R.string.source_route_completed)
                r.routeFraction != null -> stringResource(R.string.source_route_pct, (r.routeFraction * 100).toInt())
                else -> stringResource(r.source.labelRes())
            }
        }
        ReadoutTile("SOURCE", source ?: "—", Modifier.weight(1f))
        ReadoutTile("ACC", running?.let { String.format(Locale.ROOT, "±%.1f %s", it.accuracyM, metres) } ?: "—", Modifier.weight(1f))
        UptimeReadoutTile(running, elapsedNowMs, Modifier.weight(1f))
    }
}

/** Isolated UP readout so only this tile recomposes each monotonic second tick. */
@Composable
private fun UptimeReadoutTile(running: MockState.Running?, elapsedNowMs: State<Long>, modifier: Modifier) {
    val value = running?.let {
        val snapshot = evaluatePushFreshness(
            nowElapsedMs = elapsedNowMs.value,
            startedAtElapsedMs = it.startedAtElapsedMs,
            lastPushElapsedMs = it.lastPushElapsedMs,
        )
        formatUptime(snapshot.uptimeSeconds)
    } ?: "—"
    ReadoutTile("UP", value, modifier)
}

@Composable
private fun ReadoutTile(head: String, value: String, modifier: Modifier) {
    val ink = LocalPanelInk.current
    Column(
        modifier
            .drawBehind {
                val r = CornerRadius(PanelRadius.toPx())
                val shadowOff = 1.5.dp.toPx()
                drawRoundRect(
                    color = if (ink.light) Color(0x33040507) else Color(0x4D040507),
                    topLeft = Offset(0f, shadowOff),
                    size = size,
                    cornerRadius = r,
                )
            }
            .clip(PanelShape)
            .drawWithCache {
                val edge = 1.dp.toPx()
                val r = CornerRadius(PanelRadius.toPx())
                val inset = Offset(edge / 2f, edge / 2f)
                val borderSize = Size(size.width - edge, size.height - edge)
                val fillBrush = Brush.linearGradient(
                    0f to if (ink.light) Color(0xFFECEBE9) else Color(0xFF313336),
                    1f to if (ink.light) Color(0xFFDDDCDA) else Color(0xFF252629),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
                val topGrooveH = 2.5.dp.toPx()
                val topGrooveColor = if (ink.light) Color(0x14000000) else Color(0x36000000)
                val highlightColor = if (ink.light) Color(0x70FFFFFF) else Color(0x28FFFFFF)
                onDrawBehind {
                    drawRect(fillBrush)
                    // Subtle recessed top micro-strip.
                    drawRect(topGrooveColor, topLeft = Offset(edge, edge), size = Size(size.width - edge * 2f, topGrooveH))
                    // Top-left 1dp bevel highlight.
                    drawLine(highlightColor, Offset(edge, edge), Offset(size.width - edge, edge), edge)
                    drawLine(highlightColor, Offset(edge, edge), Offset(edge, size.height - edge), edge)
                    drawRoundRect(ink.line, topLeft = inset, size = borderSize, cornerRadius = r, style = Stroke(edge))
                }
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text("■ $head", style = UnitStyle.copy(fontSize = 10.sp), color = ink.text2)
        Text(value, style = ReadoutStyle, color = ink.text, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** The ring's clock: the current epoch second, the head's 120ms step, and the fade of the cell lit last. */
private class ClockRing(val ring: PushRing) {
    val now = mutableLongStateOf(System.currentTimeMillis() / 1000)
    val head = Animatable(1f)
    val lit = Animatable(1f)
    var litSecond = Long.MIN_VALUE
}

/**
 * Ticks once per wall-clock second and watches the push count, only while running and RESUMED; otherwise the ring
 * is still (§6.8: nothing animates off screen; §6.11.2: Idle does not spin).
 */
@Composable
private fun rememberClockRing(running: MockState.Running?, resumed: Boolean, reducedMotion: Boolean): ClockRing {
    val clock = remember { ClockRing(PushRing()) }
    val count = rememberUpdatedState(running?.pushCount)
    if (running != null && resumed) {
        LaunchedEffect(reducedMotion) {
            try {
                while (true) {
                    val ms = System.currentTimeMillis()
                    clock.now.longValue = ms / 1000
                    count.value?.let { clock.ring.observe(ms / 1000, it) }
                    if (reducedMotion) {
                        clock.head.snapTo(1f)
                    } else {
                        launch {
                            clock.head.snapTo(0f)
                            clock.head.animateTo(1f, tween(120, easing = EnterEasing))
                        }
                    }
                    delay(1000 - ms % 1000)
                }
            } finally {
                clock.ring.pause()
            }
        }
        if (reducedMotion) {
            LaunchedEffect(Unit) {
                clock.lit.snapTo(1f)
                snapshotFlow { count.value }.collect { c ->
                    if (c != null) {
                        val s = System.currentTimeMillis() / 1000
                        clock.ring.observe(s, c)
                        if (clock.ring.cellAt(Math.floorMod(s, 60L).toInt(), s) == PushRing.Cell.Lit) {
                            clock.litSecond = s
                        }
                    }
                }
            }
        } else {
            LaunchedEffect(running.pushCount) {
                val s = System.currentTimeMillis() / 1000
                clock.ring.observe(s, running.pushCount)
                if (clock.ring.cellAt(Math.floorMod(s, 60L).toInt(), s) == PushRing.Cell.Lit && clock.litSecond != s) {
                    clock.litSecond = s
                    clock.lit.snapTo(0f)
                    clock.lit.animateTo(1f, tween(160))
                }
            }
        }
    }
    return clock
}

/**
 * 60 ticks, one per second of the minute, second 0 at the top. Lemon = a push was seen in that second; dim = not
 * watched, or a single quiet second; missing = ≥2 quiet seconds in a row. The white head is the wall clock.
 * Nested inside [RingHousing]'s metallic track with the inner lemon hairline arc.
 */
@Composable
private fun ClockRingCanvas(clock: ClockRing, running: Boolean, modifier: Modifier) {
    Spacer(
        modifier.drawWithCache {
            val rr = size.minDimension / 2
            val inner = rr - 22.dp.toPx()
            val tickWidth = 1.5.dp.toPx()
            val origin = Offset(size.width / 2f, size.height / 2f)
            val tickSegments = List(60) { i ->
                val angle = Math.toRadians(i * 6.0 - 90.0)
                val axis = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                (origin + axis * (rr - 16.dp.toPx())) to (origin + axis * (rr - 8.dp.toPx()))
            }
            onDrawBehind {
                drawArc(
                    StuntColors.Brand, startAngle = 200f, sweepAngle = 50f, useCenter = false,
                    topLeft = Offset(center.x - inner, center.y - inner), size = Size(inner * 2, inner * 2), style = Stroke(1.dp.toPx()),
                )

                val now = clock.now.longValue
                val litAlpha = clock.lit.value
                val litIndex = Math.floorMod(clock.litSecond, 60L).toInt()
                for (i in 0 until 60) {
                    val cell = if (running) clock.ring.cellAt(i, now) else PushRing.Cell.Unseen
                    val colour = when (cell) {
                        PushRing.Cell.Gap -> continue
                        PushRing.Cell.Lit -> StuntColors.Brand.copy(alpha = if (i == litIndex) litAlpha else 1f)
                        else -> StuntColors.GridLine
                    }
                    val (start, end) = tickSegments[i]
                    drawLine(colour, start, end, tickWidth)
                }
                if (running) {
                    val pos = Math.floorMod(now, 60L) - 1 + clock.head.value
                    tick(pos, rr - 19.dp.toPx(), rr - 5.dp.toPx(), 3.dp.toPx(), StuntColors.TextPrimary)
                }
            }
        },
    )
}

/** A radial line at clock position [pos] (0..60, 0 at the top, clockwise). */
private fun DrawScope.tick(pos: Float, from: Float, to: Float, width: Float, colour: Color) {
    val a = Math.toRadians(pos * 6.0 - 90.0)
    val dx = cos(a).toFloat()
    val dy = sin(a).toFloat()
    drawLine(colour, Offset(center.x + dx * from, center.y + dy * from), Offset(center.x + dx * to, center.y + dy * to), width)
}

@Composable
private fun CapabilityBanner(message: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = StuntColors.Pending,
            maxLines = 3,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(150.dp)) { EfButton(action, onAction) }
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
    is MockState.Failed -> StuntStatus.Failed
}

private fun MockSource.labelRes(): Int = when (this) {
    MockSource.Fixed -> R.string.source_fixed
    MockSource.Route -> R.string.source_route
    MockSource.Joystick -> R.string.source_joystick
    MockSource.Scenario -> R.string.source_scenario
}
