package dev.stuntloc.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.stuntloc.R

/**
 * Both families are bundled variable fonts under OFL 1.1 (licences in /licenses). Downloadable Fonts is not used:
 * its provider is Google Play services, custom providers are unsupported, and variable fonts are not served that
 * way at all — and both of these are variable. See DESIGN.md §6.7.
 *
 * NEITHER FAMILY CONTAINS CJK GLYPHS. That is a known trade-off, not an oversight: a techy OFL Chinese face barely
 * exists and a CJK font would add megabytes for the sake of heading consistency. So the rule is:
 *
 *   - [Mono] for coordinates, counters, units and tokens like `isMock = true`
 *   - [Display] for Latin titles only (STUNTLOC, section headers in English)
 *   - [FontFamily.Default] for every Chinese string, which is what [StuntTypography] body styles use
 *
 * Applying [Display] to Chinese text would silently fall back to the system face mid-string and look broken, so
 * reach for it only where the text is Latin by construction.
 */
object StuntFonts {

    /** JetBrains Mono. Digits are the visual identity of this app, so this carries most of the character. */
    val Mono = FontFamily(
        Font(
            R.font.jetbrainsmono,
            weight = FontWeight.Normal,
            variationSettings = FontVariation.Settings(FontVariation.weight(400)),
        ),
        Font(
            R.font.jetbrainsmono,
            weight = FontWeight.Medium,
            variationSettings = FontVariation.Settings(FontVariation.weight(500)),
        ),
        Font(
            R.font.jetbrainsmono,
            weight = FontWeight.Bold,
            variationSettings = FontVariation.Settings(FontVariation.weight(700)),
        ),
    )

    /**
     * Space Grotesk. Normal width, round O, low-contrast geometric skeleton — the closest OFL match to Endfield's
     * Latin (DESIGN.md §6.11.1); the v2 face was square and wide, the opposite. Latin only.
     */
    val Display = FontFamily(
        Font(
            R.font.spacegrotesk,
            weight = FontWeight.Medium,
            variationSettings = FontVariation.Settings(FontVariation.weight(500)),
        ),
        Font(
            R.font.spacegrotesk,
            weight = FontWeight.SemiBold,
            variationSettings = FontVariation.Settings(FontVariation.weight(600)),
        ),
    )
}

/**
 * The coordinate readout: large, monospaced, wide-tracked so a reader can compare it digit by digit against
 * whatever their own system reports.
 */
val CoordinateStyle = TextStyle(
    fontFamily = StuntFonts.Mono,
    fontWeight = FontWeight.Medium,
    fontSize = 32.sp,
    lineHeight = 38.sp,
    letterSpacing = 1.sp,
)

/** Counters and measured values. */
val ReadoutStyle = TextStyle(
    fontFamily = StuntFonts.Mono,
    fontWeight = FontWeight.Normal,
    fontSize = 16.sp,
    letterSpacing = 0.5.sp,
)

/** The `m`, `km/h`, `s` next to a value, and the small technical token under the status light. */
val UnitStyle = TextStyle(
    fontFamily = StuntFonts.Mono,
    fontWeight = FontWeight.Normal,
    fontSize = 11.sp,
    letterSpacing = 0.5.sp,
)

/** Latin-only headers such as STUNTLOC. */
val DisplayStyle = TextStyle(
    fontFamily = StuntFonts.Display,
    fontWeight = FontWeight.Medium,
    fontSize = 18.sp,
    letterSpacing = 0.08.em,
)

/** Big focal numbers (push count, scenario index). Tabular figures so a rolling digit does not shift its row. */
val BigNumberStyle = TextStyle(
    fontFamily = StuntFonts.Display,
    fontWeight = FontWeight.SemiBold,
    fontSize = 40.sp,
    lineHeight = 44.sp,
    fontFeatureSettings = "tnum",
)

/**
 * Body text keeps the system family so Chinese renders in one consistent face instead of falling back mid-string.
 */
val StuntTypography = Typography()
