package dev.stuntloc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.LocalPanelInk
import dev.stuntloc.ui.theme.PanelRadius
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * The panel (DESIGN.md §6.11.2, ref. 05): a dark title bar — lemon section bar, decoding Latin code, Chinese title,
 * index tag — over a body in the chosen panel look ([LocalPanelInk]: light document panel, or all-dark). The body
 * provides that look as [LocalInk], so text and controls inside pick the right colours. Lemon stays on the title
 * bar, where it is on dark.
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
    content: @Composable ColumnScope.() -> Unit,
) {
    val ink = LocalPanelInk.current
    val highlight = if (ink.light) Color(0x55FFFFFF) else Color(0x22FFFFFF)
    Column(
        modifier
            .reveal(order)
            .clip(PanelShape)
            .background(ink.fill)
            .drawWithContent {
                drawContent()
                val edge = 1.dp.toPx()
                drawLine(highlight, Offset(edge, edge * 0.5f), Offset(size.width - edge, edge * 0.5f), edge)
                drawLine(highlight, Offset(edge * 0.5f, edge), Offset(edge * 0.5f, size.height - edge), edge)
            }
            .border(1.dp, ink.line, PanelShape),
    ) {
        PanelTitleBar(index, code, title, order)
        CompositionLocalProvider(LocalInk provides ink) {
            Column(Modifier.padding(16.dp), content = content)
        }
    }
}

/** The panel's dark title bar: lemon section bar, decoding code over the Chinese title, index tag on the right. */
@Composable
fun PanelTitleBar(index: String, code: String, title: String?, order: Int = 0) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(StuntColors.Surface)
            .drawWithContent {
                drawContent()
                val edge = 1.dp.toPx()
                drawLine(Color(0x1EFFFFFF), Offset(0f, edge * 0.5f), Offset(size.width, edge * 0.5f), edge)
                drawLine(StuntColors.GridLine, Offset(0f, size.height - edge * 0.5f), Offset(size.width, size.height - edge * 0.5f), edge)
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionBar()
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            ScrambleText(code, style = UnitStyle, color = StuntColors.TextSecondary, delayMs = order * REVEAL_STAGGER_MS)
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = StuntColors.TextPrimary,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(index, style = UnitStyle.copy(fontWeight = FontWeight.Bold), color = StuntColors.Brand)
    }
}

/** Lemon 3×16dp bar that opens a section heading (§6.11.1 line widths). Only ever on dark. */
@Composable
fun SectionBar() {
    Spacer(Modifier.size(3.dp, 16.dp).background(StuntColors.Brand))
}

/** A section heading on the page background: lemon bar and the name. Settings uses these instead of panels. */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SectionBar()
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = StuntColors.TextPrimary)
    }
}

/** Text field colours for the current [LocalInk]. Lemon focus is invisible on a light panel, so it focuses in ink. */
@Composable
fun inkFieldColors() = LocalInk.current.let { ink ->
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = ink.text,
        unfocusedTextColor = ink.text,
        cursorColor = ink.text,
        focusedBorderColor = if (ink.light) ink.text else StuntColors.Brand,
        unfocusedBorderColor = ink.text2,
        focusedLabelColor = if (ink.light) ink.text else StuntColors.Brand,
        unfocusedLabelColor = ink.text2,
        focusedPlaceholderColor = ink.text2,
        unfocusedPlaceholderColor = ink.text2,
        errorTextColor = ink.text,
    )
}

/** Switch colours for the current [LocalInk]: lemon track when on (a block, not text), ink when off. */
@Composable
fun inkSwitchColors() = LocalInk.current.let { ink ->
    SwitchDefaults.colors(
        checkedTrackColor = StuntColors.Brand,
        checkedThumbColor = StuntColors.OnBrand,
        checkedBorderColor = if (ink.light) ink.text else StuntColors.Brand,
        uncheckedTrackColor = ink.fill,
        uncheckedThumbColor = ink.text2,
        uncheckedBorderColor = ink.text2,
    )
}

/** Rounded fill + 1dp border, cached per size. Frames the picker map. */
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
