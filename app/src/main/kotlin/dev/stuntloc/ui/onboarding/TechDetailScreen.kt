package dev.stuntloc.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.OverlayHeader
import dev.stuntloc.ui.components.ActiveRunStopBanner
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bundled fonts and their licence files (assets, from /licenses at the repo root). */
private val FONTS = listOf(
    "Space Grotesk" to "OFL-SpaceGrotesk.txt",
    "JetBrains Mono" to "OFL-JetBrainsMono.txt",
)

/**
 * The technical layer (DESIGN.md §6.3): the same fact as the warning, with the evidence. Only shown when asked
 * for. Monospaced throughout so the call tree's box-drawing characters line up. Ends with the font licences, each
 * OFL text expandable in full (§6.11.3) — there is no separate licence page.
 */
@Composable
fun TechDetailScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    state: MockState = MockState.Idle,
    onStop: () -> Unit = {},
) {
    Column(modifier.fillMaxSize().background(StuntColors.Background)) {
        OverlayHeader(code = "TECH // MOCK FLAG", title = stringResource(R.string.tech_title), onClose = onClose)
        ActiveRunStopBanner(
            state = state,
            onStop = onStop,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            EfPanel(index = "01", code = "AOSP // MockLocationProvider", order = 0) {
                Text(
                    stringResource(R.string.tech_body),
                    style = UnitStyle.copy(fontSize = 12.sp, lineHeight = 19.sp),
                    color = LocalInk.current.text,
                )
            }
            Spacer(Modifier.height(14.dp))
            EfPanel(index = "02", code = "LICENSE // SIL OFL 1.1", title = stringResource(R.string.tech_fonts_title), order = 1) {
                Text(stringResource(R.string.tech_fonts_intro), style = MaterialTheme.typography.bodySmall, color = LocalInk.current.text2)
                FONTS.forEach { (name, file) ->
                    Spacer(Modifier.height(12.dp))
                    FontLicence(name, file)
                }
            }
        }
    }
}

@Composable
private fun FontLicence(name: String, file: String) {
    val ink = LocalInk.current
    var open by rememberSaveable(file) { mutableStateOf(false) }
    Text(name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = ink.text)
    Spacer(Modifier.height(6.dp))
    EfButton(stringResource(if (open) R.string.tech_font_hide else R.string.tech_font_show), onClick = { open = !open })
    if (open) {
        val context = LocalContext.current
        val text by produceState<String?>(null, file) {
            value = withContext(Dispatchers.IO) {
                runCatching { context.assets.open(file).bufferedReader().use { it.readText() } }.getOrElse { it.toString() }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(text.orEmpty(), style = UnitStyle.copy(fontSize = 10.sp, lineHeight = 15.sp), color = ink.text)
    }
}
