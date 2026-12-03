package dev.stuntloc.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import java.text.NumberFormat
import java.util.Locale

/**
 * The sub-page header (DESIGN.md §6.11.2): breadcrumb on the left, push status on the right, 32dp.
 *
 * With hub-and-spoke navigation there is no tab bar on sub-pages, so this is what keeps §5's rule — the user can
 * always see whether a push is running and that the mock flag is on. The lamp is static and the count updates
 * without rolling: the clock ring on Home is where things move. Tapping either half goes Home.
 */
@Composable
fun TopStrip(page: String, state: MockState, onHome: () -> Unit, modifier: Modifier = Modifier) {
    val running = state as? MockState.Running
    val (color, hollow, text) = when (state) {
        MockState.Idle -> Triple(StuntColors.TextSecondary, true, stringResource(R.string.flag_off))
        MockState.Starting -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_starting))
        MockState.Stopping -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_stopping))
        MockState.NeedLocationPermission,
        MockState.NeedLocationEnabled,
        MockState.NeedDevOptionsSelection,
        -> Triple(StuntColors.Pending, true, stringResource(R.string.strip_pending))
        is MockState.Running -> if (state.verified) {
            Triple(StuntColors.Running, false, stringResource(R.string.strip_running_ok))
        } else {
            Triple(StuntColors.Running, true, stringResource(R.string.strip_running_unverified))
        }
        is MockState.Failed -> Triple(StuntColors.Failed, false, stringResource(R.string.strip_failed))
    }

    Row(
        modifier.fillMaxWidth().height(32.dp).background(StuntColors.Background).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = onHome),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("// ", style = UnitStyle, color = StuntColors.Brand)
            Text(stringResource(R.string.tab_home), style = UnitStyle, color = StuntColors.TextSecondary)
            Text(" / ", style = UnitStyle, color = StuntColors.GridLine)
            Text(page, style = UnitStyle, color = StuntColors.TextPrimary)
        }
        Row(
            Modifier.fillMaxHeight().clickable(role = Role.Button, onClick = onHome),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(8.dp)) {
                val r = size.minDimension / 2
                if (hollow) drawCircle(color, r - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                else drawCircle(color, r)
            }
            Spacer(Modifier.width(6.dp))
            Text(text, style = UnitStyle, color = StuntColors.TextPrimary)
            if (running != null) {
                Text(
                    "  " + NumberFormat.getIntegerInstance(Locale.ROOT).format(running.pushCount),
                    style = UnitStyle,
                    color = StuntColors.TextSecondary,
                )
            }
        }
    }
}
