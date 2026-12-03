package dev.stuntloc.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.rememberReducedMotion

enum class EfButtonStyle {
    /** Solid amber, dark label. One per screen: the action the screen exists for. */
    Primary,

    /**
     * Everything else; lemon fills it on press. On dark a 1dp outline; on a light panel ([LocalInk]) solid
     * `#252525` with a light label — the spec's `Dark` pill, since an outline barely shows on light grey.
     */
    Secondary,
}

/** Enter easing from DESIGN.md §6.11.1. */
private val EnterEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/**
 * Endfield's pill button, `── label ⊙` (DESIGN.md §6.11.2): a lead line, the label, a ring icon. Pressing stretches
 * the lead line 14→22dp (spec 16→28, shortened so two-character labels fit a 120dp slot) and sweeps a fill left to right in 120ms; the sweep replaces the ripple.
 *
 * The press progress is read only in draw lambdas; only the pressed flag, which flips twice per tap, reaches
 * composition (for the label colour).
 */
@Composable
fun EfButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: EfButtonStyle = EfButtonStyle.Secondary,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()
    val pressTarget = if (pressed && enabled) 1f else 0f
    val press: State<Float> = if (reducedMotion) {
        rememberUpdatedState(pressTarget)
    } else {
        animateFloatAsState(pressTarget, tween(120, easing = EnterEasing), label = "press")
    }

    val primary = style == EfButtonStyle.Primary
    val solid = !primary && LocalInk.current.light
    val fg = when {
        !enabled -> StuntColors.TextSecondary
        primary || pressed -> StuntColors.OnBrand
        else -> StuntColors.TextPrimary
    }

    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(PillShape)
            .drawWithCache {
                val stroke = 1.dp.toPx()
                val r = CornerRadius(size.height / 2)
                val inset = Offset(stroke / 2, stroke / 2)
                val borderSize = Size(size.width - stroke, size.height - stroke)
                onDrawBehind {
                    if (primary) {
                        drawRect(if (enabled) StuntColors.Content else StuntColors.Idle)
                        drawRect(Color.White.copy(alpha = 0.28f), size = Size(size.width * press.value, size.height))
                    } else if (solid) {
                        drawRect(if (enabled) StuntColors.Surface else StuntColors.Idle)
                        drawRect(StuntColors.Brand, size = Size(size.width * press.value, size.height))
                    } else {
                        drawRect(StuntColors.Brand, size = Size(size.width * press.value, size.height))
                        drawRoundRect(
                            if (enabled) StuntColors.TextSecondary else StuntColors.GridLine,
                            topLeft = inset, size = borderSize, cornerRadius = r, style = Stroke(stroke),
                        )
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val decorated = maxWidth >= 112.dp && LocalDensity.current.fontScale <= 1.3f
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (decorated) {
                    Canvas(Modifier.width(22.dp).height(1.dp)) {
                        val w = (14 + 8 * press.value) * density
                        drawLine(fg, Offset(0f, 0f), Offset(w, 0f), 1.dp.toPx())
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    label,
                    style = ReadoutStyle.copy(fontWeight = FontWeight.Bold),
                    color = fg,
                    modifier = Modifier.weight(1f),
                )
                if (decorated) {
                    Spacer(Modifier.width(6.dp))
                    RingIcon(fg)
                }
            }
        }
    }
}

/** The ⊙ at the right end: a 20dp ring with a centre dot. */
@Composable
private fun RingIcon(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.5.dp.toPx()
        drawCircle(color, radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
        drawCircle(color, radius = 3.dp.toPx())
    }
}
