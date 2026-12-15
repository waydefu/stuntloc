package dev.stuntloc.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import dev.stuntloc.ui.theme.statusColor
import dev.stuntloc.ui.theme.statusTextColor
import dev.stuntloc.ui.theme.StuntStatus

/**
 * The mock-flag light. **Green, not a red warning.**
 *
 * While this tool is working correctly the flag is supposed to be set, so a red warning would read as a defect to
 * be fixed. What the user needs at a glance is confirmation that the marking is working — if they are testing
 * their own anti-mock path, an unlit light is the broken state.
 *
 * The glow is a pre-drawn radial gradient whose alpha is animated, not `Modifier.blur` with an animated radius:
 * blur forces an offscreen render pass, and the docs are explicit that an animated blur radius is the expensive
 * way to do this.
 *
 * @param glow breathing intensity, or null when stopped — then the light is drawn dim and still.
 */
@Composable
fun FlagIndicator(
    status: StuntStatus,
    glow: State<Float>?,
    label: String,
    token: String,
    modifier: Modifier = Modifier,
) {
    val accent = statusColor(status)

    Row(modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        // Own layer: the breathing glow redraws every frame and must not re-record the ring layer around it.
        Canvas(Modifier.size(INDICATOR_SIZE).graphicsLayer()) {
            // Read inside the draw lambda: this is a draw-only invalidation, no recomposition.
            val intensity = glow?.value ?: 0f
            val core = size.minDimension * 0.22f

            if (intensity > 0f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.40f * intensity),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = size.minDimension / 2,
                    ),
                    radius = size.minDimension / 2,
                    center = center,
                )
            }
            drawCircle(
                color = if (glow == null) accent.copy(alpha = 0.35f) else accent,
                radius = core,
                center = center,
            )
        }

        Spacer(Modifier.width(10.dp))

        // Plain language on top, the technical token underneath: one line serves non-engineers, the other serves
        // engineers, and nobody has to flip a switch.
        Column {
            Text(label, style = ReadoutStyle, color = StuntColors.TextPrimary)
            Text(token, style = UnitStyle, color = statusTextColor(status))
        }
    }
}

private val INDICATOR_SIZE = 28.dp
