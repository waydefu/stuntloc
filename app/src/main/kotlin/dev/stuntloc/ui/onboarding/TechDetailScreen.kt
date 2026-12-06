package dev.stuntloc.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.OverlayHeader
import dev.stuntloc.ui.components.ActiveRunStopBanner
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.Hairline
import dev.stuntloc.ui.components.blockOverlayTouch
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * The technical layer (DESIGN.md §6.3, U16 §3): explains how Android preserves the mock flag without making
 * absolute bypass claims, links to [LicenseScreen], and keeps [ActiveRunStopBanner] + bottom close reachable.
 */
@Composable
fun TechDetailScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    state: MockState = MockState.Idle,
    onStop: () -> Unit = {},
    onOpenLicense: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxSize().background(StuntColors.Background).blockOverlayTouch()) {
        ActiveRunStopBanner(
            state = state,
            onStop = onStop,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        OverlayHeader(code = "TECH // MOCK FLAG", title = stringResource(R.string.tech_title), onClose = onClose)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            EfPanel(index = "01", code = "AOSP // MockLocationProvider", order = 0) {
                val ink = LocalInk.current
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.tech_body),
                        style = UnitStyle.copy(fontSize = 12.sp, lineHeight = 19.sp),
                        color = ink.text,
                    )
                    Hairline()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.tech_note_label),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = ink.text2,
                        )
                        Text(
                            CopyCatalog.fixedNotice("N05").text,
                            style = MaterialTheme.typography.bodySmall,
                            color = ink.text2,
                        )
                    }
                    if (onOpenLicense != null) {
                        EfButton(
                            label = stringResource(R.string.tech_open_license),
                            onClick = onOpenLicense,
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .background(StuntColors.Background)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            EfButton(
                label = stringResource(R.string.close),
                onClick = onClose,
                style = EfButtonStyle.Primary,
                modifier = Modifier.testTag("overlay_bottom_close").heightIn(min = 56.dp),
            )
        }
    }
}
