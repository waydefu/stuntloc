package dev.stuntloc.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.mock.FreshnessBadge
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.PushFreshness
import dev.stuntloc.mock.evaluatePushFreshness
import dev.stuntloc.mock.toFreshnessBadge
import dev.stuntloc.ui.theme.MainKeyBottom
import dev.stuntloc.ui.theme.MainKeyHeight
import dev.stuntloc.ui.theme.MainKeyShape
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StopKeyGap
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.rememberMonotonicElapsedMs

fun MockState.isStoppable(): Boolean =
    this is MockState.Running || this is MockState.Starting

fun shouldSuppressAutoAbout(state: MockState): Boolean =
    state !is MockState.Idle

/**
 * A full-screen pointer-input hit target wins Compose sibling hit testing without consuming events
 * from descendants (which could cancel their scroll or drag gestures). Native map interop and
 * accessibility traversal still require real UI verification.
 */
fun Modifier.blockOverlayTouch(): Modifier = this
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent()
            }
        }
    }
    .semantics { isTraversalGroup = true }

/**
 * Always-visible stop banner for overlays ([UsageNoticeScreen], [AboutOverlay], [FullNoticeScreen],
 * [TechDetailScreen], [LicenseScreen]) whenever a push run is active, starting, or stopping (STL-33).
 * Zero animation delay so stopping is always immediate.
 */
@Composable
fun ActiveRunStopBanner(
    state: MockState,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.isStoppable() && state !is MockState.Stopping && !state.needsCleanup) return

    val running = state as? MockState.Running
    val elapsedNowMs = rememberMonotonicElapsedMs(running != null)
    val badge by rememberFreshnessBadge(running, elapsedNowMs)

    val (dotColor, hollow, statusText) = when (state) {
        MockState.Starting -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_starting))
        MockState.Stopping -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_stopping))
        is MockState.Running -> when (badge?.freshness) {
            PushFreshness.Stalled -> Triple(
                StuntColors.Pending,
                true,
                stringResource(R.string.push_stalled_age, badge?.staleAgeSeconds ?: 0L),
            )
            PushFreshness.Stale -> Triple(
                StuntColors.Failed,
                false,
                stringResource(R.string.push_stale_age, badge?.staleAgeSeconds ?: 0L),
            )
            else -> if (state.verified) {
                Triple(StuntColors.Running, false, stringResource(R.string.strip_running_ok))
            } else {
                Triple(StuntColors.Pending, true, stringResource(R.string.strip_running_unverified))
            }
        }
        // Two lines cannot hold the full notice; the banner names the condition and the home alert shows the rest.
        is MockState.Failed -> Triple(StuntColors.Pending, false, stringResource(R.string.strip_cleanup_unconfirmed))
        else -> return
    }

    val stopping = state is MockState.Stopping
    val stopLabel = stringResource(
        when {
            stopping -> R.string.console_stopping
            state.needsCleanup -> R.string.cleanup_retry
            else -> R.string.console_stop_push
        },
    )

    Row(
        modifier
            .testTag("active_run_stop_banner")
            .fillMaxWidth()
            .neonOutline(dotColor, PanelShape, 1.dp)
            .clip(PanelShape)
            .background(StuntColors.Surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(8.dp)) {
                val r = size.minDimension / 2
                if (hollow) drawCircle(dotColor, r - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                else drawCircle(dotColor, r)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                statusText,
                style = UnitStyle,
                color = StuntColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .testTag("active_run_stop_button")
                .heightIn(min = 48.dp)
                .neonOutline(if (stopping) StuntColors.Idle else StuntColors.Failed, PillShape)
                .clip(PillShape)
                .background(StuntColors.Surface)
                .clickable(enabled = !stopping, role = Role.Button, onClick = onStop)
                .semantics { contentDescription = stopLabel }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stopLabel,
                style = ReadoutStyle.copy(fontWeight = FontWeight.Bold),
                color = if (stopping) StuntColors.TextSecondary else StuntColors.Failed,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Fixed bottom bar of the settings page (U15 + STL-33), never on Home: 首頁 and, while a run can be stopped, the stop key
 * with Home's shape and height at the same bottom edge. Returning Home never stops a run.
 */
@Composable
fun SubpageBottomBar(
    state: MockState,
    onHome: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showStop = state.isStoppable() || state is MockState.Stopping || state.needsCleanup
    Column(
        modifier
            .fillMaxWidth()
            .background(StuntColors.Background)
            .navigationBarsPadding()
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = MainKeyBottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(StopKeyGap), verticalAlignment = Alignment.CenterVertically) {
            HomeKey(onHome)
            if (showStop) StopKey(state, onStop, Modifier.weight(1f))
        }
        // Not on a phone on its side: the page above needs the line more.
        val tall = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } >= 480.dp
        if (state is MockState.Idle && tall) {
            Text(
                CopyCatalog.quip(QuipContext.RETURN_HOME).text,
                style = MaterialTheme.typography.labelSmall,
                color = StuntColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun HomeKey(onHome: () -> Unit) {
    val label = stringResource(R.string.console_back_home)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pose = rememberKeyPose(KeyLook.Menu, pressed)
    Box(
        Modifier
            .testTag("subpage_home_button")
            .heightIn(min = 48.dp)
            .machinedKey(pose, PillShape)
            .focusOutline(interaction, StuntColors.Brand, PillShape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onHome)
            .semantics { contentDescription = label }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .onCap(pose),
        contentAlignment = Alignment.Center,
    ) {
        // The short page name on the key; TalkBack reads the label.
        Text(
            "« " + stringResource(R.string.tab_home),
            style = ReadoutStyle.copy(fontWeight = FontWeight.Bold),
            color = StuntColors.TextPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StopKey(state: MockState, onStop: () -> Unit, modifier: Modifier) {
    val stopping = state is MockState.Stopping
    val label = stringResource(
        when {
            stopping -> R.string.console_stopping
            state.needsCleanup -> R.string.cleanup_retry
            else -> R.string.console_stop_short
        },
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pose = rememberKeyPose(if (stopping) KeyLook.Off else KeyLook.Stop, pressed)
    Box(
        modifier
            .testTag("subpage_stop_button")
            .height(MainKeyHeight)
            .machinedKey(pose, MainKeyShape)
            .focusOutline(interaction, StuntColors.Failed, MainKeyShape)
            .clickable(interaction, indication = null, enabled = !stopping, role = Role.Button, onClick = onStop)
            .semantics { contentDescription = label }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .onCap(pose),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = StopKeyStyle,
            color = if (stopping) StuntColors.TextSecondary else StuntColors.Failed,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val StopKeyStyle = ReadoutStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)

/**
 * The freshness badge of a run, re-derived as [elapsedNowMs] ticks. Keyed on the run's start only: each push
 * changes `lastPushElapsedMs`, which is read through [rememberUpdatedState] so the derivation is not rebuilt.
 */
@Composable
internal fun rememberFreshnessBadge(running: MockState.Running?, elapsedNowMs: State<Long>): State<FreshnessBadge?> {
    val lastPushElapsedMs = rememberUpdatedState(running?.lastPushElapsedMs)
    val startedAtElapsedMs = running?.startedAtElapsedMs
    return remember(startedAtElapsedMs, elapsedNowMs) {
        derivedStateOf {
            val lastPush = lastPushElapsedMs.value
            if (startedAtElapsedMs != null && lastPush != null) {
                evaluatePushFreshness(
                    nowElapsedMs = elapsedNowMs.value,
                    startedAtElapsedMs = startedAtElapsedMs,
                    lastPushElapsedMs = lastPush,
                ).toFreshnessBadge()
            } else {
                null
            }
        }
    }
}
