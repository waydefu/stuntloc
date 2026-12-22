package dev.stuntloc.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/** One option of an [EfSegmented]: a label and a value, so a preset reads as "步行 / 5" rather than a bare number. */
data class Segment(val label: String, val value: String)

/**
 * Segmented control (DESIGN.md §6.11.2, ref. 02): chamfered cells, the selected one lit amber, the rest dark with a
 * plain amber line. [selected] may be -1 (nothing matches), which lights nothing.
 */
@Composable
fun EfSegmented(options: List<Segment>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (options.isEmpty()) return
    val ink = LocalInk.current
    Row(
        modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, option ->
            val on = i == selected
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .then(if (on) Modifier.neonFill(StuntColors.Brand, PillShape) else Modifier.border(1.dp, StuntColors.ControlLine, PillShape))
                    .clip(PillShape)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(i) })
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(option.label, style = UnitStyle, color = if (on) StuntColors.OnBrand else ink.text)
                if (option.value.isNotEmpty()) {
                    Text(option.value, style = UnitStyle, color = if (on) StuntColors.OnBrand else ink.text2)
                }
            }
        }
    }
}
