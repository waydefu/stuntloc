package dev.stuntloc.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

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
 * Every infinite animation shares one [rememberInfiniteTransition] rather than starting their own.
 */
object StuntMotion {
    /** Status light breathing. Reverses, so the value is continuous. */
    const val GLOW_BREATH_MS = 1_800
}

/**
 * The running animation values. Held as [State] on purpose — see rule 1 above. The clock ring is not here: it is
 * driven by the wall clock and the push count, not by a loop (HomeScreen).
 *
 * @property glow status-light intensity, 0.35f..1f
 */
class RunningMotion(
    val glow: State<Float>,
)

/**
 * Returns the running animations, or `null` when nothing should be moving.
 *
 * `null` is returned when the pusher is stopped, and also when the screen is not RESUMED. The second case matters
 * more than it looks: this app's normal use is a long background push, and infinite animations spinning
 * behind a dark screen would be unacceptable. AOSP pauses the frame clock on `ON_STOP`, which would probably
 * handle it, but that is a commit message rather than documented behaviour and it says nothing about a screen that
 * goes off without the activity stopping — so the animations are removed from composition outright, which is the
 * one mechanism the Compose docs do guarantee stops an `InfiniteTransition`.
 *
 * Callers branch on null: `motion?.let { ... } ?: drawStaticBorder()`.
 */
@Composable
fun rememberRunningMotion(running: Boolean): RunningMotion? {
    if (!running || !rememberIsResumed() || rememberReducedMotion()) return null

    val transition = rememberInfiniteTransition(label = "running")

    val glow = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(StuntMotion.GLOW_BREATH_MS),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glow",
    )

    return remember(transition) { RunningMotion(glow) }
}

/** True while the host lifecycle is at least RESUMED. */
@Composable
internal fun rememberIsResumed(): Boolean {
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

internal fun isReducedMotionScale(scale: Float): Boolean =
    !scale.isFinite() || scale <= 0f

/**
 * The reduced-motion flag, observed once by [StuntLocTheme] and shared with every caller of
 * [rememberReducedMotion]; null outside the theme (then each caller observes the setting itself).
 */
val LocalReducedMotion = staticCompositionLocalOf<Boolean?> { null }

/** Whether animations are off. Inside [StuntLocTheme] this is one shared settings observer, not one per caller. */
@Composable
fun rememberReducedMotion(): Boolean = LocalReducedMotion.current ?: observeReducedMotion()

/** Reads `ANIMATOR_DURATION_SCALE` and follows live changes; registers one system settings observer. */
@Composable
internal fun observeReducedMotion(): Boolean {
    val context = LocalContext.current
    val resumed = rememberIsResumed()
    var reduced by remember(context) { mutableStateOf(readReducedMotion(context)) }
    LaunchedEffect(context, resumed) {
        if (resumed) {
            reduced = readReducedMotion(context)
        }
    }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = readReducedMotion(context)
            }
        }
        val registered = runCatching {
            val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
            if (uri != null) {
                resolver.registerContentObserver(uri, false, observer)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        onDispose {
            if (registered) {
                runCatching { resolver.unregisterContentObserver(observer) }
            }
        }
    }
    return reduced
}

private fun readReducedMotion(context: Context): Boolean = runCatching {
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    isReducedMotionScale(scale)
}.getOrDefault(false)

/**
 * Independent 1-second monotonic ticker ([SystemClock.elapsedRealtime]) active only while [active] and RESUMED.
 */
@Composable
internal fun rememberMonotonicElapsedMs(active: Boolean): State<Long> {
    val resumed = rememberIsResumed()
    val nowMs = remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(active, resumed) {
        nowMs.longValue = SystemClock.elapsedRealtime()
        if (active && resumed) {
            while (true) {
                delay(1_000L)
                nowMs.longValue = SystemClock.elapsedRealtime()
            }
        }
    }
    return nowMs
}
