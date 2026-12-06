package dev.stuntloc.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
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

    /** Settings rows (`surface.row`), and panel bodies in the all-dark mode. */
    val Row = Color(0xFF2B2C2E)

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

/**
 * The colours of whatever surface content is drawn on: its fill, 1dp lines, and primary/secondary text.
 *
 * Panels come in two switchable looks (DESIGN.md §6.11.6 item 4): Endfield's light document panels, or all-dark.
 * Yellows, state colours and the map never change with it. Lemon is never used as text on a [light] surface.
 */
@Immutable
data class Ink(val fill: Color, val line: Color, val text: Color, val text2: Color, val light: Boolean)

/**
 * A state colour used as *text* on this surface. On [Ink.light] fills the bright state colours fall to 1.3–2.8:1,
 * so text gets a darker shade of the same hue (>= 5:1 on `OnLight.fill`); dots, borders and lamps keep the original.
 */
fun Ink.statusText(state: Color): Color = if (!light) state else when (state) {
    StuntColors.Pending -> Color(0xFF9E4400)
    StuntColors.Failed -> Color(0xFFB8241C)
    StuntColors.Running -> Color(0xFF006B4A)
    else -> state
}

/** On the page background and dark title bars. */
val OnDark = Ink(StuntColors.Surface, StuntColors.GridLine, StuntColors.TextPrimary, StuntColors.TextSecondary, light = false)

/** `surface.light` panels, cards and readout tiles. */
val OnLight = Ink(Color(0xFFE6E5E3), Color(0xFFBDBCBA), Color(0xFF141414), Color(0xFF5C5C5C), light = true)

/** Panel bodies in the all-dark mode: one step up from the dark title bar so the two still read as separate. */
val OnDarkPanel = OnDark.copy(fill = StuntColors.Row)

/** The panel look chosen in Settings (provided by the theme). */
val LocalPanelInk = staticCompositionLocalOf { OnLight }

/** The surface being drawn on right now; panels provide [LocalPanelInk] to their bodies. */
val LocalInk = staticCompositionLocalOf { OnDark }
