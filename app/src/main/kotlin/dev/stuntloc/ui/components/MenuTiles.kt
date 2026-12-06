package dev.stuntloc.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.PanelRadius
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.rememberReducedMotion
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** What a menu tile draws above its label. */
enum class TileIcon { Picker, Route, Scenario, Settings }

data class MenuTile(val label: String, val icon: TileIcon, val onClick: () -> Unit)

private val TileFace = Color(0xFFC6C6C3)
private val TileSlab = Color(0xFF56585A)
private val TileInk = Color(0xFF141414)
private val SLAB_OFFSET = 4.dp
private val OUTER_SINK = 6.dp
private val PRESS_SINK = 1.5.dp

/**
 * Home's menu row (DESIGN.md §6.11.2, ref. U/01): light-grey alloy tiles, each with a multi-layered contact shadow
 * and offset backing plate, and the two outer tiles sunk 6dp so the row follows an arc.
 *
 * The slab is drawn outside the tile's bounds (drawBehind is not clipped), so the row reserves its offset below.
 */
@Composable
fun MenuTiles(tiles: List<MenuTile>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val twoColumns = maxWidth < 320.dp || LocalDensity.current.fontScale > 1.3f
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.chunked(if (twoColumns) 2 else 4).forEach { group ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = SLAB_OFFSET + OUTER_SINK),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    group.forEachIndexed { i, tile ->
                        val outer = !twoColumns && (i == 0 || i == group.lastIndex)
                        Tile(tile, Modifier.weight(1f).padding(top = if (outer) OUTER_SINK else 0.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(tile: MenuTile, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()

    Box(
        modifier
            .testTag("tile_${tile.icon.name.lowercase(Locale.ROOT)}")
            .heightIn(min = 72.dp)
            .graphicsLayer {
                if (!reducedMotion && pressed) {
                    translationY = PRESS_SINK.toPx()
                }
            }
            .drawBehind {
                val radius = CornerRadius(PanelRadius.toPx())
                val travel = if (pressed && !reducedMotion) PRESS_SINK.toPx() else 0f
                val offX = SLAB_OFFSET.toPx()
                val offY = (SLAB_OFFSET.toPx() - travel).coerceAtLeast(1.dp.toPx())
                val shadowSpread = if (pressed) 1.dp.toPx() else 2.2.dp.toPx()
                drawRoundRect(
                    color = Color(0x4D050608),
                    topLeft = Offset(offX + shadowSpread, offY + shadowSpread),
                    size = size,
                    cornerRadius = radius,
                )
                drawRoundRect(
                    color = TileSlab,
                    topLeft = Offset(offX, offY),
                    size = size,
                    cornerRadius = radius,
                )
            }
            .clip(PanelShape)
            .drawWithCache {
                val metal = Brush.linearGradient(
                    0f to Color(0xFFF3F4F2),
                    0.22f to Color(0xFFB9BCBE),
                    0.52f to TileFace,
                    0.78f to Color(0xFFDCDDDC),
                    1f to Color(0xFF9EA2A5),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
                val pressedOverlay = Color(0x22141414)
                val edge = 1.dp.toPx()
                val radius = CornerRadius(PanelRadius.toPx())
                val inset = Offset(edge / 2f, edge / 2f)
                val borderSize = Size(size.width - edge, size.height - edge)
                val grooveY = size.height - 4.dp.toPx()
                val grooveInset = 7.dp.toPx()
                val markLen = 3.dp.toPx()
                val markPad = 3.5.dp.toPx()
                val sheenStep = 4.dp.toPx()
                val sheenCount = ((size.height - 8.dp.toPx()) / sheenStep).toInt().coerceAtLeast(0)
                onDrawBehind {
                    drawRect(metal)
                    // Subtle directional brushed grain lines.
                    for (lineIdx in 1..sheenCount) {
                        val y = lineIdx * sheenStep
                        val alpha = if (lineIdx % 2 == 0) 0.08f else 0.04f
                        drawLine(Color.White.copy(alpha = alpha), Offset(0f, y), Offset(size.width, y), 0.75f)
                    }
                    if (pressed) {
                        drawRect(pressedOverlay)
                    }
                    // Top-left 1dp chamfer highlight.
                    drawLine(Color(0xFFFAFAFA), Offset(edge, edge), Offset(size.width - edge, edge), edge)
                    drawLine(Color(0xD8FAFAFA), Offset(edge, edge), Offset(edge, size.height - edge), edge)
                    // Bottom recessed grip groove.
                    drawLine(
                        Color(0xFF6B6F73),
                        Offset(grooveInset, grooveY),
                        Offset(size.width - grooveInset, grooveY),
                        1.4.dp.toPx(),
                        StrokeCap.Round,
                    )
                    drawLine(
                        Color(0x88F6F7F5),
                        Offset(grooveInset, grooveY + 1.2.dp.toPx()),
                        Offset(size.width - grooveInset, grooveY + 1.2.dp.toPx()),
                        0.7.dp.toPx(),
                        StrokeCap.Round,
                    )
                    // Tiny precision corner registration marks.
                    drawLine(Color(0x66404448), Offset(markPad, markPad), Offset(markPad + markLen, markPad), 0.9.dp.toPx())
                    drawLine(Color(0x66404448), Offset(markPad, markPad), Offset(markPad, markPad + markLen), 0.9.dp.toPx())
                    drawLine(
                        Color(0x66404448),
                        Offset(size.width - markPad - markLen, markPad),
                        Offset(size.width - markPad, markPad),
                        0.9.dp.toPx(),
                    )
                    drawCircle(Color(0x7034383C), radius = 1.dp.toPx(), center = Offset(size.width - markPad - 0.5.dp.toPx(), markPad + 2.5.dp.toPx()))
                    drawRoundRect(
                        Color(0xFF84888C),
                        topLeft = inset,
                        size = borderSize,
                        cornerRadius = radius,
                        style = Stroke(edge),
                    )
                }
            }
            .focusOutline(interaction, TileInk, PanelShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = tile.onClick,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(24.dp)) { drawTileIcon(tile.icon) }
            Spacer(Modifier.height(4.dp))
            Text(
                tile.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = TileInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Original precision mechanical glyphs, drawn directly in Canvas without external icon dependencies. */
private fun DrawScope.drawTileIcon(icon: TileIcon) {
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
            drawLine(TileInk, Offset(m, m), Offset(m + arm, m), thin, StrokeCap.Square)
            drawLine(TileInk, Offset(m, m), Offset(m, m + arm), thin, StrokeCap.Square)
            drawLine(TileInk, Offset(far, m), Offset(far - arm, m), thin, StrokeCap.Square)
            drawLine(TileInk, Offset(far, m), Offset(far, m + arm), thin, StrokeCap.Square)
            drawLine(TileInk, Offset(m, far), Offset(m + arm, far), thin, StrokeCap.Square)
            drawLine(TileInk, Offset(m, far), Offset(m, far - arm), thin, StrokeCap.Square)
            drawLine(TileInk, Offset(far, far), Offset(far - arm, far), thin, StrokeCap.Square)
            drawLine(TileInk, Offset(far, far), Offset(far, far - arm), thin, StrokeCap.Square)
            // Dual-ring aiming reticle + cardinal ticks + center dot.
            drawCircle(TileInk, s * 0.28f, c, style = line)
            drawCircle(TileInk, s * 0.14f, c, style = thinStroke)
            drawCircle(TileInk, s * 0.055f, c)
            for ((dx, dy) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)) {
                drawLine(
                    TileInk,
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
                TileInk,
                style = line,
            )
            // Start: solid dot with collar ring.
            drawCircle(TileInk, s * 0.085f, pts.first())
            drawCircle(TileInk, s * 0.13f, pts.first(), style = thinStroke)
            // Intermediate waypoint nodes.
            drawCircle(TileInk, s * 0.07f, pts[1])
            drawCircle(TileInk, s * 0.07f, pts[2])
            // End: double concentric target marker.
            drawCircle(TileInk, s * 0.14f, pts.last(), style = thinStroke)
            drawCircle(TileInk, s * 0.06f, pts.last(), style = thinStroke)
        }
        TileIcon.Scenario -> {
            // Concentric geofence range rings + directional scan ticks + center marker.
            drawCircle(TileInk, s * 0.43f, c, style = thinStroke)
            drawCircle(TileInk, s * 0.25f, c, style = line)
            drawCircle(TileInk, s * 0.07f, c)
            for (deg in listOf(-45.0, 45.0, 135.0, 225.0)) {
                val rad = Math.toRadians(deg)
                val dir = Offset(cos(rad).toFloat(), sin(rad).toFloat())
                drawLine(TileInk, c + dir * (s * 0.34f), c + dir * (s * 0.47f), thin, StrokeCap.Round)
            }
            // Directional scan ray.
            val scanRad = Math.toRadians(-35.0)
            val scanDir = Offset(cos(scanRad).toFloat(), sin(scanRad).toFloat())
            drawLine(TileInk, c + scanDir * (s * 0.09f), c + scanDir * (s * 0.41f), thin, StrokeCap.Round)
        }
        TileIcon.Settings -> {
            // Three calibrated slider tracks with terminal notches and solid knobs.
            for ((i, knob) in listOf(0.32f, 0.70f, 0.48f).withIndex()) {
                val y = s * (0.22f + 0.28f * i)
                val startX = s * 0.10f
                val endX = s * 0.90f
                drawLine(TileInk, Offset(startX, y), Offset(endX, y), thin, StrokeCap.Round)
                drawLine(TileInk, Offset(startX, y - s * 0.055f), Offset(startX, y + s * 0.055f), thin, StrokeCap.Round)
                drawLine(TileInk, Offset(endX, y - s * 0.055f), Offset(endX, y + s * 0.055f), thin, StrokeCap.Round)
                val kx = s * knob
                drawCircle(TileInk, s * 0.105f, Offset(kx, y))
                drawCircle(TileFace, s * 0.038f, Offset(kx, y))
            }
        }
    }
}
