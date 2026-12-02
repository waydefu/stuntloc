package dev.stuntloc.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.stuntloc.R
import dev.stuntloc.ui.components.EfButton
import dev.stuntloc.ui.components.EfButtonStyle
import dev.stuntloc.ui.components.EfPanel
import dev.stuntloc.ui.components.ScrambleText
import dev.stuntloc.ui.components.hazardStripes
import dev.stuntloc.ui.components.reveal
import androidx.compose.ui.graphics.Color
import dev.stuntloc.ui.theme.ReadoutStyle
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.UnitStyle

/**
 * The warning (DESIGN.md §6.2 as revised in §6.9): one screen, readable at a glance, accept available at once.
 *
 * The first version made the user scroll to the bottom before the button enabled; on the device that read as
 * long and obstructive, and forced scrolling only makes people skim faster. What has to land is one fact — the
 * sticker cannot be removed — so the page now says exactly that and lets go.
 */
@Composable
fun WelcomeScreen(onAccept: () -> Unit, onTech: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(StuntColors.Background)) {
        // Hazard band: the one place stripes are used.
        Spacer(Modifier.fillMaxWidth().height(14.dp).hazardStripes())

        Column(Modifier.weight(1f).padding(horizontal = 24.dp, vertical = 28.dp)) {
            ScrambleText("NOTICE // READ FIRST", style = UnitStyle, color = StuntColors.Brand)
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.warn_headline),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                color = StuntColors.TextPrimary,
                modifier = Modifier.reveal(0),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.warn_short),
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                color = StuntColors.TextPrimary,
                modifier = Modifier.reveal(1),
            )
            Spacer(Modifier.height(22.dp))

            EfPanel(index = "!!", code = "SPEC // INGREDIENTS", title = stringResource(R.string.warn_label_title), order = 2) {
                LabelRow(stringResource(R.string.warn_label_1), "100%")
                LabelRow(stringResource(R.string.warn_label_2), "0%")
                LabelRow(stringResource(R.string.warn_label_3), "0%")
                LabelRow(stringResource(R.string.warn_label_4), stringResource(R.string.warn_label_over), StuntColors.Content)
            }

            Spacer(Modifier.height(18.dp))
            Column(Modifier.reveal(3)) {
                Text(stringResource(R.string.warn_good_for), style = MaterialTheme.typography.bodyMedium, color = StuntColors.Running)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.warn_bad_for), style = MaterialTheme.typography.bodyMedium, color = StuntColors.Pending)
            }
        }

        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            EfButton(stringResource(R.string.warn_accept), onAccept, style = EfButtonStyle.Primary)
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.tech_details),
                style = UnitStyle,
                color = StuntColors.TextSecondary,
                modifier = Modifier.clickable(onClick = onTech).padding(10.dp),
            )
        }
    }
}

@Composable
private fun LabelRow(name: String, value: String, valueColor: Color = StuntColors.TextPrimary) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = StuntColors.TextPrimary, modifier = Modifier.weight(1f))
        Text(value, style = ReadoutStyle, color = valueColor)
    }
}
