package dev.stuntloc.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Almost square. Industrial equipment does not have rounded corners, and 2dp is just enough to avoid the
 * aliasing of a true right angle without reading as a soft card.
 */
val StuntShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(2.dp),
    large = RoundedCornerShape(2.dp),
    extraLarge = RoundedCornerShape(2.dp),
)

/** Length of the viewfinder tick at each corner of the status card. */
val CornerTickLength = 14.dp

/** Thickness of a divider's hairline, and of the 3dp ticks at its ends. */
val HairlineWidth = 1.dp
val DividerTickLength = 3.dp
