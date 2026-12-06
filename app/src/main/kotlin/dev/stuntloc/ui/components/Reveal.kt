package dev.stuntloc.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.stuntloc.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

/** Duration of one panel's wipe. */
const val REVEAL_MS = 280

/** Gap between consecutive panels on the same screen. */
const val REVEAL_STAGGER_MS = 60

/**
 * Wipes the content in from the left while it slides 12dp into place (DESIGN.md §6.9).
 *
 * Finite, plays once when the element enters composition. The progress is read only inside graphicsLayer and
 * the draw lambda, so the wipe invalidates drawing, never composition (§6.8 rule one).
 *
 * @param order position among the panels revealed together on one screen; each step adds [REVEAL_STAGGER_MS].
 */
@Composable
fun Modifier.reveal(order: Int = 0): Modifier {
    val reducedMotion = rememberReducedMotion()
    var settled by remember { mutableStateOf(false) }
    // Shown without motion counts as revealed: turning animations back on must not replay the wipe.
    if (reducedMotion) settled = true
    if (settled) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(order * REVEAL_STAGGER_MS.toLong())
        progress.animateTo(1f, tween(REVEAL_MS, easing = FastOutSlowInEasing))
        settled = true
    }
    return this
        .graphicsLayer {
            translationX = (1f - progress.value) * 12.dp.toPx()
            alpha = 0.25f + 0.75f * progress.value
        }
        .drawWithContent {
            clipRect(right = size.width * progress.value) { this@drawWithContent.drawContent() }
        }
}
