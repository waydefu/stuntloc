package dev.stuntloc.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

private val CHIP_CUT = 6.dp

/**
 * Small chamfered selector: yellow fill when selected, yellow outline otherwise. Two lines — a label and a value —
 * so a preset reads as "步行 / 5 km/h" rather than a bare number.
 */
@Composable
fun EfChip(label: String, value: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(ChamferShape(CHIP_CUT))
            .drawWithCache {
                val stroke = 1.dp.toPx()
                val border = chamferPath(size, CHIP_CUT.toPx(), inset = stroke / 2)
                onDrawBehind {
                    if (selected) drawRect(StuntColors.Brand)
                    else drawPath(border, StuntColors.GridLine, style = Stroke(stroke))
                }
            }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val color = if (selected) StuntColors.OnBrand else StuntColors.TextPrimary
        Text(label, style = UnitStyle, color = color)
        Text(value, style = UnitStyle, color = if (selected) StuntColors.OnBrand else StuntColors.TextSecondary)
    }
}
