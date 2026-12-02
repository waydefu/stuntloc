package dev.stuntloc.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * The animation values, and the rule that governs them: **animation is instrumentation, not decoration.**
 *
 * Every value here exists only while the pusher is actually running. Stop pushing and the screen goes still, so a
 * glance at whether anything is moving answers "is it running" without reading a word. That is the same reasoning
 * as drawing the mock flag as a green light rather than a red warning: the interface is an instrument.
 *
 * Two hard rules from DESIGN.md §6.8, both of which cost a frame-by-frame recomposition if broken:
 *
 *   1. Never read these values in a composable body. [RunningMotion] hands out `State<Float>`, not floats, so the
 *      read has to happen inside a draw lambda or `graphicsLayer {}`. Doing
 *      `val a by ...animateFloat(); Modifier.rotate(a)` recomposes the whole composable every frame.
 *   2. Never read them in a `drawWithCache` build block — that invalidates the cache every frame and makes the
 *      cache pointless. Read them in `onDrawBehind`.
 *
 * All three animations share one [rememberInfiniteTransition] rather than starting their own.
 */
object StuntMotion {
    /** One full turn of the status card's sweep-gradient border. */
    const val BORDER_SWEEP_MS = 3_000

    /** Status light breathing. Reverses, so the value is continuous. */
    const val GLOW_BREATH_MS = 1_800

    /** Scanline travelling down the background grid. */
    const val SCANLINE_MS = 6_000
}

/**
 * The running animation values. Held as [State] on purpose — see rule 1 above.
 *
 * @property sweep border rotation, 0f..360f
 * @property glow status-light intensity, 0.35f..1f
 * @property scanline vertical position as a fraction of height, 0f..1f
 */
class RunningMotion(
    val sweep: State<Float>,
    val glow: State<Float>,
    val scanline: State<Float>,
)

/**
 * Returns the running animations, or `null` when nothing should be moving.
 *
 * `null` is returned when the pusher is stopped, and also when the screen is not RESUMED. The second case matters
 * more than it looks: this app's normal use is a long background push, and three infinite animations spinning
 * behind a dark screen would be unacceptable. AOSP pauses the frame clock on `ON_STOP`, which would probably
 * handle it, but that is a commit message rather than documented behaviour and it says nothing about a screen that
 * goes off without the activity stopping — so the animations are removed from composition outright, which is the
 * one mechanism the Compose docs do guarantee stops an `InfiniteTransition`.
 *
 * Callers branch on null: `motion?.let { ... } ?: drawStaticBorder()`.
 */
@Composable
fun rememberRunningMotion(running: Boolean): RunningMotion? {
    if (!running || !rememberIsResumed()) return null

    val transition = rememberInfiniteTransition(label = "running")

    val sweep = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(StuntMotion.BORDER_SWEEP_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep",
    )

    val glow = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(StuntMotion.GLOW_BREATH_MS),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow",
    )

    val scanline = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(StuntMotion.SCANLINE_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "scanline",
    )

    return remember(transition) { RunningMotion(sweep, glow, scanline) }
}

/** True while the host lifecycle is at least RESUMED. */
@Composable
private fun rememberIsResumed(): Boolean {
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) {
        mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return resumed
}
