package dev.stuntloc.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Panels, cards, tiles. Endfield uses small rounded corners, not chamfers (DESIGN.md §6.11.1). */
val PanelRadius = 3.dp
val PanelShape = RoundedCornerShape(PanelRadius)

/** Buttons, segmented controls, tags. */
val PillShape = RoundedCornerShape(percent = 50)

val StuntShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(2.dp),
    medium = PanelShape,
    large = PanelShape,
    extraLarge = PanelShape,
)

/** Thickness of a divider's hairline, and of the 3dp ticks at its ends. */
val HairlineWidth = 1.dp
val DividerTickLength = 3.dp
