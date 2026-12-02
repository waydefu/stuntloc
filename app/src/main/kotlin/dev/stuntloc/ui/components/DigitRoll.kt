package dev.stuntloc.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/**
 * Rolls each character independently when it changes, so a coordinate updating reads as a mechanical counter
 * rather than text being replaced.
 *
 * One [AnimatedContent] per character position. There is no dedicated number API in Compose; the official
 * counter example is exactly this, and the content lambda must use the value it is handed because that value is
 * the key.
 *
 * Caller's job: keep the string length stable. Coordinates are formatted to a fixed six decimals precisely so the
 * composition structure here does not churn — a varying length would recreate these children on every change and
 * animate nothing.
 */
@Composable
fun DigitRoll(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier) {
        text.forEachIndexed { index, _ ->
            AnimatedContent(
                targetState = text[index],
                transitionSpec = {
                    val up = targetState > initialState
                    val enter = slideInVertically { h -> if (up) h else -h } + fadeIn()
                    val exit = slideOutVertically { h -> if (up) -h else h } + fadeOut()
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "digit$index",
            ) { character ->
                Text(character.toString(), style = style, color = color)
            }
        }
    }
}
