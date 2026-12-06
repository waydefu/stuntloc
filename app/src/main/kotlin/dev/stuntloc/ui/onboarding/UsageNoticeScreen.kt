package dev.stuntloc.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.ActiveRunStopBanner
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.Hairline
import dev.stuntloc.ui.components.PanelTitleBar
import dev.stuntloc.ui.components.blockOverlayTouch
import dev.stuntloc.ui.components.isStoppable
import dev.stuntloc.ui.components.reveal
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.LocalPanelInk
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * Formal V3 usage notice screen (U16 §3, OB01).
 *
 * Keeps the scrollable formal notice separate from the pinned bottom action area so the primary button and
 * secondary entries remain reachable across compact heights and large font scales.
 */
@Composable
fun UsageNoticeScreen(
    onAccept: () -> Unit,
    onOpenFullNotice: () -> Unit,
    onOpenTech: () -> Unit,
    modifier: Modifier = Modifier,
    readOnlyMode: Boolean = false,
    isVersionUpgrade: Boolean = false,
    isLegacyMigration: Boolean = false,
    readIoError: Boolean = false,
    onRetryRead: () -> Unit = {},
    writeError: Boolean = false,
    state: MockState = MockState.Idle,
    onStop: () -> Unit = {},
    onCloseReadOnly: () -> Unit = {},
) {
    val ink = LocalPanelInk.current
    val fontScale = LocalDensity.current.fontScale
    val fullNoticeA11y = stringResource(R.string.notice_a11y_full_notice)
    val techDetailA11y = stringResource(R.string.notice_a11y_tech_detail)

    BoxWithConstraints(modifier.fillMaxSize().background(StuntColors.Background).blockOverlayTouch()) {
        val compact = maxHeight < 520.dp
        val scrollWhole = maxHeight < 480.dp || fontScale > 1.3f ||
            (compact && (readIoError || writeError || state.isStoppable() || state is MockState.Stopping))
        val outerModifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp)

        Column(outerModifier) {
            ActiveRunStopBanner(
                state = state,
                onStop = onStop,
                modifier = Modifier.padding(bottom = 8.dp),
            )

            // The active-run banner must remain visible even when the whole notice needs to scroll.
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .then(if (scrollWhole) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            ) {
                val panelHighlight = if (ink.light) Color(0x55FFFFFF) else Color(0x22FFFFFF)
                val panelModifier = (if (scrollWhole) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth())
                    .reveal(0)
                    .clip(PanelShape)
                    .background(ink.fill)
                    .drawWithContent {
                        drawContent()
                        val edge = 1.dp.toPx()
                        drawLine(panelHighlight, Offset(edge, edge * 0.5f), Offset(size.width - edge, edge * 0.5f), edge)
                        drawLine(panelHighlight, Offset(edge * 0.5f, edge), Offset(edge * 0.5f, size.height - edge), edge)
                    }
                    .border(1.dp, ink.line, PanelShape)

                Column(panelModifier) {
                    PanelTitleBar(
                        index = "01",
                        code = "NOTICE // 001",
                        title = "// " + stringResource(R.string.notice_panel_title),
                    )
                    CompositionLocalProvider(LocalInk provides ink) {
                        val bodyModifier = if (scrollWhole) {
                            Modifier.fillMaxWidth().padding(16.dp)
                        } else {
                            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)
                        }
                        Column(bodyModifier) {
                            if (!readOnlyMode && (isVersionUpgrade || isLegacyMigration)) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(StuntColors.Surface, PanelShape)
                                        .border(1.dp, StuntColors.Pending, PanelShape)
                                        .padding(12.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            stringResource(
                                                if (isVersionUpgrade) R.string.notice_version_upgrade_hint
                                                else R.string.notice_legacy_migration_hint,
                                            ),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = StuntColors.TextPrimary,
                                        )
                                        if (isVersionUpgrade) {
                                            Text(
                                                CopyCatalog.quip(QuipContext.VERSION_UPDATE).text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = StuntColors.TextSecondary,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                            }

                            Text(
                                CopyCatalog.NOTICE_HEADER,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ink.text,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                CopyCatalog.NOTICE_DOC_TYPE,
                                style = MaterialTheme.typography.bodySmall,
                                color = ink.text2,
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                CopyCatalog.NOTICE_LEAD,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    lineHeight = 28.sp,
                                    fontWeight = FontWeight.Black,
                                ),
                                color = ink.text,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                CopyCatalog.NOTICE_INTRO,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                color = ink.text,
                            )

                            Spacer(Modifier.height(14.dp))
                            Hairline()
                            Spacer(Modifier.height(12.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                CopyCatalog.noticeBullets.forEach { bullet ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            "■ " + bullet.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = ink.text,
                                        )
                                        Text(
                                            bullet.body,
                                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                            color = ink.text,
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            Hairline()
                            Spacer(Modifier.height(10.dp))

                            Text(
                                CopyCatalog.fixedNotice("N01").text,
                                style = MaterialTheme.typography.bodySmall,
                                color = ink.text2,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                CopyCatalog.fixedNotice("N07").text,
                                style = MaterialTheme.typography.bodySmall,
                                color = ink.text2,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                CopyCatalog.NOTICE_FOOTER_CAPTION,
                                style = MaterialTheme.typography.bodySmall,
                                color = ink.text2,
                            )
                        }

                        // Pinned bottom action area: error feedback, primary CTA (>= 56dp), and secondary links.
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    val edge = 1.dp.toPx()
                                    drawLine(ink.line, Offset(0f, edge * 0.5f), Offset(size.width, edge * 0.5f), edge)
                                }
                                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (readIoError && !readOnlyMode) {
                                Text(
                                    stringResource(R.string.settings_issue_read_io),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StuntColors.Failed,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                )
                                EfButton(
                                    stringResource(R.string.notice_retry_read),
                                    onClick = onRetryRead,
                                    modifier = Modifier.heightIn(min = 48.dp).padding(bottom = 8.dp),
                                )
                            }
                            if (writeError && !readOnlyMode) {
                                Text(
                                    stringResource(R.string.settings_issue_write_failed),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StuntColors.Failed,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                )
                            }
                            EfButton(
                                label = if (readOnlyMode) stringResource(R.string.close) else CopyCatalog.fixedNotice("N02").text,
                                onClick = if (readOnlyMode) onCloseReadOnly else onAccept,
                                style = EfButtonStyle.Primary,
                                enabled = readOnlyMode || !readIoError,
                                modifier = Modifier.heightIn(min = 56.dp),
                            )
                            Spacer(Modifier.height(4.dp))
                            if (fontScale > 1.3f) {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable(role = Role.Button, onClick = onOpenFullNotice)
                                            .semantics { contentDescription = fullNoticeA11y }
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            CopyCatalog.fixedNotice("N03").text,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = ink.text2,
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable(role = Role.Button, onClick = onOpenTech)
                                            .semantics { contentDescription = techDetailA11y }
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            CopyCatalog.fixedNotice("N04").text,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = ink.text2,
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clickable(role = Role.Button, onClick = onOpenFullNotice)
                                            .semantics { contentDescription = fullNoticeA11y }
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            CopyCatalog.fixedNotice("N03").text,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = ink.text2,
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clickable(role = Role.Button, onClick = onOpenTech)
                                            .semantics { contentDescription = techDetailA11y }
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            CopyCatalog.fixedNotice("N04").text,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = ink.text2,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
