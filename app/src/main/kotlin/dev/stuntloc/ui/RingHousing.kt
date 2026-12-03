package dev.stuntloc.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** Static, original metal casing. All lighting is decorative, never an operating-status signal.
 * Strokes remain outside the map aperture; clock cells and status indicators are drawn separately.
 */
@Composable
internal fun RingHousing(modifier: Modifier = Modifier) {
    Spacer(modifier.drawWithCache {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        val metal = Brush.linearGradient(
            0f to Color(0xFFBEC2C5), 0.18f to Color(0xFF51565A),
            0.38f to Color(0xFF292D30), 0.59f to Color(0xFF777B7E),
            0.78f to Color(0xFF25282A), 1f to Color(0xFF0D0E10),
            start = Offset.Zero, end = Offset(size.width, size.height),
        )
        val shoulders = List(12) { i ->
            val angle = Math.toRadians(i * 30.0 - 90.0)
            c + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (r - 4.dp.toPx())
        }
        val rim = 1.dp.toPx()
        val inset = 12.dp.toPx()
        val outer = r - 7.dp.toPx()
        val inner = r - 24.dp.toPx()
        onDrawBehind {
            if (inner > 0f) {
                drawCircle(Color(0xFF090A0B), radius = outer, style = Stroke(13.dp.toPx()))
                drawCircle(metal, radius = outer, style = Stroke(10.dp.toPx()))
                drawCircle(Color(0xFF101113), radius = r - inset, style = Stroke(4.dp.toPx()))
                drawCircle(Color(0xFF676B70), radius = r - 14.dp.toPx(), style = Stroke(rim))
                drawCircle(Color(0xFF090A0B), radius = inner + 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                drawCircle(Color(0xFF8C9296), radius = inner + 3.dp.toPx(), style = Stroke(rim))
                for (point in shoulders) {
                    drawCircle(Color(0xFF101214), radius = 1.6.dp.toPx(), center = point)
                    drawCircle(Color(0xFF999EA2), radius = 0.8.dp.toPx(), center = point, style = Stroke(rim / 2f))
                }
                val arcR = r - 8.dp.toPx()
                val arcTop = Offset(c.x - arcR, c.y - arcR)
                val arcSize = Size(arcR * 2f, arcR * 2f)
                drawArc(Color(0xFFE0E4E6), 204f, 31f, false, topLeft = arcTop, size = arcSize, style = Stroke(rim))
                drawArc(Color(0xFF7F8588), 251f, 36f, false, topLeft = arcTop, size = arcSize, style = Stroke(rim))
                // Reflected amber edge: constant material highlight, independent of service state.
                drawArc(Color(0x44D8A444), 48f, 38f, false, topLeft = arcTop, size = arcSize, style = Stroke(3.dp.toPx()))
                drawArc(Color(0xFFC99A43), 48f, 38f, false, topLeft = arcTop, size = arcSize, style = Stroke(rim))
            }
        }
    })
}
