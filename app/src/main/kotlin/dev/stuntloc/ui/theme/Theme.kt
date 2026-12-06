package dev.stuntloc.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * One fixed dark scheme for the page and Material chrome, and no dynamic colour: the industrial look is a lot of
 * greyscale with one accent lit. The only thing that switches is the panel look ([PanelMode]), whose default follows
 * the system dark setting.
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

/** Light document panels (Endfield) or all-dark. Stored by name in settings. */
enum class PanelMode { System, Light, Dark }

@Composable
fun StuntLocTheme(panelMode: PanelMode = PanelMode.System, content: @Composable () -> Unit) {
    val dark = when (panelMode) {
        PanelMode.System -> isSystemInDarkTheme()
        PanelMode.Light -> false
        PanelMode.Dark -> true
    }
    MaterialTheme(
        colorScheme = StuntColorScheme,
        typography = StuntTypography,
        shapes = StuntShapes,
    ) {
        CompositionLocalProvider(
            LocalPanelInk provides if (dark) OnDarkPanel else OnLight,
            LocalReducedMotion provides observeReducedMotion(),
            content = content,
        )
    }
}
