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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.PanelRadius
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * The panel (DESIGN.md §6.11.2): index tag in lemon, decoding Latin code, Chinese title, hairline, content — on a
 * 3dp rounded dark surface with a 1dp border. The v2 chamfer, left accent bar and corner ticks are gone: Endfield
 * uses small rounded corners, and keeps the lemon bar for section headings only.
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
            .panelChrome()
            .padding(16.dp),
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

/** Rounded fill + 1dp border, cached per size. Also frames the picker map. */
fun Modifier.panelChrome(fill: Color = StuntColors.Surface, border: Color = StuntColors.GridLine): Modifier =
    this.drawWithCache {
        val stroke = 1.dp.toPx()
        val r = CornerRadius(PanelRadius.toPx())
        val inset = Offset(stroke / 2, stroke / 2)
        val borderSize = Size(size.width - stroke, size.height - stroke)
        onDrawBehind {
            drawRoundRect(fill, cornerRadius = r)
            drawRoundRect(border, topLeft = inset, size = borderSize, cornerRadius = r, style = Stroke(stroke))
        }
    }
