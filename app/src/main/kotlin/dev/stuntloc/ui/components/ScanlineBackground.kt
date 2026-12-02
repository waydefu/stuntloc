package dev.stuntloc.ui.components

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.StuntColors

/**
 * The faint grid, and the scanline that travels down it while pushing.
 *
 * The grid [Path] is built inside [drawWithCache]'s build block so it is allocated once per size instead of every
 * frame. The animated value is read in `onDrawBehind` and nowhere else — reading it in the build block would
 * invalidate the cache every frame and make the cache pointless (DESIGN.md §6.8, rule 2).
 *
 * @param scanline vertical position 0f..1f, or null when nothing should be moving.
 */
fun Modifier.scanlineBackground(scanline: State<Float>?): Modifier = this.drawWithCache {
    val cellPx = GRID_CELL.toPx()
    val grid = Path().apply {
        var x = 0f
        while (x <= size.width) {
            moveTo(x, 0f)
            lineTo(x, size.height)
            x += cellPx
        }
        var y = 0f
        while (y <= size.height) {
            moveTo(0f, y)
            lineTo(size.width, y)
            y += cellPx
        }
    }
    val hairline = Stroke(width = 1f)
    val bandHeight = size.height * BAND_FRACTION

    onDrawBehind {
        drawPath(grid, StuntColors.GridLine, style = hairline)

        val position = scanline?.value ?: return@onDrawBehind
        val centreY = size.height * position
        // A soft band rather than a hard line: a 1px line at 60fps reads as flicker on an OLED panel.
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, StuntColors.GridLine, Color.Transparent),
                startY = centreY - bandHeight / 2,
                endY = centreY + bandHeight / 2,
            ),
            topLeft = Offset(0f, centreY - bandHeight / 2),
            size = Size(size.width, bandHeight),
        )
    }
}

private val GRID_CELL = 28.dp
private const val BAND_FRACTION = 0.18f
