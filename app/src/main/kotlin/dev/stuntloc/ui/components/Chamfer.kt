package dev.stuntloc.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.min

/**
 * The v2 signature shape: top-left and bottom-right corners cut at 45°, the other two square.
 * The asymmetry is what makes it read as this design language rather than a generic card (DESIGN.md §6.9).
 */
class ChamferShape(private val cut: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(chamferPath(size, with(density) { cut.toPx() }))
}

/**
 * The chamfer outline as a [Path], inset by [inset] on every side — so a border of width w can be stroked on
 * `chamferPath(size, cut, w / 2)` and stay inside the bounds.
 */
fun chamferPath(size: Size, cutPx: Float, inset: Float = 0f): Path {
    val c = cutPx.coerceAtMost(min(size.width, size.height) / 2)
    val l = inset
    val t = inset
    val r = size.width - inset
    val b = size.height - inset
    return Path().apply {
        moveTo(l + c, t)
        lineTo(r, t)
        lineTo(r, b - c)
        lineTo(r - c, b)
        lineTo(l, b)
        lineTo(l, t + c)
        close()
    }
}
