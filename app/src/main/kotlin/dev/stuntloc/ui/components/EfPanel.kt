package dev.stuntloc.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.Ink
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.LocalPanelInk
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * The panel (DESIGN.md §6.12): a chamfered dark body with a neon outline, under a title bar — amber section bar,
 * decoding Latin code, Chinese title, index tag. The body provides its ink as [LocalInk], so text and controls
 * inside pick the right colours.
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
    Column(
        modifier
            .reveal(order)
            .neonOutline()
            .clipDrawing(PanelShape)
            .background(ink.fill),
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

/** Amber 3×16dp bar that opens a section heading (§6.11.1 line widths). Only ever on dark. */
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

/**
 * Switch colours for the current [LocalInk]: lemon track when on (a block, not text); off is the panel's own fill
 * with a neutral grey thumb and outline, so it reads as unlit rather than as a dimmer "on" (issue #64).
 */
@Composable
fun inkSwitchColors() = LocalInk.current.let { ink ->
    SwitchDefaults.colors(
        checkedTrackColor = StuntColors.Brand,
        checkedThumbColor = StuntColors.OnBrand,
        checkedBorderColor = if (ink.light) ink.text else StuntColors.Brand,
        uncheckedTrackColor = switchOffColours(ink).track,
        uncheckedThumbColor = switchOffColours(ink).thumb,
        uncheckedBorderColor = switchOffColours(ink).border,
    )
}

/** An off switch's parts on [ink], apart from [inkSwitchColors] so the contrast test checks what is drawn (PR #65 review). */
internal data class SwitchOffColours(val thumb: Color, val border: Color, val track: Color)

internal fun switchOffColours(ink: Ink) = SwitchOffColours(StuntColors.SwitchOff, StuntColors.SwitchOff, ink.fill)

/**
 * Clips drawing to [shape] without clipping touch. Modifier.clip also hit-tests against the shape, and for a
 * path outline (CutCornerShape) that test fails far down a tall node: in a panel grown by an expanded license
 * text, a button a few thousand px down got no click (OnboardingAndAboutTest, device). The chamfer only
 * trims the corners, so the panel's rectangle is the right touch area.
 */
fun Modifier.clipDrawing(shape: Shape): Modifier =
    this.drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        onDrawWithContent { clipPath(path) { this@onDrawWithContent.drawContent() } }
    }

/** Chamfered fill + 1dp border, cached per size. Frames the picker map. */
fun Modifier.panelChrome(fill: Color = StuntColors.Surface, border: Color = StuntColors.GridLine): Modifier =
    this.drawWithCache {
        val outline = PanelShape.createOutline(size, layoutDirection, this)
        val stroke = Stroke(1.dp.toPx())
        onDrawBehind {
            drawOutline(outline, fill)
            drawOutline(outline, border, style = stroke)
        }
    }
