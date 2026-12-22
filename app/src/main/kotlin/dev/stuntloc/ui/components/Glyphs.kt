package dev.stuntloc.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.StuntColors

/** The marks on Home's two small keys, drawn here so no icon library is needed. */
enum class Glyph { Settings, Locate }

/** A 48dp key with only a [glyph] on it; [label] is what a screen reader says. [framed] when it stands on the map by itself. */
@Composable
fun GlyphKey(glyph: Glyph, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, framed: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val fill = StuntColors.Surface.copy(alpha = 0.92f)
    Box(
        modifier
            .size(48.dp)
            .then(if (framed) Modifier.clip(PillShape).background(fill).border(1.dp, StuntColors.ControlLine, PillShape) else Modifier)
            .focusOutline(interaction, StuntColors.Brand, PillShape)
            .semantics { contentDescription = label }
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) { drawGlyph(glyph, StuntColors.Brand, fill) }
    }
}

private fun DrawScope.drawGlyph(glyph: Glyph, ink: Color, hole: Color) {
    val w = 1.7.dp.toPx()
    val thin = 1.15.dp.toPx()
    val s = size.minDimension
    val c = center
    when (glyph) {
        Glyph.Settings -> {
            // Three calibrated slider tracks with terminal notches and solid knobs.
            for ((i, knob) in listOf(0.32f, 0.70f, 0.48f).withIndex()) {
                val y = s * (0.22f + 0.28f * i)
                val startX = s * 0.10f
                val endX = s * 0.90f
                drawLine(ink, Offset(startX, y), Offset(endX, y), thin, StrokeCap.Round)
                drawLine(ink, Offset(startX, y - s * 0.055f), Offset(startX, y + s * 0.055f), thin, StrokeCap.Round)
                drawLine(ink, Offset(endX, y - s * 0.055f), Offset(endX, y + s * 0.055f), thin, StrokeCap.Round)
                val kx = s * knob
                drawCircle(ink, s * 0.105f, Offset(kx, y))
                drawCircle(hole, s * 0.038f, Offset(kx, y))
            }
        }
        Glyph.Locate -> {
            drawCircle(ink, s * 0.24f, c, style = Stroke(w))
            for ((dx, dy) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)) {
                drawLine(
                    ink,
                    Offset(c.x + dx * s * 0.24f, c.y + dy * s * 0.24f),
                    Offset(c.x + dx * s * 0.44f, c.y + dy * s * 0.44f),
                    w,
                    StrokeCap.Round,
                )
            }
        }
    }
}
