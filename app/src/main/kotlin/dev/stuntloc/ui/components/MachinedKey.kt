package dev.stuntloc.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.stuntloc.R
import dev.stuntloc.ui.theme.GlowLevel
import dev.stuntloc.ui.theme.LocalGlowLevel
import dev.stuntloc.ui.theme.StuntColors
import dev.stuntloc.ui.theme.rememberReducedMotion
import kotlin.math.ceil

/** What a key of the bottom row stands for; its height and its light say the same without the colour. */
internal enum class KeyLook {
    /** Opens a page: a raised dark cap, amber light around it. */
    Menu,

    /** The main action: the whole cap glows, and it stands highest. */
    Action,

    /** Something is running and this stops it: the cap is latched in, red light around it. */
    Stop,

    /** Cannot be pressed now: half way, no light. */
    Off,
}

/** Height of the cap over its housing in dp, at rest and under a finger. */
internal fun keyTravel(look: KeyLook, pressed: Boolean): Float = when (look) {
    KeyLook.Menu -> if (pressed) 0.8f else 6f
    KeyLook.Action -> if (pressed) 0.8f else 7f
    KeyLook.Stop -> if (pressed) -2f else -0.6f
    KeyLook.Off -> 2.5f
}

internal fun keyAccent(look: KeyLook): Color = when (look) {
    KeyLook.Menu, KeyLook.Action -> StuntColors.Brand
    KeyLook.Stop -> StuntColors.Failed
    KeyLook.Off -> StuntColors.Idle
}

/** Light in the gap: none without power, more under a finger. */
internal fun keyLight(look: KeyLook, pressed: Boolean): Float = if (look == KeyLook.Off) 0f else if (pressed) 1.6f else 1f

/** Where a key is right now. Read the states only while drawing (DESIGN.md §6.8). */
@Stable
internal class KeyPose(
    val look: KeyLook,
    val pressed: Boolean,
    /** Null below Android 13, or if the shader does not compile there: the key is then the flat neon one. */
    val shader: Any?,
    val travel: State<Float>,
    val light: State<Float>,
    val lit: State<Float>,
    val accent: State<Color>,
)

@Composable
internal fun rememberKeyPose(look: KeyLook, pressed: Boolean): KeyPose {
    val still = rememberReducedMotion()
    val press: AnimationSpec<Float> = if (still) snap() else spring(dampingRatio = 0.62f, stiffness = if (pressed) 2600f else 900f)
    val fade: AnimationSpec<Float> = if (still) snap() else tween(FADE_MS)
    val travel = animateFloatAsState(keyTravel(look, pressed), press, label = "key travel")
    val light = animateFloatAsState(keyLight(look, pressed), fade, label = "key light")
    val lit = animateFloatAsState(if (look == KeyLook.Action) 1f else 0f, fade, label = "key lit")
    val accent = animateColorAsState(keyAccent(look), if (still) snap() else tween(FADE_MS), label = "key accent")
    val resources = LocalContext.current.resources
    val shader = remember(resources) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null
        else keyShader { resources.openRawResource(R.raw.key).bufferedReader().use { it.readText() } }
    }
    return remember(look, pressed, shader, travel, light, lit, accent) { KeyPose(look, pressed, shader, travel, light, lit, accent) }
}

/**
 * The body of a key, clipped to [shape] for what follows. On Android 13 and later a machined cap in a housing with light in
 * the gap between them (res/raw/key.agsl), kept as a picture and drawn again only while the key moves; before that, and
 * without the shader, the flat neon key of v4.
 */
@Composable
internal fun Modifier.machinedKey(pose: KeyPose, shape: CutCornerShape): Modifier {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && pose.shader is RuntimeShader) {
        val halo = LocalGlowLevel.current == GlowLevel.Standard
        // Remembered: a new drawWithCache would throw the picture away with every push, which recomposes the main key.
        return then(remember(pose, shape, halo) { Modifier.solidKey(pose, pose.shader, shape, halo) }).clip(shape)
    }
    val accent = keyAccent(pose.look)
    val lit = pose.look == KeyLook.Action
    return (if (lit) neonFill(accent, shape) else neonOutline(accent, shape, if (pose.look == KeyLook.Menu) 1.5.dp else 2.dp))
        .clip(shape)
        .then(if (lit) Modifier else Modifier.background(StuntColors.Surface.copy(alpha = 0.92f)))
        .drawWithContent {
            drawContent()
            if (pose.pressed) drawRect(if (lit) Color(0x33000000) else accent.copy(alpha = 0.17f))
        }
}

/** Keeps a label on the cap while the cap moves. Put it last, around the label. */
internal fun Modifier.onCap(pose: KeyPose): Modifier =
    if (pose.shader == null) this else graphicsLayer { translationY = -LEAN * pose.travel.value * density }

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun Modifier.solidKey(pose: KeyPose, shader: RuntimeShader, shape: CutCornerShape, halo: Boolean): Modifier = drawWithCache {
    val margin = ceil(KEY_MARGIN.toPx())
    val canvas = Size(ceil(size.width) + 2 * margin, ceil(size.height) + 2 * margin)
    // An offscreen layer: the map moves behind the keys every second, and must not run the shader again.
    val picture = obtainGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
    // Read here, not in the recording: this is what draws the key again while it moves.
    val accent = pose.accent.value.convert(ColorSpaces.LinearSrgb)
    val travel = pose.travel.value
    val lit = pose.lit.value
    val light = pose.light.value
    val key = size
    val top = shape.topStart.toPx(key, this) / density
    val bottom = shape.bottomStart.toPx(key, this) / density
    picture.record(this, layoutDirection, IntSize(canvas.width.toInt(), canvas.height.toInt())) {
        // One shader for all keys, and each drawing takes a copy of its values. They are set in here because the system runs
        // this block again on its own after the app was away, when the shader holds another key's values.
        shader.setFloatUniform("uRes", canvas.width, canvas.height)
        shader.setFloatUniform("uDp", density)
        shader.setFloatUniform("uHalf", key.width / density / 2, key.height / density / 2)
        shader.setFloatUniform("uCut", top, bottom)
        shader.setFloatUniform("uTravel", travel)
        shader.setFloatUniform("uLit", lit)
        shader.setFloatUniform("uGap", light)
        shader.setFloatUniform("uHalo", if (halo) 1f else 0f)
        shader.setFloatUniform("uAccent", accent.red, accent.green, accent.blue)
        drawRect(ShaderBrush(shader), Offset.Zero, canvas)
    }
    onDrawBehind { translate(-margin, -margin) { drawLayer(picture) } }
}

private var compiled: Any? = null

/** Compiled once for all keys; only the main thread draws. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun keyShader(source: () -> String): RuntimeShader? {
    (compiled as? RuntimeShader)?.let { return it }
    return try {
        RuntimeShader(source()).also { compiled = it }
    } catch (_: IllegalArgumentException) {
        null
    }
}

/** The same as in key.agsl. */
private const val LEAN = 0.50f
private const val FADE_MS = 160

/** Room around the housing for its glow and shadow. */
internal val KEY_MARGIN = 13.dp
