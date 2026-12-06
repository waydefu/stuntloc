package dev.stuntloc.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.StuntColors
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** What a menu key draws above its label. */
enum class TileIcon { Picker, Route, Scenario, Settings }

data class MenuTile(val label: String, val icon: TileIcon, val onClick: () -> Unit)

private val KeyFill = StuntColors.Surface.copy(alpha = 0.92f)

/**
 * One key of Home's thumb arc (DESIGN.md §6.12): a chamfered dark key with an amber neon edge, its glyph and label.
 * Tagged `tile_<icon>` for tests.
 */
@Composable
fun ArcKey(tile: MenuTile, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Column(
        modifier
            .testTag("tile_${tile.icon.name.lowercase(Locale.ROOT)}")
            .neonOutline(StuntColors.Brand, PillShape)
            .clip(PillShape)
            .background(KeyFill)
            .drawWithContent {
                drawContent()
                if (pressed) drawRect(StuntColors.Brand.copy(alpha = 0.18f))
            }
            .focusOutline(interaction, StuntColors.Brand, PillShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = tile.onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(22.dp)) { drawTileIcon(tile.icon, StuntColors.Brand, KeyFill) }
        Spacer(Modifier.height(3.dp))
        Text(
            tile.label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = StuntColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Original precision mechanical glyphs, drawn directly in Canvas without external icon dependencies. */
private fun DrawScope.drawTileIcon(icon: TileIcon, ink: Color, hole: Color) {
    val w = 1.7.dp.toPx()
    val thin = 1.15.dp.toPx()
    val s = size.minDimension
    val c = center
    val line = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thinStroke = Stroke(thin, cap = StrokeCap.Round)
    when (icon) {
        TileIcon.Picker -> {
            // Four outer corner registration brackets.
            val m = s * 0.08f
            val far = s - m
            val arm = s * 0.2f
            drawLine(ink, Offset(m, m), Offset(m + arm, m), thin, StrokeCap.Square)
            drawLine(ink, Offset(m, m), Offset(m, m + arm), thin, StrokeCap.Square)
            drawLine(ink, Offset(far, m), Offset(far - arm, m), thin, StrokeCap.Square)
            drawLine(ink, Offset(far, m), Offset(far, m + arm), thin, StrokeCap.Square)
            drawLine(ink, Offset(m, far), Offset(m + arm, far), thin, StrokeCap.Square)
            drawLine(ink, Offset(m, far), Offset(m, far - arm), thin, StrokeCap.Square)
            drawLine(ink, Offset(far, far), Offset(far - arm, far), thin, StrokeCap.Square)
            drawLine(ink, Offset(far, far), Offset(far, far - arm), thin, StrokeCap.Square)
            // Dual-ring aiming reticle + cardinal ticks + center dot.
            drawCircle(ink, s * 0.28f, c, style = line)
            drawCircle(ink, s * 0.14f, c, style = thinStroke)
            drawCircle(ink, s * 0.055f, c)
            for ((dx, dy) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)) {
                drawLine(
                    ink,
                    Offset(c.x + dx * s * 0.22f, c.y + dy * s * 0.22f),
                    Offset(c.x + dx * s * 0.42f, c.y + dy * s * 0.42f),
                    w * 0.85f,
                    StrokeCap.Round,
                )
            }
        }
        TileIcon.Route -> {
            val pts = listOf(
                Offset(s * 0.14f, s * 0.78f),
                Offset(s * 0.38f, s * 0.34f),
                Offset(s * 0.62f, s * 0.64f),
                Offset(s * 0.84f, s * 0.22f),
            )
            drawPath(
                Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                },
                ink,
                style = line,
            )
            // Start: solid dot with collar ring.
            drawCircle(ink, s * 0.085f, pts.first())
            drawCircle(ink, s * 0.13f, pts.first(), style = thinStroke)
            // Intermediate waypoint nodes.
            drawCircle(ink, s * 0.07f, pts[1])
            drawCircle(ink, s * 0.07f, pts[2])
            // End: double concentric target marker.
            drawCircle(ink, s * 0.14f, pts.last(), style = thinStroke)
            drawCircle(ink, s * 0.06f, pts.last(), style = thinStroke)
        }
        TileIcon.Scenario -> {
            // Concentric geofence range rings + directional scan ticks + center marker.
            drawCircle(ink, s * 0.43f, c, style = thinStroke)
            drawCircle(ink, s * 0.25f, c, style = line)
            drawCircle(ink, s * 0.07f, c)
            for (deg in listOf(-45.0, 45.0, 135.0, 225.0)) {
                val rad = Math.toRadians(deg)
                val dir = Offset(cos(rad).toFloat(), sin(rad).toFloat())
                drawLine(ink, c + dir * (s * 0.34f), c + dir * (s * 0.47f), thin, StrokeCap.Round)
            }
            // Directional scan ray.
            val scanRad = Math.toRadians(-35.0)
            val scanDir = Offset(cos(scanRad).toFloat(), sin(scanRad).toFloat())
            drawLine(ink, c + scanDir * (s * 0.09f), c + scanDir * (s * 0.41f), thin, StrokeCap.Round)
        }
        TileIcon.Settings -> {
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
    }
}
