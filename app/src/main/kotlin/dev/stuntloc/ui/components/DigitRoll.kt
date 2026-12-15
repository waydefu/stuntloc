package dev.stuntloc.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import dev.stuntloc.ui.theme.rememberReducedMotion

internal data class DigitSlot(
    val slotKey: Int,
    val char: Char,
    val isNumeric: Boolean,
)

/**
 * Assigns stable right-aligned slot keys so integer digit growth (`9.999999 -> 10.000000`) or sign flips
 * (`0.100000 -> -0.100000`) never shift the decimal point or fractional digit slots (STL-35).
 */
internal fun digitRollSlots(text: String): List<DigitSlot> =
    text.mapIndexed { index, ch ->
        DigitSlot(
            slotKey = text.length - 1 - index,
            char = ch,
            isNumeric = ch.isDigit(),
        )
    }

/**
 * Rolls each numeric digit independently when it changes, so a coordinate updating reads as a mechanical counter
 * rather than text being replaced.
 */
@Composable
fun DigitRoll(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    /** False when a parent reads the value out as a whole (a coordinate split over two rolls, issue #39). */
    describe: Boolean = true,
) {
    val tabularStyle = style.copy(fontFeatureSettings = "tnum")
    val reducedMotion = rememberReducedMotion()
    val semanticsModifier = modifier.clearAndSetSemantics { if (describe) contentDescription = text }

    if (reducedMotion) {
        Text(
            text = text,
            style = tabularStyle,
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = semanticsModifier,
        )
        return
    }

    Row(semanticsModifier) {
        digitRollSlots(text).forEach { slot ->
            key(slot.slotKey) {
                AnimatedContent(
                    targetState = slot.char,
                    transitionSpec = {
                        if (targetState.isDigit() && initialState.isDigit()) {
                            val up = targetState > initialState
                            val enter = slideInVertically { h -> if (up) h else -h } + fadeIn()
                            val exit = slideOutVertically { h -> if (up) -h else h } + fadeOut()
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        } else {
                            (fadeIn(tween(90)) togetherWith fadeOut(tween(90))).using(SizeTransform(clip = false))
                        }
                    },
                    label = "digit_${slot.slotKey}",
                ) { character ->
                    Text(
                        text = character.toString(),
                        style = tabularStyle,
                        color = color,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
