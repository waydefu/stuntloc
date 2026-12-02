package dev.stuntloc.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Fixed industrial palette. See DESIGN.md §6.7.
 *
 * The look comes from a lot of greyscale with exactly one accent glowing at a time. Adding a second lit accent
 * turns this into game UI, which is why the status colours are mutually exclusive by construction: [statusColor]
 * takes one state and returns one colour.
 *
 * Dynamic colour is deliberately not supported — letting the system recolour this would destroy the one-accent
 * rule the whole design rests on.
 */
object StuntColors {
    val Background = Color(0xFF0A0C0F)
    val Surface = Color(0xFF14181D)
    val GridLine = Color(0xFF1E242B)

    val TextPrimary = Color(0xFFE6EDF3)
    val TextSecondary = Color(0xFF7D8894)

    /**
     * Industrial yellow — the chrome colour of the v2 look (DESIGN.md §6.9): every interactive frame, primary
     * button fill, tab indicator and index tag. It is constant, so it does not count as "lit"; only the status
     * lamp lights up.
     */
    val Brand = Color(0xFFFFD21F)

    /** Text on a [Brand] fill. */
    val OnBrand = Color(0xFF0A0C0F)

    /** Pushing, verified. Green because a visible mock flag is correct operation, not a defect. */
    val Running = Color(0xFF00E5A0)

    /** Waiting on the user: no location permission, or not selected as the mock location app. */
    val Pending = Color(0xFFFFB300)

    val Failed = Color(0xFFFF3B30)

    /** Everything stopped. Used for the frozen border and the unlit indicator. */
    val Idle = Color(0xFF39424D)
}

/** The one accent that may be lit, given the current state. */
enum class StuntStatus { Idle, Pending, Running, Failed }

fun statusColor(status: StuntStatus): Color = when (status) {
    StuntStatus.Idle -> StuntColors.Idle
    StuntStatus.Pending -> StuntColors.Pending
    StuntStatus.Running -> StuntColors.Running
    StuntStatus.Failed -> StuntColors.Failed
}
