package dev.stuntloc.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * v4 palette (DESIGN.md §6.12): neon amber on warm black. Chrome, content and the main action share one amber;
 * the dim amber carries unlit cells and lines that only decorate.
 *
 * The status lamp is still the only thing that lights up in another hue (green / orange / red), which is why the
 * status colours are mutually exclusive by construction: [statusColor] takes one state and returns one colour.
 * Dynamic colour is deliberately not supported (§5).
 */
object StuntColors {
    val Background = Color(0xFF0A0805)

    /** Dark panels and dialog title bars. */
    val Surface = Color(0xFF120E07)

    /** Settings rows (`surface.row`), and panel bodies in the all-dark mode. */
    val Row = Color(0xFF1A1409)

    /** 1dp lines and unlit ticks on dark. */
    val GridLine = Color(0xFF3D3015)

    val TextPrimary = Color(0xFFFFE7B0)
    /** 6.1:1 on [Background], 5.6:1 on [Row]. */
    val TextSecondary = Color(0xFFA88A4A)

    /** Neon amber: outlines, lit cells, active segment, progress, press fill, index tags. */
    val Brand = Color(0xFFFFD25A)

    /** Content and the main action — primary keys, map target and route. The same amber as [Brand] since v4. */
    val Content = Color(0xFFFFD25A)

    /** Text on either yellow. */
    val OnBrand = Color(0xFF0A0805)

    /** Unlit meter cells and lines that only decorate: the neon with the power off. */
    val NeonDim = Color(0xFF8A6A1F)

    /**
     * The outline of something that can be tapped but is not lit: unselected segments, rows that open a page, scenario
     * cards. At least 4.6:1 on every panel fill, without counting on a glow, so [GlowLevel.Low] changes nothing here.
     */
    val ControlLine = Color(0xFFA07A28)

    /** Pushing. Green because a visible mock flag is correct operation, not a defect. */
    val Running = Color(0xFF00E5A0)

    /**
     * Waiting on the user (permission, location off, not the selected mock app). Orange, Endfield's "needs
     * attention" dot — amber would sit 6–8° of hue from the lemon chrome and vanish outdoors.
     */
    val Pending = Color(0xFFF97300)

    val Failed = Color(0xFFFF3B30)

    /**
     * A switch that is off: a neutral grey, so it reads as "power off" next to the lit lemon of "on" (issue #64; the
     * amber TextSecondary it used looked lit). At least 3:1 on every panel fill (WCAG 1.4.11).
     */
    val SwitchOff = Color(0xFF8C8C8C)

    /** Everything stopped, or a key that is off for now: the unlit lamp and disabled outlines (3.2:1 on [Row]). */
    val Idle = Color(0xFF666666)
}

/**
 * The colour of a status's words, as opposed to its lamp: the lamp may be dim grey when everything is stopped, but
 * text must stay readable, so Idle's words use [StuntColors.TextSecondary] (#5C5C5C was 2.9:1, issue #39). Every
 * value is at least 4.5:1 on [StuntColors.Surface].
 */
fun statusTextColor(status: StuntStatus): Color =
    if (status == StuntStatus.Idle) StuntColors.TextSecondary else statusColor(status)

/** The one accent that may be lit, given the current state. */
enum class StuntStatus { Idle, Pending, Running, Failed }

fun statusColor(status: StuntStatus): Color = when (status) {
    StuntStatus.Idle -> StuntColors.Idle
    StuntStatus.Pending -> StuntColors.Pending
    StuntStatus.Running -> StuntColors.Running
    StuntStatus.Failed -> StuntColors.Failed
}

/**
 * The colours of whatever surface content is drawn on: its fill, 1dp lines, and primary/secondary text. Since v4
 * every surface is dark ([light] is false); the type stays so panels read their ink from one place.
 */
@Immutable
data class Ink(val fill: Color, val line: Color, val text: Color, val text2: Color, val light: Boolean)

/**
 * A state colour used as *text* on this surface. On [Ink.light] fills the bright state colours fall to 1.3–2.8:1,
 * so text gets a darker shade of the same hue (>= 5:1 on a light fill); dots, borders and lamps keep the original.
 */
fun Ink.statusText(state: Color): Color = if (!light) state else when (state) {
    StuntColors.Pending -> Color(0xFF9E4400)
    StuntColors.Failed -> Color(0xFFB8241C)
    StuntColors.Running -> Color(0xFF006B4A)
    else -> state
}

/** On the page background and dark title bars. */
val OnDark = Ink(StuntColors.Surface, StuntColors.GridLine, StuntColors.TextPrimary, StuntColors.TextSecondary, light = false)

/** Panel bodies in the all-dark mode: one step up from the dark title bar so the two still read as separate. */
val OnDarkPanel = OnDark.copy(fill = StuntColors.Row)

/** Panel bodies (provided by the theme). */
val LocalPanelInk = staticCompositionLocalOf { OnDarkPanel }

/** The surface being drawn on right now; panels provide [LocalPanelInk] to their bodies. */
val LocalInk = staticCompositionLocalOf { OnDark }
