package dev.stuntloc.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * Diagonal hazard stripes, used sparingly: the warning headline band, nothing else. Built once per size.
 */
fun Modifier.hazardStripes(stripe: Color = StuntColors.Brand, gap: Color = StuntColors.OnBrand): Modifier =
    this.clipToBounds().drawWithCache {
        val w = 10.dp.toPx()
        val stripes = Path().apply {
            var x = -size.height
            while (x < size.width) {
                moveTo(x, size.height)
                lineTo(x + size.height, 0f)
                lineTo(x + size.height + w, 0f)
                lineTo(x + w, size.height)
                close()
                x += w * 2
            }
        }
        onDrawBehind {
            drawRect(gap)
            drawPath(stripes, stripe)
        }
    }

/**
 * Eight segments lighting up in turn — the loading indicator. It exists only while something is loading, so its
 * infinite transition leaves composition with it (§6.7: motion is instrumentation). The step is read in the draw
 * lambda.
 */
@Composable
fun SegmentedLoader(label: String, modifier: Modifier = Modifier) {
    val step = rememberInfiniteTransition(label = "loader").animateFloat(
        initialValue = 0f,
        targetValue = SEGMENTS.toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "step",
    )
    Column(modifier) {
        ScrambleText(label, style = UnitStyle, color = StuntColors.Brand)
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            val gapPx = 3.dp.toPx()
            val segW = (size.width - gapPx * (SEGMENTS - 1)) / SEGMENTS
            val lit = step.value.toInt()
            for (i in 0 until SEGMENTS) {
                drawRect(
                    color = if (i <= lit) StuntColors.Brand else StuntColors.GridLine,
                    topLeft = Offset(i * (segW + gapPx), 0f),
                    size = Size(segW, size.height),
                )
            }
        }
    }
}

private const val SEGMENTS = 8
