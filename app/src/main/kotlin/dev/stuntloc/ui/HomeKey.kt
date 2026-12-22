package dev.stuntloc.ui

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.KeyLook
import dev.stuntloc.ui.components.focusOutline
import dev.stuntloc.ui.components.isStoppable
import dev.stuntloc.ui.components.machinedKey
import dev.stuntloc.ui.components.onCap
import dev.stuntloc.ui.components.rememberKeyPose
import dev.stuntloc.ui.theme.MainKeyHeight
import dev.stuntloc.ui.theme.MainKeyShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import kotlinx.coroutines.delay


/**
 * Start / stop, or for a gate its fix. Start is a glowing amber cap that stands up; while a run can be stopped it is a dark
 * one, latched in, with red light around it, so the two never look alike under a thumb.
 */
@Composable
internal fun MainKey(
    state: MockState,
    cleanupConfirmed: CleanupConfirmation?,
    /** Null while what the tab would start is not ready: no route, no usable radius. */
    onStart: (() -> Unit)?,
    actions: StuntActions,
    permissionHelp: PermissionHelp,
    modifier: Modifier = Modifier,
) {
    val gate: Pair<Int, () -> Unit>? = when (state) {
        MockState.NeedLocationPermission -> permissionHelp.actionRes() to actions.requestPermission
        MockState.NeedLocationEnabled -> R.string.need_location_enabled_action to actions.openLocationSettings
        MockState.NeedDevOptionsSelection -> R.string.need_dev_options_action to actions.openDevOptions
        // The push has stopped but provider removal is unconfirmed (issue #46): the key retries the cleanup.
        is MockState.Failed -> if (state.needsCleanup) R.string.cleanup_retry to actions.stop else null
        MockState.Idle, MockState.Starting, MockState.Stopping, is MockState.Running -> null
    }
    val stoppable = state.isStoppable()
    // Right after a confirmed retry the key that said 重試清理 would be 開始 under the same thumb: it waits a moment.
    val locked = gate == null && !stoppable && cleanupConfirmed == CleanupConfirmation.Locked
    val disabled = state is MockState.Stopping || locked || (gate == null && !stoppable && onStart == null)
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
    val onClick = gate?.second ?: if (stoppable) actions.stop else onStart ?: {}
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
            .fillMaxWidth()
            .height(MainKeyHeight)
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
internal fun rememberCleanupConfirmation(state: MockState, confirmedAtMs: Long): CleanupConfirmation? {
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

private val MainKeyStyle = ReadoutStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
