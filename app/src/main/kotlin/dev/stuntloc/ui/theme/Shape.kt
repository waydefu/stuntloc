package dev.stuntloc.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** v4 (DESIGN.md §6.12): 45° chamfers everywhere. Panels, cards, keys. */
val PanelCut = 8.dp
val PanelShape = CutCornerShape(PanelCut)

/** Small controls: buttons, segments, tags, chips. The name is from the pill era; the shape is a 5dp chamfer. */
val PillShape = CutCornerShape(5.dp)

/** Home's start / stop key and the sub-pages' stop key: the top half of an octagon, at the same spot on every page. */
val MainKeyShape = CutCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 0.dp, bottomStart = 0.dp)
val MainKeyHeight = 64.dp

/** From the bottom of the content area to the main key's bottom edge. */
val MainKeyBottom = 10.dp

/** A third of the screen width, clamped to 120–148dp. */
fun mainKeyWidth(screenWidth: Dp): Dp = (screenWidth * 0.34f).coerceIn(120.dp, 148.dp)

val StuntShapes = Shapes(
    extraSmall = CutCornerShape(3.dp),
    small = PillShape,
    medium = PanelShape,
    large = PanelShape,
    extraLarge = PanelShape,
)

/** Thickness of a divider's hairline, and of the 3dp ticks at its ends. */
val HairlineWidth = 1.dp
val DividerTickLength = 3.dp
