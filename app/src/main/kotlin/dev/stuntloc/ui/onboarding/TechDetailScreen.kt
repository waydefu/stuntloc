package dev.stuntloc.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.ui.OverlayHeader
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * The technical layer (DESIGN.md §6.3): the same fact as the warning, with the evidence. Only shown when asked
 * for. Monospaced throughout so the call tree's box-drawing characters line up.
 */
@Composable
fun TechDetailScreen(onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(StuntColors.Background)) {
        OverlayHeader(code = "TECH // MOCK FLAG", title = stringResource(R.string.tech_title), onClose = onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            EfPanel(index = "01", code = "AOSP // MockLocationProvider", order = 0) {
                Text(
                    stringResource(R.string.tech_body),
                    style = UnitStyle.copy(fontSize = 12.sp, lineHeight = 19.sp),
                    color = StuntColors.TextPrimary,
                )
            }
        }
    }
}
