package dev.stuntloc.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/** Cut size of panel corners. */
val PANEL_CUT: Dp = 10.dp

/**
 * The v2 panel (DESIGN.md §6.9):
 *
 * ```
 *  ▌01  STATUS // MOCK FEED       index in yellow + decoding Latin code
 *  ▌    推送狀態                   Chinese title
 *  ─────────────────────────╮     hairline
 *     content                │
 *                            ╲    bottom-right cut
 * ```
 *
 * Chamfered fill and border, a short yellow bar on the left edge, plus-shaped ticks at the two square corners.
 * Everything static is built once per size in drawWithCache; the panel reveals itself with [reveal].
 *
 * @param order reveal stagger position on its screen.
 */
@Composable
fun EfPanel(
    index: String,
    code: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    order: Int = 0,
    accent: Color = StuntColors.Brand,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .reveal(order)
            .panelChrome(accent)
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(index, style = UnitStyle.copy(fontWeight = FontWeight.Bold), color = accent)
            Spacer(Modifier.width(10.dp))
            ScrambleText(
                code,
                style = UnitStyle,
                color = StuntColors.TextSecondary,
                delayMs = order * REVEAL_STAGGER_MS,
            )
        }
        if (title != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = StuntColors.TextPrimary,
            )
        }
        Spacer(Modifier.height(10.dp))
        Hairline()
        Spacer(Modifier.height(12.dp))
        content()
    }
}

/** Chamfered fill + border + left accent bar + corner ticks, all cached per size. */
fun Modifier.panelChrome(accent: Color, cut: Dp = PANEL_CUT): Modifier = this.drawWithCache {
    val cutPx = cut.toPx()
    val stroke = 1.dp.toPx()
    val fill = chamferPath(size, cutPx)
    val border = chamferPath(size, cutPx, inset = stroke / 2)
    val barHeight = 28.dp.toPx()
    val barTop = cutPx + 4.dp.toPx()
    val tick = 5.dp.toPx()
    onDrawBehind {
        drawPath(fill, StuntColors.Surface)
        drawPath(border, StuntColors.GridLine, style = Stroke(stroke))
        drawRect(accent, topLeft = Offset(0f, barTop), size = Size(3.dp.toPx(), barHeight))
        // Plus ticks at the two square corners (top-right, bottom-left).
        plus(Offset(size.width - 8.dp.toPx(), 8.dp.toPx()), tick)
        plus(Offset(8.dp.toPx(), size.height - 8.dp.toPx()), tick)
    }
}

private fun DrawScope.plus(c: Offset, half: Float) {
    val w = 1.dp.toPx()
    drawLine(StuntColors.TextSecondary, Offset(c.x - half, c.y), Offset(c.x + half, c.y), w)
    drawLine(StuntColors.TextSecondary, Offset(c.x, c.y - half), Offset(c.x, c.y + half), w)
}
