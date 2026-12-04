package dev.stuntloc.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.ui.theme.PanelRadius
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.StuntColors
import java.util.Locale

/** What a menu tile draws above its label. */
enum class TileIcon { Picker, Route, Scenario, Settings }

data class MenuTile(val label: String, val icon: TileIcon, val onClick: () -> Unit)

private val TileFace = Color(0xFFC6C6C3)
private val TileSlab = Color(0xFF6B6B69)
private val TileInk = Color(0xFF141414)
private val SLAB_OFFSET = 4.dp
private val OUTER_SINK = 6.dp

/**
 * Home's menu row (DESIGN.md §6.11.2, ref. U/01): light-grey tiles, each with an offset darker plate behind it,
 * and the two outer tiles sunk 6dp so the row follows an arc. Flat, no perspective — Endfield's right column does
 * the same, and perspective would shrink an 89dp tile's label.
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
    Box(
        modifier
            .testTag("tile_${tile.icon.name.lowercase(Locale.ROOT)}")
            .heightIn(min = 72.dp)
            .drawBehind {
                val off = SLAB_OFFSET.toPx()
                drawRoundRect(TileSlab, topLeft = Offset(off, off), size = size, cornerRadius = CornerRadius(PanelRadius.toPx()))
            }
            .clip(PanelShape)
            .drawWithCache {
                val metal = Brush.linearGradient(
                    0f to Color(0xFFF0F1EF),
                    0.24f to Color(0xFFB6B8BA),
                    0.54f to TileFace,
                    0.76f to Color(0xFFD9DBDB),
                    1f to Color(0xFFA1A4A6),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
                val edge = 1.dp.toPx()
                val seam = 3.dp.toPx()
                onDrawBehind {
                    drawRect(metal)
                    drawLine(Color(0xFFFAFAFA), Offset(edge, edge), Offset(size.width - edge, edge), edge)
                    drawLine(Color(0xFF73777A), Offset(edge, size.height - seam), Offset(size.width - edge, size.height - seam), edge)
                    drawRoundRect(Color(0xFF929598), cornerRadius = CornerRadius(PanelRadius.toPx()), style = Stroke(edge))
                }
            }
            .clickable(role = Role.Button, onClick = tile.onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(24.dp)) { drawTileIcon(tile.icon) }
            Spacer(Modifier.height(4.dp))
            Text(
                tile.label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = TileInk,
            )
        }
    }
}

/** Simple stroked glyphs, so no icon library is pulled in for four symbols. */
private fun DrawScope.drawTileIcon(icon: TileIcon) {
    val w = 2.dp.toPx()
    val s = size.minDimension
    val c = center
    val line = Stroke(w, cap = StrokeCap.Round)
    when (icon) {
        TileIcon.Picker -> {
            drawCircle(TileInk, s * 0.28f, c, style = line)
            drawCircle(TileInk, s * 0.07f, c)
            for ((dx, dy) in listOf(0f to -1f, 0f to 1f, -1f to 0f, 1f to 0f)) {
                drawLine(TileInk, Offset(c.x + dx * s * 0.36f, c.y + dy * s * 0.36f), Offset(c.x + dx * s * 0.5f, c.y + dy * s * 0.5f), w, StrokeCap.Round)
            }
        }
        TileIcon.Route -> {
            val pts = listOf(Offset(s * 0.1f, s * 0.8f), Offset(s * 0.38f, s * 0.35f), Offset(s * 0.62f, s * 0.62f), Offset(s * 0.9f, s * 0.18f))
            drawPath(Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }, TileInk, style = line)
            pts.forEach { drawCircle(TileInk, s * 0.08f, it) }
        }
        TileIcon.Scenario -> {
            drawCircle(TileInk, s * 0.45f, c, style = Stroke(w * 0.75f))
            drawCircle(TileInk, s * 0.25f, c, style = line)
            drawCircle(TileInk, s * 0.08f, c)
        }
        TileIcon.Settings -> {
            for ((i, knob) in listOf(0.3f, 0.7f, 0.45f).withIndex()) {
                val y = s * (0.22f + 0.28f * i)
                drawLine(TileInk, Offset(s * 0.08f, y), Offset(s * 0.92f, y), w, StrokeCap.Round)
                drawCircle(TileInk, s * 0.1f, Offset(s * knob, y))
            }
        }
    }
}
