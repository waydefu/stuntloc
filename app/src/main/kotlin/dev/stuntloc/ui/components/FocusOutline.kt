package dev.stuntloc.ui.components

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Keyboard, D-pad and Switch Access focus for controls that draw their own press state with `indication = null`
 * (which also drops the default focus highlight). Draws a 2dp outline inside [shape] over the content while
 * [interaction] is focused; focus is read at draw time, so it never recomposes. TalkBack draws its own frame.
 */
@Composable
fun Modifier.focusOutline(interaction: InteractionSource, color: Color, shape: Shape = RectangleShape): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        // Centred on the edge, so the visible inner half is 2dp when the control clips to its shape.
        val stroke = Stroke(4.dp.toPx())
        onDrawWithContent {
            drawContent()
            if (focused) drawOutline(outline, color, style = stroke)
        }
    }
}
