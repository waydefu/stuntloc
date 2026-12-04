package dev.stuntloc.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.PushFreshness
import dev.stuntloc.mock.evaluatePushFreshness
import dev.stuntloc.mock.toFreshnessBadge
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.rememberMonotonicElapsedMs
import java.text.NumberFormat
import java.util.Locale

/**
 * The sub-page header (DESIGN.md §6.11.2): breadcrumb on the left, live freshness-aware push status on the right.
 *
 * Keeps §5's rule visible while [SubpageBottomBar] provides the primary bottom return-home action.
 */
@Composable
fun TopStrip(
    page: String,
    state: MockState,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
    animationsActive: Boolean = true,
) {
    val running = state as? MockState.Running
    val elapsedNowMs = rememberMonotonicElapsedMs(running != null && animationsActive)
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

    val (color, hollow, text) = when (state) {
        MockState.Idle -> Triple(StuntColors.TextSecondary, true, stringResource(R.string.flag_off))
        MockState.Starting -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_starting))
        MockState.Stopping -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_stopping))
        MockState.NeedLocationPermission,
        MockState.NeedLocationEnabled,
        MockState.NeedDevOptionsSelection,
        -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_pending))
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
        is MockState.Failed -> Triple(StuntColors.Failed, false, stringResource(R.string.strip_failed))
    }

    val navDescription = stringResource(R.string.strip_nav_description, page, text)

    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(StuntColors.Background)
            .clickable(role = Role.Button, onClick = onHome)
            .semantics(mergeDescendants = true) { contentDescription = navDescription }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("// ", style = UnitStyle, color = StuntColors.Brand)
            Text(stringResource(R.string.tab_home), style = UnitStyle, color = StuntColors.TextSecondary, maxLines = 1)
            Text(" / ", style = UnitStyle, color = StuntColors.GridLine)
            Text(page, style = UnitStyle, color = StuntColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(8.dp)) {
                val r = size.minDimension / 2
                if (hollow) drawCircle(color, r - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                else drawCircle(color, r)
            }
            Spacer(Modifier.width(6.dp))
            Text(text, style = UnitStyle, color = StuntColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (running != null) {
                Text(
                    "  " + NumberFormat.getIntegerInstance(Locale.ROOT).format(running.pushCount),
                    style = UnitStyle,
                    color = StuntColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
