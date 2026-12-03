package dev.stuntloc.ui.onboarding

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.SevenLineDraw
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.ActiveRunStopBanner
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.Hairline
import dev.stuntloc.ui.components.ScrambleText
import dev.stuntloc.ui.components.blockOverlayTouch
import dev.stuntloc.ui.theme.DisplayStyle
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

private data class AppBuildMetadata(
    val versionName: String,
    val versionCode: Long,
)

private fun readAppBuildMetadata(context: Context): AppBuildMetadata = runCatching {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, 0)
    }
    AppBuildMetadata(
        versionName = info.versionName?.takeIf { it.isNotBlank() } ?: "—",
        versionCode = info.longVersionCode,
    )
}.getOrElse {
    AppBuildMetadata(versionName = "—", versionCode = 0L)
}

/**
 * ABOUT overlay (U16 §4, U17 §3).
 *
 * Strictly separates Zone 1 (real build version, Apache 2.0 license, actual MockState, legal/tech links) from
 * Zone 2 (explicitly badged humor archive with 7 drawn pool lines, 8 humor ingredients, and developer notes).
 */
@Composable
fun AboutOverlay(
    draw: SevenLineDraw?,
    persistFailed: Boolean,
    onDismiss: () -> Unit,
    onOpenFullNotice: () -> Unit,
    onOpenTech: () -> Unit,
    onOpenLicense: () -> Unit,
    modifier: Modifier = Modifier,
    state: MockState = MockState.Idle,
    onStop: () -> Unit = {},
) {
    val context = LocalContext.current
    val buildMetadata = remember(context) { readAppBuildMetadata(context) }
    val statusSummary = realMockStateSummary(state)
    val closeA11y = stringResource(R.string.about_close_a11y)

    Column(modifier.fillMaxSize().background(StuntColors.Background).blockOverlayTouch()) {
        ActiveRunStopBanner(
            state = state,
            onStop = onStop,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            // Identity & hero block
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                ScrambleText(CopyCatalog.ABOUT_HEADER, style = UnitStyle, color = StuntColors.Brand)
                Spacer(Modifier.height(4.dp))
                Text(
                    CopyCatalog.ABOUT_TITLE,
                    style = DisplayStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    color = StuntColors.TextPrimary,
                )
                Text(
                    CopyCatalog.ABOUT_SUBTITLE,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StuntColors.TextSecondary,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    CopyCatalog.ABOUT_HERO,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 24.sp),
                    color = StuntColors.TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    CopyCatalog.ABOUT_BRAND_NOTE_1,
                    style = MaterialTheme.typography.bodySmall,
                    color = StuntColors.TextSecondary,
                )
                Text(
                    CopyCatalog.ABOUT_BRAND_NOTE_2,
                    style = MaterialTheme.typography.bodySmall,
                    color = StuntColors.TextSecondary,
                )
            }

            Spacer(Modifier.height(12.dp))

            // Zone 1: Real System & License Zone
            EfPanel(
                index = "01",
                code = "SYSTEM // REAL TELEMETRY & LICENSE",
                title = stringResource(R.string.about_real_section_title),
                order = 0,
            ) {
                val ink = LocalInk.current
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow(
                        label = stringResource(R.string.about_version_label),
                        value = "v${buildMetadata.versionName} (${buildMetadata.versionCode})",
                    )
                    InfoRow(
                        label = stringResource(R.string.about_license_label),
                        value = stringResource(R.string.about_license_value),
                    )
                    InfoRow(
                        label = stringResource(R.string.about_status_label),
                        value = statusSummary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Hairline()
                    OverlayLinkRow(stringResource(R.string.about_open_full_notice), onOpenFullNotice)
                    OverlayLinkRow(stringResource(R.string.about_open_tech), onOpenTech)
                    OverlayLinkRow(stringResource(R.string.about_open_license), onOpenLicense)
                }
            }

            Spacer(Modifier.height(14.dp))

            // Zone 2: Humor Archive Zone (explicitly badged non-telemetry satire)
            EfPanel(
                index = "02",
                code = "ARCHIVE // SATIRE",
                title = stringResource(R.string.about_humor_section_title),
                order = 1,
            ) {
                val ink = LocalInk.current
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .background(StuntColors.Surface, PillShape)
                            .border(1.dp, StuntColors.Brand, PillShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            CopyCatalog.HUMOR_DISCLAIMER,
                            style = UnitStyle.copy(fontWeight = FontWeight.Bold),
                            color = StuntColors.Brand,
                        )
                    }

                    if (persistFailed) {
                        Text(
                            stringResource(R.string.about_persist_fallback_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = StuntColors.Pending,
                        )
                    }

                    // 7 drawn lines (L, A, B, C, D, E, F) in fixed order
                    draw?.lines.orEmpty().forEach { entry ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(PanelShape)
                                .border(1.dp, ink.line, PanelShape)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                "[${entry.pool.code} · ${entry.id}] ${entry.pool.displayTitle}",
                                style = UnitStyle.copy(fontWeight = FontWeight.Bold),
                                color = ink.text2,
                            )
                            Text(
                                entry.text,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                color = ink.text,
                            )
                        }
                    }

                    Hairline()

                    Text(
                        stringResource(R.string.about_ingredients_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = ink.text,
                    )
                    Text(
                        CopyCatalog.HUMOR_PANEL_SUBTITLE,
                        style = MaterialTheme.typography.bodySmall,
                        color = ink.text2,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CopyCatalog.humorIngredients.forEach { item ->
                            InfoRow(label = item.label, value = item.value)
                        }
                    }

                    Hairline()

                    Text(
                        stringResource(R.string.about_notes_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = ink.text,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "• " + CopyCatalog.fixedNotice("N06").text,
                            style = MaterialTheme.typography.bodySmall,
                            color = ink.text2,
                        )
                        Text(
                            "• " + CopyCatalog.fixedNotice("N08").text,
                            style = MaterialTheme.typography.bodySmall,
                            color = ink.text2,
                        )
                        Text(
                            "• " + CopyCatalog.fixedNotice("N09").text,
                            style = MaterialTheme.typography.bodySmall,
                            color = ink.text2,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }

        // Fixed bottom close button (>= 56dp, centered, navigationBarsPadding)
        Box(
            Modifier
                .fillMaxWidth()
                .background(StuntColors.Background)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            EfButton(
                label = CopyCatalog.ABOUT_CLOSE_BUTTON,
                onClick = onDismiss,
                style = EfButtonStyle.Primary,
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = closeA11y },
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val ink = LocalInk.current
    val stackVertically = LocalDensity.current.fontScale > 1.3f || value.length > 24
    if (stackVertically) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = ink.text2,
            )
            Text(
                value,
                style = ReadoutStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = ink.text,
            )
        }
    } else {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = ink.text2,
                modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp),
            )
            Text(
                value,
                style = ReadoutStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = ink.text,
            )
        }
    }
}

@Composable
private fun OverlayLinkRow(label: String, onClick: () -> Unit) {
    val ink = LocalInk.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = ink.text,
            modifier = Modifier.weight(1f),
        )
        Text("›", style = ReadoutStyle, color = ink.text2)
    }
}

@Composable
private fun realMockStateSummary(state: MockState): String = when (state) {
    MockState.Idle -> stringResource(R.string.flag_off)
    MockState.Starting -> stringResource(R.string.flag_starting)
    MockState.Stopping -> stringResource(R.string.flag_stopping)
    is MockState.Running -> stringResource(if (state.verified) R.string.strip_running_ok else R.string.strip_running_unverified)
    MockState.NeedLocationPermission,
    MockState.NeedLocationEnabled,
    MockState.NeedDevOptionsSelection,
    -> stringResource(R.string.strip_pending)
    is MockState.Failed -> stringResource(R.string.failed_prefix, state.reason)
}
