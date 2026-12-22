package dev.stuntloc.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** v4 (DESIGN.md §6.12): 45° chamfers everywhere. Panels, cards, keys. */
val PanelCut = 8.dp
val PanelShape = CutCornerShape(PanelCut)

/** Small controls: buttons, segments, tags, chips. The name is from the pill era; the shape is a 5dp chamfer. */
val PillShape = CutCornerShape(5.dp)

/** Home's start / stop key and the settings page's stop key, at the bottom of the screen on both. */
val MainKeyShape = CutCornerShape(12.dp)
val MainKeyHeight = 64.dp

/** From the bottom of the content area to the main key's bottom edge. */
val MainKeyBottom = 10.dp

/** What else can be tapped keeps this far from a key that stops, so a thumb aiming for one never lands on the other. */
val StopKeyGap = 24.dp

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
