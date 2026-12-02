package dev.stuntloc.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.DividerTickLength
import dev.stuntloc.ui.theme.StuntColors

/**
 * A divider with a short tick turning down at each end, like a dimension line on a drawing. The ticks are what
 * make it read as instrumentation rather than as a generic separator.
 */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(DividerTickLength + 2.dp),
    ) {
        val tick = DividerTickLength.toPx()
        val y = 0f

        drawLine(
            color = StuntColors.GridLine,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f,
        )
        drawLine(
            color = StuntColors.GridLine,
            start = Offset(0f, y),
            end = Offset(0f, y + tick),
            strokeWidth = 1f,
        )
        drawLine(
            color = StuntColors.GridLine,
            start = Offset(size.width, y),
            end = Offset(size.width, y + tick),
            strokeWidth = 1f,
        )
    }
}
