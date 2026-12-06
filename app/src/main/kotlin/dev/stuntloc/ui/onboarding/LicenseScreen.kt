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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.copy.CopyCatalog
import dev.stuntloc.copy.QuipContext
import dev.stuntloc.mock.MockState
import dev.stuntloc.ui.OverlayHeader
import dev.stuntloc.ui.components.ActiveRunStopBanner
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.blockOverlayTouch
import dev.stuntloc.ui.theme.LocalInk
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val BUNDLED_FONTS = listOf(
    "Oxanium" to "OFL-Oxanium.txt",
    "JetBrains Mono" to "OFL-JetBrainsMono.txt",
)

/** Open-source license overlay: Apache 2.0, bundled SIL OFL 1.1 font texts, map data and engine credits, developer notes (N08/N09). */
@Composable
fun LicenseScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    state: MockState = MockState.Idle,
    onStop: () -> Unit = {},
) {
    Column(modifier.fillMaxSize().background(StuntColors.Background).blockOverlayTouch()) {
        ActiveRunStopBanner(
            state = state,
            onStop = onStop,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        OverlayHeader(
            code = "LICENSE // OPEN SOURCE",
            title = stringResource(R.string.license_title),
            onClose = onClose,
        )
        Text(
            CopyCatalog.quip(QuipContext.OPEN_SOURCE_LICENSE).text,
            style = MaterialTheme.typography.bodySmall,
            color = StuntColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            EfPanel(
                index = "01",
                code = "LICENSE // APACHE 2.0",
                title = stringResource(R.string.license_apache_title),
                order = 0,
            ) {
                Text(
                    stringResource(R.string.license_apache_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalInk.current.text2,
                )
                Spacer(Modifier.height(10.dp))
                ExpandableAssetLicense(
                    assetFile = "LICENSE-Apache-2.0.txt",
                    showLabel = stringResource(R.string.license_apache_show),
                    hideLabel = stringResource(R.string.license_apache_hide),
                )
            }

            Spacer(Modifier.height(14.dp))

            EfPanel(
                index = "02",
                code = "LICENSE // SIL OFL 1.1",
                title = stringResource(R.string.tech_fonts_title),
                order = 1,
            ) {
                Text(
                    stringResource(R.string.tech_fonts_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalInk.current.text2,
                )
                BUNDLED_FONTS.forEach { (name, file) ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = LocalInk.current.text,
                    )
                    Spacer(Modifier.height(6.dp))
                    ExpandableAssetLicense(
                        assetFile = file,
                        showLabel = stringResource(R.string.tech_font_show),
                        hideLabel = stringResource(R.string.tech_font_hide),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            EfPanel(
                index = "03",
                code = "MAP // DATA + ENGINE",
                title = stringResource(R.string.license_map_title),
                order = 2,
            ) {
                Text(
                    stringResource(R.string.license_map_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalInk.current.text2,
                )
            }

            Spacer(Modifier.height(14.dp))

            EfPanel(
                index = "04",
                code = "NOTES // OPEN SOURCE",
                title = stringResource(R.string.license_notes_title),
                order = 3,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        CopyCatalog.fixedNotice("N08").text,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalInk.current.text2,
                    )
                    Text(
                        CopyCatalog.fixedNotice("N09").text,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalInk.current.text2,
                    )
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

@Composable
internal fun ExpandableAssetLicense(
    assetFile: String,
    showLabel: String,
    hideLabel: String,
) {
    val ink = LocalInk.current
    var open by rememberSaveable(assetFile) { mutableStateOf(false) }
    EfButton(
        label = if (open) hideLabel else showLabel,
        onClick = { open = !open },
        modifier = Modifier.heightIn(min = 48.dp),
    )
    if (open) {
        val context = LocalContext.current
        val text by produceState<String?>(null, assetFile) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open(assetFile).bufferedReader().use { it.readText() }
                }.getOrElse { it.toString() }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text.orEmpty(),
            style = UnitStyle.copy(fontSize = 12.sp, lineHeight = 18.sp),
            color = ink.text,
        )
    }
}
