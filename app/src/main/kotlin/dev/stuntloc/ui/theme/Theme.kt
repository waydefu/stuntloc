package dev.stuntloc.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * One fixed dark scheme. No light variant, no dynamic colour, and `isSystemInDarkTheme` is never consulted.
 *
 * This is a decision, not an omission: the industrial look is carried by a lot of greyscale with exactly one
 * accent glowing, and both a light scheme and system-sourced colours would break that rule.
 */
private val StuntColorScheme = darkColorScheme(
    // Focused fields, switches and other Material chrome take the lemon chrome colour (§6.11.1).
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
    outline = StuntColors.Idle,
)

@Composable
fun StuntLocTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StuntColorScheme,
        typography = StuntTypography,
        shapes = StuntShapes,
        content = content,
    )
}
