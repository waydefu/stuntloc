package dev.stuntloc.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.components.ActiveRunStopBanner
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.PanelTitleBar
import dev.stuntloc.ui.components.reveal
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.LocalPanelInk
import dev.stuntloc.ui.theme.PanelShape
import dev.stuntloc.ui.theme.PillShape
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * The warning (DESIGN.md §6.11.3): one panel on a dark field — dark title bar, light body — readable at a glance,
 * accept available at once (forced scrolling only made people skim faster). The one fact that has to land: the
 * sticker cannot be removed.
 *
 * Adapts to compact/landscape heights and large font scales so actions and [ActiveRunStopBanner] remain reachable.
 */
@Composable
fun WelcomeScreen(
    onAccept: () -> Unit,
    onTech: () -> Unit,
    modifier: Modifier = Modifier,
    writeError: Boolean = false,
    state: MockState = MockState.Idle,
    onStop: () -> Unit = {},
) {
    val ink = LocalPanelInk.current
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier.fillMaxSize().background(StuntColors.Background)) {
        val compact = maxHeight < 520.dp
        val scrollWhole = maxHeight < 400.dp || (compact && fontScale > 1.5f)
        val outerModifier = Modifier
            .fillMaxSize()
            .then(if (scrollWhole) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp)

        Column(outerModifier) {
            ActiveRunStopBanner(
                state = state,
                onStop = onStop,
                modifier = Modifier.padding(bottom = 8.dp),
            )

            // Tiny code line and a 1dp white arc above the panel: decoration, static.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("▬▬ ", style = UnitStyle, color = StuntColors.Brand)
                Text("◦◦◦ STL-01 ·· MOCK/TEST", style = UnitStyle, color = StuntColors.TextSecondary, modifier = Modifier.weight(1f))
                Text("═", style = UnitStyle, color = StuntColors.TextSecondary)
            }
            if (!compact) {
                Spacer(
                    Modifier.fillMaxWidth().height(18.dp).drawBehind {
                        val r = size.width * 1.4f
                        drawArc(
                            StuntColors.TextPrimary, startAngle = 250f, sweepAngle = 40f, useCenter = false,
                            topLeft = Offset(size.width / 2 - r, 6.dp.toPx()), size = Size(r * 2, r * 2), style = Stroke(1.dp.toPx()),
                        )
                    },
                )
            } else {
                Spacer(Modifier.height(6.dp))
            }

            val panelModifier = (if (scrollWhole) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth())
                .reveal(0)
                .clip(PanelShape)
                .background(ink.fill)
                .border(1.dp, ink.line, PanelShape)

            Column(panelModifier) {
                PanelTitleBar(index = "01", code = "BRIEFING", title = "// " + stringResource(R.string.warn_brief))
                CompositionLocalProvider(LocalInk provides ink) {
                    val bodyModifier = if (scrollWhole) {
                        Modifier.fillMaxWidth().padding(16.dp)
                    } else {
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)
                    }
                    Column(bodyModifier) {
                        Text(
                            stringResource(R.string.warn_headline),
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, fontWeight = FontWeight.Black),
                            color = ink.text,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.warn_short),
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                            color = ink.text,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text("■ " + stringResource(R.string.warn_label_title), style = ReadoutStyle.copy(fontWeight = FontWeight.Bold), color = ink.text)
                        Spacer(Modifier.height(4.dp))
                        LabelRow(stringResource(R.string.warn_label_1)) { Text("100%", style = ReadoutStyle, color = ink.text) }
                        LabelRow(stringResource(R.string.warn_label_2)) { Text("0%", style = ReadoutStyle, color = ink.text) }
                        LabelRow(stringResource(R.string.warn_label_3)) { Text("0%", style = ReadoutStyle, color = ink.text) }
                        LabelRow(stringResource(R.string.warn_label_4)) {
                            Text(
                                stringResource(R.string.warn_label_over),
                                style = UnitStyle.copy(fontWeight = FontWeight.Bold),
                                color = StuntColors.OnBrand,
                                modifier = Modifier.background(StuntColors.Content, PillShape).padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("✓ " + stringResource(R.string.warn_good_for), style = MaterialTheme.typography.bodyMedium, color = ink.text)
                        Spacer(Modifier.height(4.dp))
                        Text("✕ " + stringResource(R.string.warn_bad_for), style = MaterialTheme.typography.bodyMedium, color = ink.text)
                    }
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (writeError) {
                            Text(
                                stringResource(R.string.settings_issue_write_failed),
                                style = MaterialTheme.typography.bodySmall,
                                color = StuntColors.Failed,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        EfButton(stringResource(R.string.warn_accept), onAccept, style = EfButtonStyle.Primary)
                        Text(
                            stringResource(R.string.tech_details),
                            style = UnitStyle,
                            color = ink.text2,
                            modifier = Modifier.clickable(role = Role.Button, onClick = onTech).padding(12.dp),
                        )
                    }
                }
            }

            if (!compact) {
                // Ruler and scattered marks under the panel.
                Spacer(
                    Modifier.fillMaxWidth().height(22.dp).drawBehind {
                        val mid = size.width / 2
                        val step = 10.dp.toPx()
                        for (k in -3..3) {
                            val h = if (k == 0) 10.dp.toPx() else 6.dp.toPx()
                            drawLine(StuntColors.TextSecondary, Offset(mid + k * step, 8.dp.toPx()), Offset(mid + k * step, 8.dp.toPx() + h), 1.dp.toPx())
                        }
                        drawLine(StuntColors.TextSecondary, Offset(mid - 3 * step, 8.dp.toPx()), Offset(mid + 3 * step, 8.dp.toPx()), 1.dp.toPx())
                    },
                )
                Row {
                    Text("+", style = UnitStyle, color = StuntColors.TextSecondary, modifier = Modifier.weight(1f))
                    Text("⁂", style = UnitStyle, color = StuntColors.TextSecondary)
                }
            }
        }
    }
}

/** "name ·········· value": a dotted leader so the values line up like a nutrition label. */
@Composable
private fun LabelRow(name: String, value: @Composable () -> Unit) {
    val ink = LocalInk.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = ink.text, modifier = Modifier.weight(1f, fill = false))
        Spacer(
            Modifier.weight(1f).height(10.dp).padding(horizontal = 6.dp).drawBehind {
                drawLine(
                    ink.text2, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 3.dp.toPx())),
                )
            },
        )
        Spacer(Modifier.width(2.dp))
        value()
    }
}
