package dev.stuntloc.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** v4 (DESIGN.md §6.12): 45° chamfers everywhere. Panels, cards, keys. */
val PanelCut = 8.dp
val PanelShape = CutCornerShape(PanelCut)

// shortcut: only HomeScreen/MenuTiles (rewritten in the thumb-arc slice) still draw rounded rects; delete then.
internal val PanelRadius = 3.dp

/** Small controls: buttons, segments, tags, chips. The name is from the pill era; the shape is a 5dp chamfer. */
val PillShape = CutCornerShape(5.dp)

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
