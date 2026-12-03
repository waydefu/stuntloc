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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.data.MapStyleLoader
import dev.stuntloc.data.Settings
import dev.stuntloc.data.SettingsDefaults
import dev.stuntloc.data.SettingsIssue
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfSegmented
import dev.stuntloc.ui.components.SectionHeading
import dev.stuntloc.ui.components.Segment
import dev.stuntloc.ui.components.inkFieldColors
import dev.stuntloc.ui.theme.PanelMode
import dev.stuntloc.ui.theme.ReadoutStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import dev.stuntloc.ui.components.ScrambleText
import dev.stuntloc.ui.theme.DisplayStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * Settings page (§6.11.3): lemon section bars over dark rows (`surface.row`), outline buttons. The style URL is a
 * setting because the default tile host is donation-funded with no SLA (DESIGN.md §7). The panel look is here too:
 * light document panels or all-dark, following the system by default.
 */
private enum class StyleFeedback {
    Saved,
    Reset,
}

@Composable
fun SettingsScreen(
    settings: Settings,
    onSaveMapStyle: (String, (Boolean) -> Unit) -> Unit,
    onPanelMode: (PanelMode) -> Unit,
    onAbout: () -> Unit,
    onRereadWarning: () -> Unit,
    onTech: () -> Unit,
    onLicense: () -> Unit,
    modifier: Modifier = Modifier,
    settingsWriteError: Boolean = false,
    mapStyleWriteError: Boolean = settingsWriteError,
) {
    var styleUrl by rememberSaveable { mutableStateOf(settings.mapStyleUrl) }
    var styleFeedback by rememberSaveable { mutableStateOf<StyleFeedback?>(null) }
    var dirty by rememberSaveable { mutableStateOf(false) }
    var revision by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(settings.mapStyleUrl) {
        if (!dirty) styleUrl = settings.mapStyleUrl
    }

    fun submitStyle(url: String, feedback: StyleFeedback) {
        revision += 1L
        val submittedRevision = revision
        dirty = true
        styleFeedback = null
        onSaveMapStyle(url) { ok ->
            if (revision == submittedRevision) {
                if (ok) {
                    styleUrl = url
                    dirty = false
                }
                styleFeedback = if (ok) feedback else null
            }
        }
    }
    val urlValidation = MapStyleLoader.validateUrl(styleUrl)
    val urlErrorText = when (urlValidation) {
        is MapStyleLoader.UrlValidation.Valid -> null
        MapStyleLoader.UrlValidation.CleartextHttp -> stringResource(R.string.settings_map_style_http_error)
        is MapStyleLoader.UrlValidation.InvalidFormat -> stringResource(R.string.settings_map_style_invalid_error)
    }

    Column(
        modifier.fillMaxSize().background(StuntColors.Background).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        val issueMessage = when (settings.loadIssue) {
            SettingsIssue.ReadIoError -> stringResource(R.string.settings_issue_read_io)
            SettingsIssue.RecoveredInvalidFields -> stringResource(R.string.settings_issue_recovered)
            null -> null
        }
        if (issueMessage != null || settingsWriteError) {
            Spacer(Modifier.height(10.dp))
            DarkRow {
                if (issueMessage != null) {
                    Text(issueMessage, style = MaterialTheme.typography.bodySmall, color = StuntColors.Pending)
                }
                if (issueMessage != null && settingsWriteError) {
                    Spacer(Modifier.height(4.dp))
                }
                if (settingsWriteError) {
                    Text(
                        stringResource(R.string.settings_issue_write_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = StuntColors.Failed,
                    )
                }
            }
        }

        SectionHeading(stringResource(R.string.settings_map_title))
        DarkRow {
            OutlinedTextField(
                value = styleUrl,
                onValueChange = {
                    revision += 1L
                    dirty = true
                    styleUrl = it
                    styleFeedback = null
                },
                singleLine = true,
                isError = urlErrorText != null,
                label = { Text(stringResource(R.string.settings_map_style), style = UnitStyle) },
                textStyle = UnitStyle,
                colors = inkFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (urlErrorText != null) {
                Spacer(Modifier.height(6.dp))
                Text(urlErrorText, style = MaterialTheme.typography.bodySmall, color = StuntColors.Failed)
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.settings_map_style_hint), style = MaterialTheme.typography.bodySmall, color = StuntColors.TextSecondary)
        }
        Spacer(Modifier.height(10.dp))
        Row {
            Box(Modifier.weight(1f)) {
                EfButton(
                    stringResource(R.string.settings_save),
                    enabled = urlValidation is MapStyleLoader.UrlValidation.Valid,
                    onClick = {
                        if (urlValidation is MapStyleLoader.UrlValidation.Valid) {
                            submitStyle(urlValidation.url, StyleFeedback.Saved)
                        }
                    },
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                EfButton(stringResource(R.string.settings_reset), onClick = {
                    styleUrl = SettingsDefaults.MAP_STYLE_URL
                    submitStyle(SettingsDefaults.MAP_STYLE_URL, StyleFeedback.Reset)
                })
            }
        }
        if (!mapStyleWriteError && styleFeedback != null) {
            Spacer(Modifier.height(8.dp))
            val (statusRes, quipContext) = when (styleFeedback!!) {
                StyleFeedback.Saved -> R.string.settings_saved_status to QuipContext.SETTINGS_SAVED
                StyleFeedback.Reset -> R.string.settings_reset_status to QuipContext.SETTINGS_RESET
            }
            Text(
                stringResource(statusRes),
                style = MaterialTheme.typography.bodySmall,
                color = StuntColors.Running,
            )
            Text(
                CopyCatalog.quip(quipContext).text,
                style = MaterialTheme.typography.bodySmall,
                color = StuntColors.TextSecondary,
            )
        }

        SectionHeading(stringResource(R.string.settings_look_title))
        DarkRow {
            Text(stringResource(R.string.settings_panel), style = UnitStyle, color = StuntColors.TextSecondary)
            Spacer(Modifier.height(8.dp))
            val modes = listOf(PanelMode.System to R.string.panel_system, PanelMode.Light to R.string.panel_light, PanelMode.Dark to R.string.panel_dark)
            EfSegmented(
                options = modes.map { Segment(stringResource(it.second), "") },
                selected = modes.indexOfFirst { it.first == settings.panelMode },
                onSelect = { onPanelMode(modes[it].first) },
            )
        }

        SectionHeading(stringResource(R.string.settings_info_title))
        LinkRow(stringResource(R.string.settings_about), onAbout)
        Spacer(Modifier.height(2.dp))
        LinkRow(stringResource(R.string.settings_reread_warning), onRereadWarning)
        Spacer(Modifier.height(2.dp))
        LinkRow(stringResource(R.string.settings_tech), onTech)
        Spacer(Modifier.height(2.dp))
        LinkRow(stringResource(R.string.settings_license), onLicense)
        Spacer(Modifier.height(16.dp))
    }
}

/** A `surface.row` block. */
@Composable
private fun DarkRow(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(StuntColors.Row, RowShape).padding(12.dp), content = content)
}

/** A row that opens something: label and ›. */
@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(StuntColors.Row, RowShape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = StuntColors.TextPrimary, modifier = Modifier.weight(1f))
        Text("›", style = ReadoutStyle, color = StuntColors.TextSecondary)
    }
}

/** Rows and inputs take 2dp corners (§6.11.1). */
private val RowShape = RoundedCornerShape(2.dp)

/** Header for full-screen overlays: decoding code, title, and a close button. Shared with the technical page. */
@Composable
internal fun OverlayHeader(code: String, title: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            ScrambleText(code, style = UnitStyle, color = StuntColors.Brand)
            Text(title, style = DisplayStyle, color = StuntColors.TextPrimary)
        }
        Box(Modifier.widthIn(min = 104.dp, max = 148.dp)) {
            EfButton(stringResource(R.string.close), onClose)
        }
    }
}
