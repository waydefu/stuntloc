package dev.stuntloc.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import dev.stuntloc.ui.theme.rememberReducedMotion
import kotlin.random.Random
import kotlinx.coroutines.delay

private const val GLYPHS = "ABCDEFGHJKLMNPQRSTUVWXYZ0123456789#/<>"

/**
 * "Decodes" a short Latin code: characters flicker through random glyphs and settle left to right
 * (DESIGN.md §6.9). For labels such as `STATUS // MOCK FEED`, not for prose.
 *
 * This recomposes once per frame — acceptable only because it is short (~350 ms) and finite; it is not one of
 * the state-bound infinite animations §6.8 governs. Spaces and separators stay put so the layout never jumps.
 */
@Composable
fun ScrambleText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    durationMs: Int = 350,
    delayMs: Int = 0,
) {
    val reducedMotion = rememberReducedMotion()
    val instant = reducedMotion || durationMs <= 0
    var shown by remember(text, instant) {
        mutableStateOf(if (instant) text else scrambled(text, 0f))
    }
    LaunchedEffect(text, instant, durationMs, delayMs) {
        if (instant) {
            shown = text
            return@LaunchedEffect
        }
        if (delayMs > 0) delay(delayMs.toLong())
        val start = withFrameMillis { it }
        while (true) {
            val f = ((withFrameMillis { it } - start) / durationMs.toFloat()).coerceIn(0f, 1f)
            shown = scrambled(text, f)
            if (f >= 1f) break
        }
    }
    Text(
        text = if (instant) text else shown,
        style = style,
        color = color,
        modifier = modifier.clearAndSetSemantics { contentDescription = text },
        maxLines = 1,
    )
}

private fun scrambled(text: String, settled: Float): String {
    val fixed = (text.length * settled).toInt()
    return buildString(text.length) {
        text.forEachIndexed { i, ch ->
            append(if (i < fixed || !ch.isLetterOrDigit()) ch else GLYPHS[Random.nextInt(GLYPHS.length)])
        }
    }
}
