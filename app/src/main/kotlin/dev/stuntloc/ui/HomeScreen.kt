package dev.stuntloc.ui

import android.os.SystemClock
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.mock.MockSource
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.DigitRoll
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.FlagIndicator
import dev.stuntloc.ui.components.Hairline
import dev.stuntloc.ui.components.ScrambleText
import dev.stuntloc.ui.components.StatusCard
import dev.stuntloc.ui.components.reveal
import dev.stuntloc.ui.theme.CoordinateStyle
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.StuntStatus
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.rememberRunningMotion
import java.util.Locale

/**
 * The status screen: is it pushing, where to, and is the marking working — in one glance.
 *
 * Every infinite animation comes from one [rememberRunningMotion], which is null unless the pusher is running and
 * the screen is RESUMED, so a still screen means a stopped pusher (§6.7). The panel wipes on entry are finite.
 */
@Composable
fun HomeScreen(
    state: MockState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenDevOptions: () -> Unit,
    backgroundRestricted: Boolean,
    onAllowBackground: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = state as? MockState.Running
    val motion = rememberRunningMotion(running != null)
    val status = state.toStatus()

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        StatusCard(status = status, motion = motion, modifier = Modifier.fillMaxWidth().reveal(0)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("01", style = UnitStyle.copy(fontWeight = FontWeight.Bold), color = StuntColors.Brand)
                Spacer(Modifier.width(10.dp))
                ScrambleText("STATUS // MOCK FEED", style = UnitStyle, color = StuntColors.TextSecondary)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.home_status_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = StuntColors.TextPrimary,
            )
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))

            // formatLat/formatLon pin Locale.ROOT and a fixed width, so DigitRoll's composition stays stable.
            val position = running?.current
            DigitRoll(position?.formatLat() ?: "—", CoordinateStyle, StuntColors.TextPrimary)
            DigitRoll(position?.formatLon() ?: "—", CoordinateStyle, StuntColors.TextPrimary)

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(running?.source.labelRes()), style = UnitStyle, color = StuntColors.TextSecondary)
                val metres = stringResource(R.string.unit_metres)
                Text(
                    running?.let { String.format(Locale.ROOT, "±%.1f %s", it.accuracyM, metres) } ?: "",
                    style = UnitStyle,
                    color = StuntColors.TextSecondary,
                )
            }
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))

            FlagIndicator(
                status = status,
                glow = motion?.glow,
                label = stringResource(
                    when {
                        running == null -> R.string.flag_off
                        running.verified -> R.string.flag_ok
                        else -> R.string.flag_unverified
                    },
                ),
                token = stringResource(
                    when {
                        running == null -> R.string.token_mock_idle
                        running.verified -> R.string.token_mock_true
                        else -> R.string.token_mock_unknown
                    },
                ),
            )
        }

        Spacer(Modifier.height(14.dp))

        Column(Modifier.reveal(1)) {
            // Not a gate — pushing works while this app is on screen — but the tool's whole use is another app in
            // front, so the warning stays up until the exemption is granted.
            if (backgroundRestricted) {
                Text(stringResource(R.string.need_background), style = MaterialTheme.typography.bodyMedium, color = StuntColors.Pending)
                Spacer(Modifier.height(10.dp))
                EfButton(stringResource(R.string.need_background_action), onAllowBackground)
                Spacer(Modifier.height(14.dp))
            }
            when (state) {
                is MockState.NeedLocationPermission -> Gate(
                    stringResource(R.string.need_permission), stringResource(R.string.need_permission_action), onRequestPermission,
                )
                is MockState.NeedLocationEnabled -> Gate(
                    stringResource(R.string.need_location_enabled), stringResource(R.string.need_location_enabled_action), onOpenLocationSettings,
                )
                is MockState.NeedDevOptionsSelection -> Gate(
                    stringResource(R.string.need_dev_options), stringResource(R.string.need_dev_options_action), onOpenDevOptions,
                )
                is MockState.Failed -> Gate(
                    stringResource(R.string.failed_prefix, state.reason), stringResource(R.string.home_start), onStart,
                    color = StuntColors.Failed,
                )
                MockState.Idle -> EfButton(stringResource(R.string.home_start), onStart, style = EfButtonStyle.Primary)
                is MockState.Running -> EfButton(stringResource(R.string.home_stop), onStop)
            }
        }

        Spacer(Modifier.height(14.dp))

        EfPanel(index = "02", code = "TELEMETRY // UPLINK", title = stringResource(R.string.home_telemetry_title), order = 2) {
            val elapsed = running?.let { (SystemClock.elapsedRealtime() - it.startedAtElapsedMs) / 1000 }
            Readout(stringResource(R.string.label_pushes), running?.pushCount?.toString() ?: "—", stringResource(R.string.unit_times))
            Readout(stringResource(R.string.label_elapsed), elapsed?.toString() ?: "—", stringResource(R.string.unit_seconds))
        }
    }
}

@Composable
private fun Readout(label: String, value: String, unit: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = UnitStyle, color = StuntColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = ReadoutStyle, color = StuntColors.TextPrimary)
        Text(" $unit", style = UnitStyle, color = StuntColors.TextSecondary)
    }
}

/** A shut gate: what is wrong, and the one action that fixes it. */
@Composable
private fun Gate(message: String, action: String, onAction: () -> Unit, color: Color = StuntColors.Pending) {
    Column {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = color)
        Spacer(Modifier.height(10.dp))
        EfButton(action, onAction, style = EfButtonStyle.Primary)
    }
}

private fun MockState.toStatus(): StuntStatus = when (this) {
    MockState.Idle -> StuntStatus.Idle
    MockState.NeedLocationPermission,
    MockState.NeedLocationEnabled,
    MockState.NeedDevOptionsSelection,
    -> StuntStatus.Pending
    is MockState.Running -> if (verified) StuntStatus.Running else StuntStatus.Pending
    is MockState.Failed -> StuntStatus.Failed
}

private fun MockSource?.labelRes(): Int = when (this) {
    MockSource.Fixed, null -> R.string.source_fixed
    MockSource.Route -> R.string.source_route
    MockSource.Joystick -> R.string.source_joystick
    MockSource.Scenario -> R.string.source_scenario
}
