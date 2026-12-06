package dev.stuntloc.ui.components

import android.graphics.BlurMaskFilter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.GlowLevel
import dev.stuntloc.ui.theme.LocalGlowLevel
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.StuntColors

/**
 * v4 neon chrome (DESIGN.md §6.12): a 1.5dp line in [color] along [shape] with a soft glow, drawn over the content.
 * Put it *before* any `clip` in the chain so the glow is not clipped away.
 *
 * The glow is a BlurMaskFilter stroke (hardware-accelerated since API 28), built once per size in drawWithCache;
 * [GlowLevel.Low] leaves only the bare line, for bright sun. Never use it on something that animates every frame.
 */
@Composable
fun Modifier.neonOutline(color: Color = StuntColors.Brand, shape: Shape = PanelShape, width: Dp = 1.5.dp): Modifier {
    val glow = LocalGlowLevel.current == GlowLevel.Standard
    return drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val stroke = Stroke(width.toPx())
        val halo = if (glow) glowPaint(color, strokeWidth = width.toPx() * 2f, radius = GLOW_RADIUS.toPx(), fill = false) else null
        val nativePath = path.asAndroidPath()
        onDrawWithContent {
            drawContent()
            if (halo != null) drawIntoCanvas { it.nativeCanvas.drawPath(nativePath, halo) }
            drawPath(path, color, style = stroke)
        }
    }
}

/** A lit key: [shape] filled with [color], glowing, behind the content. */
@Composable
fun Modifier.neonFill(color: Color = StuntColors.Brand, shape: Shape = PanelShape): Modifier {
    val glow = LocalGlowLevel.current == GlowLevel.Standard
    return drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val halo = if (glow) glowPaint(color, strokeWidth = 0f, radius = GLOW_RADIUS.toPx(), fill = true) else null
        val nativePath = path.asAndroidPath()
        onDrawBehind {
            if (halo != null) drawIntoCanvas { it.nativeCanvas.drawPath(nativePath, halo) }
            drawPath(path, color)
        }
    }
}

/** The 45° lattice behind everything, at 9%: one path per size. */
fun Modifier.neonLattice(color: Color = StuntColors.Brand, step: Dp = 28.dp): Modifier = drawWithCache {
    val s = step.toPx().coerceAtLeast(1f)
    val w = size.width
    val h = size.height
    val path = Path()
    var c = -h
    while (c < w + h) {
        path.moveTo(c, 0f)
        path.lineTo(c + h, h)
        path.moveTo(c + h, 0f)
        path.lineTo(c, h)
        c += s
    }
    val stroke = Stroke(1.dp.toPx())
    val tint = color.copy(alpha = LATTICE_ALPHA)
    onDrawBehind { drawPath(path, tint, style = stroke) }
}

private fun glowPaint(color: Color, strokeWidth: Float, radius: Float, fill: Boolean) =
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = if (fill) android.graphics.Paint.Style.FILL else android.graphics.Paint.Style.STROKE
        this.strokeWidth = strokeWidth
        this.color = color.copy(alpha = GLOW_ALPHA).toArgb()
        maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
    }

private val GLOW_RADIUS = 6.dp
private const val GLOW_ALPHA = 0.55f
private const val LATTICE_ALPHA = 0.09f
