package dev.stuntloc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.geo.LatLng
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.blockOverlayTouch
import dev.stuntloc.ui.components.neonOutline
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle


/** What is wrong (a gate, a failure, a missing capability), as cards between the search box and the map. */
@Composable
internal fun Alerts(
    state: MockState,
    cleanupConfirmed: CleanupConfirmation?,
    backgroundRestricted: Boolean,
    onAllowBackground: () -> Unit,
    notificationMissing: Boolean,
    onAllowNotifications: () -> Unit,
    modifier: Modifier,
    targetWriteFailed: LatLng? = null,
    onRetryWrite: (() -> Unit)? = null,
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
                action = onRetryWrite?.let { stringResource(R.string.settings_write_retry) to it },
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
                action = if (gate) stringResource(R.string.gate_cancel_action) to onCancelGate else null,
                maxLines = if (state is MockState.Failed || gate) Int.MAX_VALUE else 3,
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
    action: Pair<String, () -> Unit>? = null,
    maxLines: Int = 3,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .blockOverlayTouch()
            .neonOutline(colour, PillShape, 1.dp)
            .clip(PillShape)
            .background(PlateFill)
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
internal fun StyleError(message: String, onRetry: (() -> Unit)?, modifier: Modifier) {
    Column(
        modifier
            .padding(horizontal = 24.dp)
            .blockOverlayTouch()
            .neonOutline(StuntColors.Failed, PillShape, 1.dp)
            .clip(PillShape)
            .background(PlateFill)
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

private val HAZARD_WIDTH = 8.dp
