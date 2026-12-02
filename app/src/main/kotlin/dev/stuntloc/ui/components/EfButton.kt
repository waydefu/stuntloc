package dev.stuntloc.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors

enum class EfButtonStyle {
    /** Solid yellow. One per screen: the action the screen exists for. */
    Primary,

    /** Yellow outline; fills on press. Everything else. */
    Secondary,
}

private val BUTTON_CUT = 8.dp

/**
 * Chamfered button. Pressing sweeps a fill across it left to right in 160 ms and flips the label to dark
 * (DESIGN.md §6.9). The sweep replaces the ripple, so the default indication is turned off.
 *
 * The sweep value is read in the draw lambda; only the pressed flag, which flips twice per tap, reaches
 * composition (for the label colour).
 */
@Composable
fun EfButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: EfButtonStyle = EfButtonStyle.Secondary,
    enabled: Boolean = true,
    accent: Color = StuntColors.Brand,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val sweep = animateFloatAsState(if (pressed && enabled) 1f else 0f, tween(160), label = "sweep")

    val frame = if (enabled) accent else StuntColors.GridLine
    val labelColor = when {
        !enabled -> StuntColors.TextSecondary
        style == EfButtonStyle.Primary -> StuntColors.OnBrand
        pressed -> StuntColors.OnBrand
        else -> accent
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(ChamferShape(BUTTON_CUT))
            .drawWithCache {
                val stroke = 1.dp.toPx()
                val border = chamferPath(size, BUTTON_CUT.toPx(), inset = stroke / 2)
                onDrawBehind {
                    if (style == EfButtonStyle.Primary) {
                        drawRect(if (enabled) accent else StuntColors.GridLine)
                        // On a solid button the press sweep is a light veil, not another coat of the same yellow.
                        drawRect(Color.White.copy(alpha = 0.28f), size = Size(size.width * sweep.value, size.height))
                    } else {
                        drawRect(accent, size = Size(size.width * sweep.value, size.height))
                        drawPath(border, frame, style = Stroke(stroke))
                    }
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = ReadoutStyle.copy(fontWeight = FontWeight.Bold),
                color = labelColor,
                modifier = Modifier.weight(1f),
                // A button label never wraps: two lines overflow the fixed 48dp height (seen on the 76dp header button).
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(8.dp))
            Text("›", style = ReadoutStyle.copy(fontWeight = FontWeight.Bold), color = labelColor)
        }
    }
}
