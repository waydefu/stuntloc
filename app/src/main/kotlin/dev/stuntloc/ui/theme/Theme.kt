package dev.stuntloc.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * One fixed dark scheme for the page and Material chrome, and no dynamic colour: neon amber on warm black with
 * one status hue lit (DESIGN.md §6.12). The only thing that switches is how much the neon glows ([GlowLevel]).
 */
private val StuntColorScheme = darkColorScheme(
    primary = StuntColors.Brand,
    onPrimary = StuntColors.OnBrand,
    secondary = StuntColors.Pending,
    onSecondary = StuntColors.Background,
    error = StuntColors.Failed,
    onError = StuntColors.Background,
    background = StuntColors.Background,
    onBackground = StuntColors.TextPrimary,
    surface = StuntColors.Surface,
    onSurface = StuntColors.TextPrimary,
    surfaceVariant = StuntColors.GridLine,
    onSurfaceVariant = StuntColors.TextSecondary,
    outline = StuntColors.NeonDim,
)

/** The blur behind neon outlines: Standard, or Low (no blur) for bright sun. Stored by name in settings. */
enum class GlowLevel { Standard, Low }

val LocalGlowLevel = staticCompositionLocalOf { GlowLevel.Standard }

@Composable
fun StuntLocTheme(glowLevel: GlowLevel = GlowLevel.Standard, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StuntColorScheme,
        typography = StuntTypography,
        shapes = StuntShapes,
    ) {
        CompositionLocalProvider(
            LocalPanelInk provides OnDarkPanel,
            LocalGlowLevel provides glowLevel,
            LocalReducedMotion provides observeReducedMotion(),
            content = content,
        )
    }
}
