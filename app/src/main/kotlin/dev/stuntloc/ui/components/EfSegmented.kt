package dev.stuntloc.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/** One option of an [EfSegmented]: a label and a value, so a preset reads as "步行 / 5" rather than a bare number. */
data class Segment(val label: String, val value: String)

/**
 * Segmented pill (DESIGN.md §6.11.2, ref. 02): a 1dp outline with a solid lemon block under the selected option
 * that slides to a new selection in 200ms. [selected] may be -1 (nothing matches), which hides the block.
 *
 * The block position is read only in the draw lambda, so the slide never recomposes the row.
 */
@Composable
fun EfSegmented(options: List<Segment>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val ink = LocalInk.current
    val pos = animateFloatAsState(
        selected.coerceAtLeast(0).toFloat(),
        tween(200, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
        label = "segment",
    )
    Row(
        modifier
            .fillMaxWidth()
            .clip(PillShape)
            .drawWithCache {
                val stroke = 1.dp.toPx()
                val r = CornerRadius(size.height / 2)
                val w = size.width / options.size
                onDrawBehind {
                    if (selected >= 0) {
                        drawRoundRect(StuntColors.Brand, topLeft = Offset(pos.value * w, 0f), size = Size(w, size.height), cornerRadius = r)
                    }
                    drawRoundRect(
                        ink.line,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = r,
                        style = Stroke(stroke),
                    )
                }
            },
    ) {
        options.forEachIndexed { i, option ->
            val on = i == selected
            Column(
                Modifier.weight(1f).clickable(role = Role.RadioButton) { onSelect(i) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(option.label, style = UnitStyle, color = if (on) StuntColors.OnBrand else ink.text)
                if (option.value.isNotEmpty()) {
                    Text(option.value, style = UnitStyle, color = if (on) StuntColors.OnBrand else ink.text2)
                }
            }
        }
    }
}
