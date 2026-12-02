package dev.stuntloc.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.RunningMotion
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.StuntStatus
import dev.stuntloc.ui.theme.statusColor

/**
 * The card the home screen is built around: a chamfered frame (DESIGN.md §6.9) whose border carries a sweep of
 * light while the pusher runs.
 *
 * The sweep clips to the border ring and rotates an oversized rectangle filled with a sweep gradient — rotating
 * the path itself would tilt the frame. Ring, gradient and accent bar are built once per size in drawWithCache;
 * the angle is read only in onDrawBehind (§6.8).
 *
 * @param motion null when stopped: the border freezes and greys out. Movement on screen means it is running.
 */
@Composable
fun StatusCard(
    status: StuntStatus,
    motion: RunningMotion?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val lamp = statusColor(status)

    Column(
        modifier
            .drawWithCache {
                val cutPx = PANEL_CUT.toPx()
                val strokePx = 1.5.dp.toPx()
                val outer = chamferPath(size, cutPx)
                val inner = chamferPath(size, cutPx, inset = strokePx)
                val ring = Path().apply { op(outer, inner, PathOperation.Difference) }

                // center stated explicitly: unspecified, the gradient centres on the draw area, which after the
                // clip is not the card's visual centre.
                val sweep = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent, Color.Transparent,
                        lamp.copy(alpha = 0.15f), lamp, lamp.copy(alpha = 0.15f),
                        Color.Transparent, Color.Transparent,
                    ),
                    center = size.center,
                )
                val overscan = maxOf(size.width, size.height) * 1.5f
                val overTopLeft = Offset(size.center.x - overscan / 2, size.center.y - overscan / 2)
                val overSize = Size(overscan, overscan)
                val barTop = cutPx + 4.dp.toPx()

                onDrawBehind {
                    drawPath(outer, StuntColors.Surface)
                    drawPath(ring, StuntColors.GridLine)
                    if (motion != null) {
                        clipPath(ring) {
                            rotate(motion.sweep.value) {
                                drawRect(brush = sweep, topLeft = overTopLeft, size = overSize)
                            }
                        }
                    }
                    drawRect(
                        StuntColors.Brand,
                        topLeft = Offset(0f, barTop),
                        size = Size(3.dp.toPx(), 28.dp.toPx()),
                    )
                }
            }
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 16.dp),
        content = content,
    )
}
