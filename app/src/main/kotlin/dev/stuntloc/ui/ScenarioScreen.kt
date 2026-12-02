package dev.stuntloc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.data.Settings
import dev.stuntloc.geo.EDGE_MARGIN_METRES
import dev.stuntloc.geo.LatLng
import dev.stuntloc.geo.Scenario
import dev.stuntloc.geo.ScenarioKind
import dev.stuntloc.geo.distanceMetres
import dev.stuntloc.geo.scenarios
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.reveal
import dev.stuntloc.ui.theme.PanelRadius
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import java.util.Locale

/**
 * Four test points around the target: centre, just inside, just outside, far away.
 *
 * This screen is what makes the tool a test fixture rather than a fake-GPS app: each row states what the system
 * under test SHOULD do with that point, so a wrong answer is obvious. Points come from core's scenarios(), so they
 * cannot drift out of step with each other. Tapping a row while pushing switches to it.
 */
@Composable
fun ScenarioScreen(
    settings: Settings,
    onRadiusChange: (Double) -> Unit,
    onPush: (LatLng) -> Unit,
    modifier: Modifier = Modifier,
) {
    var radiusText by rememberSaveable(settings.radiusM) { mutableStateOf(trim(settings.radiusM)) }
    val radius = radiusText.toDoubleOrNull()?.takeIf { it.isFinite() && it > EDGE_MARGIN_METRES }
    // Uses the last valid radius while the field is mid-edit.
    val points = remember(settings.target, radius ?: settings.radiusM) {
        scenarios(settings.target, radius ?: settings.radiusM)
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
        EfPanel(index = "01", code = "SCENARIO // GEOFENCE", title = stringResource(R.string.scenario_title), order = 0) {
            Text(stringResource(R.string.scenario_intro), style = MaterialTheme.typography.bodySmall, color = StuntColors.TextSecondary)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = radiusText,
                onValueChange = { text ->
                    radiusText = text
                    text.toDoubleOrNull()?.takeIf { it.isFinite() && it > EDGE_MARGIN_METRES }?.let(onRadiusChange)
                },
                singleLine = true,
                isError = radius == null,
                label = { Text(stringResource(R.string.scenario_radius), style = UnitStyle) },
                textStyle = ReadoutStyle.copy(color = StuntColors.TextPrimary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            if (radius == null) Text(stringResource(R.string.scenario_radius_bad), style = UnitStyle, color = StuntColors.Failed)
        }

        points.forEachIndexed { i, scenario ->
            Spacer(Modifier.height(10.dp))
            ScenarioTile(i + 1, scenario, settings.target, order = i + 1, onClick = { onPush(scenario.position) })
        }
    }
}

@Composable
private fun ScenarioTile(n: Int, scenario: Scenario, centre: LatLng, order: Int, onClick: () -> Unit) {
    val (name, expect, accent) = when (scenario.kind) {
        ScenarioKind.Centre -> Triple(R.string.scenario_centre, R.string.scenario_centre_expect, StuntColors.Running)
        ScenarioKind.InsideEdge -> Triple(R.string.scenario_inside, R.string.scenario_inside_expect, StuntColors.Running)
        ScenarioKind.OutsideEdge -> Triple(R.string.scenario_outside, R.string.scenario_outside_expect, StuntColors.Failed)
        ScenarioKind.Teleport -> Triple(R.string.scenario_teleport, R.string.scenario_teleport_expect, StuntColors.Pending)
    }
    val metres = distanceMetres(centre, scenario.position)

    Row(
        Modifier.fillMaxWidth()
            .reveal(order)
            .clip(PanelShape)
            .tileChrome(accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("%02d".format(n), style = UnitStyle.copy(fontWeight = FontWeight.Bold), color = StuntColors.Brand)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(name), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = StuntColors.TextPrimary, modifier = Modifier.weight(1f))
                Text(stringResource(expect), style = UnitStyle, color = accent)
            }
            Spacer(Modifier.height(4.dp))
            Row {
                Text(scenario.position.format(), style = UnitStyle, color = StuntColors.TextSecondary, modifier = Modifier.weight(1f))
                Text(distanceLabel(metres), style = UnitStyle, color = StuntColors.TextSecondary)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text("›", style = ReadoutStyle, color = StuntColors.Content)
    }
}

/** Surface fill, grid border, and a thin bar in the expectation colour down the left edge. */
private fun Modifier.tileChrome(accent: Color): Modifier = this.drawWithCache {
    val stroke = 1.dp.toPx()
    val r = CornerRadius(PanelRadius.toPx())
    onDrawBehind {
        drawRoundRect(StuntColors.Surface, cornerRadius = r)
        drawRoundRect(
            StuntColors.GridLine,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = r,
            style = Stroke(stroke),
        )
        drawRect(accent, size = Size(3.dp.toPx(), size.height))
    }
}

/** Measured with the same haversine the target system would use — the number shown is what it will see. */
private fun distanceLabel(metres: Double): String =
    if (metres >= 1000) String.format(Locale.ROOT, "%.2f km", metres / 1000)
    else String.format(Locale.ROOT, "%.2f m", metres)

/** 50.0 → "50", 12.5 → "12.5": what a person would type. */
private fun trim(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
