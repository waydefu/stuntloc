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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.ui.gateLabelRes
import dev.stuntloc.mock.MockState
import dev.stuntloc.mock.PushFreshness
import dev.stuntloc.ui.theme.DisplayStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.rememberMonotonicElapsedMs
import java.text.NumberFormat
import java.util.Locale

/**
 * The sub-page header (DESIGN.md §6.11.2): `«` and the page title on the left, live freshness-aware push status on
 * the right, a 1dp neon rule underneath.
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
    val badge by rememberFreshnessBadge(running, elapsedNowMs)

    val (color, hollow, text) = when (state) {
        MockState.Idle -> Triple(StuntColors.TextSecondary, true, stringResource(R.string.flag_off))
        MockState.Starting -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_starting))
        MockState.Stopping -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_stopping))
        MockState.NeedLocationPermission,
        MockState.NeedLocationEnabled,
        MockState.NeedDevOptionsSelection,
        -> Triple(StuntColors.Pending, true, stringResource(state.gateLabelRes()!!))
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
        is MockState.Failed -> if (state.needsCleanup) {
            Triple(StuntColors.Pending, false, stringResource(R.string.status_cleanup_unconfirmed))
        } else {
            Triple(StuntColors.Failed, false, stringResource(R.string.strip_failed))
        }
    }

    // The push count says what it is, on screen and to TalkBack (issue #63): it used to be a bare number.
    val pushCount = running?.let {
        stringResource(R.string.strip_push_count, NumberFormat.getIntegerInstance(Locale.ROOT).format(it.pushCount))
    }
    val navDescription = if (pushCount == null) {
        stringResource(R.string.strip_nav_description, page, text)
    } else {
        stringResource(R.string.strip_nav_description_push, page, text, pushCount)
    }

    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(StuntColors.Background)
            .drawWithCache {
                // The 1dp neon rule under the strip: a blurred band behind a crisp line, cached per size.
                val line = 1.dp.toPx()
                val glow = 4.dp.toPx()
                val y = size.height - line / 2
                onDrawBehind {
                    drawRect(StuntColors.Brand.copy(alpha = 0.12f), Offset(0f, size.height - glow), Size(size.width, glow))
                    drawLine(StuntColors.Brand, Offset(0f, y), Offset(size.width, y), line)
                }
            }
            .clickable(role = Role.Button, onClick = onHome)
            .semantics(mergeDescendants = true) { contentDescription = navDescription }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StripLayout(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("« ", style = TitleStyle, color = StuntColors.Brand)
                    Text(page, style = TitleStyle, color = StuntColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            status = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(8.dp)) {
                        val r = size.minDimension / 2
                        if (hollow) drawCircle(color, r - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                        else drawCircle(color, r)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(text, style = UnitStyle, color = StuntColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            count = pushCount?.let { label ->
                {
                    Text(
                        label,
                        style = UnitStyle,
                        color = StuntColors.TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("strip_push_count"),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Title on the left; status, then the push count, on the right. The count is the first thing to go: it is shown only
 * when the title still keeps [stripTitleMin] beside it, so at large font sizes on a narrow phone the page name and
 * the status are never squeezed out by a number (issue #63).
 */
@Composable
private fun StripLayout(
    title: @Composable () -> Unit,
    status: @Composable () -> Unit,
    count: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            title()
            status()
            count?.invoke()
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val gap = STRIP_GAP.roundToPx()
        val width = constraints.maxWidth
        val countPlaceable = measurables.getOrNull(2)?.measure(Constraints())
        val statusPlaceable = measurables[1].measure(Constraints(maxWidth = width))
        val showCount = countPlaceable != null &&
            stripShowsCount(width, statusPlaceable.width, countPlaceable.width, gap, stripTitleMin(fontScale).roundToPx())
        val right = statusPlaceable.width + if (showCount) gap + countPlaceable.width else 0
        val titlePlaceable = measurables[0].measure(Constraints(maxWidth = (width - right - gap).coerceAtLeast(0)))
        val height = maxOf(
            titlePlaceable.height,
            statusPlaceable.height,
            if (showCount) countPlaceable.height else 0,
            constraints.minHeight,
        )
        layout(width, height) {
            titlePlaceable.placeRelative(0, (height - titlePlaceable.height) / 2)
            var x = width
            if (showCount) {
                x -= countPlaceable.width
                countPlaceable.placeRelative(x, (height - countPlaceable.height) / 2)
                x -= gap
            }
            x -= statusPlaceable.width
            statusPlaceable.placeRelative(x, (height - statusPlaceable.height) / 2)
        }
    }
}

/** Whether the push count fits: everything on the right, two gaps, and still [minTitle] left for the page title. */
internal fun stripShowsCount(width: Int, statusWidth: Int, countWidth: Int, gap: Int, minTitle: Int): Boolean =
    width - statusWidth - gap - countWidth - gap >= minTitle

private val STRIP_GAP = 8.dp

/**
 * Room the page title keeps before the push count gives way. « plus the two characters every page name has are 48dp at
 * 16sp and grow with the font. At 1× it is 80dp: more would drop a five-digit count from a 360dp strip.
 */
internal fun stripTitleMin(fontScale: Float): Dp = maxOf(80.dp, 50.dp * fontScale)

private val TitleStyle = DisplayStyle.copy(fontSize = 16.sp)
