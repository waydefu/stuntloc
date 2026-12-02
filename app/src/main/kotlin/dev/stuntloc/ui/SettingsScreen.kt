package dev.stuntloc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.ScrambleText
import dev.stuntloc.ui.theme.DisplayStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * Settings overlay: the map style URL, and the standing way back to the technical page and the warning.
 * The style URL is a setting because the default tile host is donation-funded with no SLA (DESIGN.md §7).
 */
@Composable
fun SettingsScreen(
    settings: Settings,
    onSaveMapStyle: (String) -> Unit,
    onTech: () -> Unit,
    onRereadWarning: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var styleUrl by rememberSaveable(settings.mapStyleUrl) { mutableStateOf(settings.mapStyleUrl) }

    Column(modifier.fillMaxSize().background(StuntColors.Background)) {
        OverlayHeader(code = "CONFIG // LOCAL", title = stringResource(R.string.settings), onClose = onClose)

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            EfPanel(index = "01", code = "MAP // STYLE SOURCE", title = stringResource(R.string.settings_map_title), order = 0) {
                Text(stringResource(R.string.settings_map_style_hint), style = MaterialTheme.typography.bodySmall, color = StuntColors.TextSecondary)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = styleUrl,
                    onValueChange = { styleUrl = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.settings_map_style), style = UnitStyle) },
                    textStyle = UnitStyle.copy(color = StuntColors.TextPrimary),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row {
                    Box(Modifier.weight(1f)) {
                        EfButton(
                            stringResource(R.string.settings_save),
                            style = EfButtonStyle.Primary,
                            // Only an http(s) URL is worth handing to MapLibre; anything else would blank the map.
                            enabled = styleUrl.startsWith("https://") || styleUrl.startsWith("http://"),
                            onClick = { onSaveMapStyle(styleUrl.trim()) },
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        EfButton(stringResource(R.string.settings_reset), onClick = {
                            styleUrl = SettingsDefaults.MAP_STYLE_URL
                            onSaveMapStyle(SettingsDefaults.MAP_STYLE_URL)
                        })
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            EfPanel(index = "02", code = "DOCS // NOTICE", title = stringResource(R.string.settings_info_title), order = 1) {
                EfButton(stringResource(R.string.settings_tech), onTech)
                Spacer(Modifier.height(10.dp))
                EfButton(stringResource(R.string.settings_reread_warning), onRereadWarning)
            }
        }
    }
}

/** Header for full-screen overlays: decoding code, title, and a close button. Shared with the technical page. */
@Composable
internal fun OverlayHeader(code: String, title: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            ScrambleText(code, style = UnitStyle, color = StuntColors.Brand)
            Text(title, style = DisplayStyle, color = StuntColors.TextPrimary)
        }
        Box(Modifier.width(120.dp)) {
            EfButton(stringResource(R.string.close), onClose)
        }
    }
}
