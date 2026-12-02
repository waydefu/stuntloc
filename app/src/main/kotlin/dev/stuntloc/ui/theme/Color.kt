package dev.stuntloc.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * v3 palette (DESIGN.md §6.11.1): neutral greys with no blue cast, and yellow in two tiers sampled from Endfield
 * screenshots — lemon for interface chrome, amber for content and the main action.
 *
 * The status lamp is still the only thing that lights up, which is why the status colours are mutually exclusive
 * by construction: [statusColor] takes one state and returns one colour. Dynamic colour is deliberately not
 * supported (§5).
 */
object StuntColors {
    val Background = Color(0xFF141414)

    /** Dark panels and dialog title bars. */
    val Surface = Color(0xFF252525)

    /** Light panels and readout tiles (`surface.light`), and the text on them. */
    val PanelLight = Color(0xFFE6E5E3)
    val TextOnLight = Color(0xFF141414)
    val TextOnLight2 = Color(0xFF5C5C5C)

    /** 1dp lines and unlit ticks on dark. */
    val GridLine = Color(0xFF3A3A3A)

    val TextPrimary = Color(0xFFE6E6E6)
    val TextSecondary = Color(0xFF8C8C8C)

    /**
     * Lemon: interface chrome — active segment, progress, section bars, lit ticks, press fill, index tags.
     * Never more than ~8% of a screen; never as text on a light panel.
     */
    val Brand = Color(0xFFFFEC00)

    /** Amber: content and the main action — primary buttons, map target and route, selection end blocks. */
    val Content = Color(0xFFFAC700)

    /** Text on either yellow. */
    val OnBrand = Color(0xFF141414)

    /** Pushing. Green because a visible mock flag is correct operation, not a defect. */
    val Running = Color(0xFF00E5A0)

    /**
     * Waiting on the user (permission, location off, not the selected mock app). Orange, Endfield's "needs
     * attention" dot — amber would sit 6–8° of hue from the lemon chrome and vanish outdoors.
     */
    val Pending = Color(0xFFF97300)

    val Failed = Color(0xFFFF3B30)

    /** Everything stopped. Used for the frozen border and the unlit indicator. */
    val Idle = Color(0xFF5C5C5C)
}

/** The one accent that may be lit, given the current state. */
enum class StuntStatus { Idle, Pending, Running, Failed }

fun statusColor(status: StuntStatus): Color = when (status) {
    StuntStatus.Idle -> StuntColors.Idle
    StuntStatus.Pending -> StuntColors.Pending
    StuntStatus.Running -> StuntColors.Running
    StuntStatus.Failed -> StuntColors.Failed
}
