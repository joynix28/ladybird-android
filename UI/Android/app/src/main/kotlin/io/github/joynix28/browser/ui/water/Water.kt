// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.water

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.RuntimeShader
import android.os.PowerManager
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.Corners
import io.github.joynix28.browser.settings.Water
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.theme.WaterColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Where the water ends, and the ground begins. */
@Immutable
data class Shore(
    /** From 0 at the top to 1 at the bottom. */
    val line: Float,
    /** Whether the water is below the line, rather than above it. */
    val isAbove: Boolean = false,
) {
    companion object {
        /** Just above the screen, so that the water is light at the top and deep at the bottom. */
        val AboveAll = Shore(-0.16f, isAbove = true)

        /** So far above the screen that little light gets down there. */
        val FarAbove = Shore(-0.62f, isAbove = true)

        /** So far below the screen that the water goes on below whatever it is in. */
        val FarBelow = Shore(3f)
    }
}

/** What moves in the water, and what lies on it. */
@Stable
class WaterState {
    /** How long the water has been moving, in seconds. */
    var time by mutableFloatStateOf(START)
        private set

    var ray by mutableStateOf<RayPosition?>(null)
        private set

    private var touchedAt by mutableStateOf<Offset?>(null)
    private var touchTime = 0f
    private val journey = RayJourney()
    private var surface: LayoutCoordinates? = null
    private val places = mutableStateMapOf<Any, Rect>()

    /** Where drops lie on the water, in its pixels. */
    val drops: Collection<Rect> get() = places.values

    /** Sends a ring over the water, from a place that is given in widths of the water. */
    fun touch(at: Offset) {
        touchedAt = at
        touchTime = time
    }

    /** Where the water was touched, and how long ago, or null if it is calm again. */
    val ripple: Pair<Offset, Float>? get() = touchedAt?.let { it to time - touchTime }

    /** @param height how high the water is, in widths of it. */
    internal fun advance(seconds: Float, height: Float, hasRay: Boolean) {
        time += seconds
        ray = if (hasRay) journey.at(time, height) else null
        if (time - touchTime > RIPPLE_DURATION) touchedAt = null
    }

    internal fun setSurface(coordinates: LayoutCoordinates) {
        surface = coordinates
    }

    internal fun setDrop(key: Any, coordinates: LayoutCoordinates?) {
        val surface = surface?.takeIf { it.isAttached }
        val place = coordinates?.takeIf { it.isAttached }?.let { surface?.localBoundingBoxOf(it, clipBounds = false) }
        if (place != null) places[key] = place else places -= key
    }

    private companion object {
        /** NB: The light has found its form by then. */
        const val START = 8f
        const val RIPPLE_DURATION = 1.9f
    }
}

@Composable
fun rememberWaterState(): WaterState = remember { WaterState() }

/** Has the water show where a finger comes down, without keeping the finger from anything else. */
fun Modifier.ripplesIn(state: WaterState): Modifier = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        state.touch(down.position / size.width.coerceAtLeast(1).toFloat())
    }
}

/** Has this be a drop on the water, which bends the light behind it. There can be two of them at a time. */
@Composable
fun Modifier.dropOn(state: WaterState): Modifier {
    val key = remember { Any() }
    DisposableEffect(state) { onDispose { state.setDrop(key, null) } }
    return onGloballyPositioned { state.setDrop(key, it) }
}

/**
 * A lagoon from above, with the light of the sun on its ground. Once in a while, a manta ray swims by.
 *
 * @param ground the color of what comes out of the water, which is that of what is next to it, or transparent to show what is behind.
 * @param light how strong the light is. Less of it makes what is on the water easier to read.
 */
@Composable
fun WaterSurface(
    modifier: Modifier = Modifier,
    state: WaterState = rememberWaterState(),
    shore: () -> Shore = { Shore.FarBelow },
    ground: Color = MaterialTheme.colorScheme.surface,
    light: Float = 1f,
    hasRay: Boolean = true,
) {
    val colors = LocalWater.current
    val look = LocalLook.current
    val context = LocalContext.current
    var size by remember { mutableStateOf(Size(1f, 1f)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(look.isWaterMoving, hasRay, lifecycle) {
        if (!look.isWaterMoving) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (!canMove(context)) {
                    delay(TIME_TO_REST)
                    continue
                }
                repeat(FRAMES_BETWEEN_CHECKS) {
                    // NB: This is slower than the screen on purpose, which can rest in between.
                    val wait = if (state.ripple == null) CALM_FRAME else QUICK_FRAME
                    delay(wait)
                    state.advance(wait / 1000f, size.height / size.width, hasRay)
                }
            }
        }
    }
    val painter = rememberWaterPainter()
    val layer = rememberGraphicsLayer()
    val corner = with(LocalDensity.current) { if (look.corners == Corners.Square) 4.dp.toPx() else ROUND.toPx() }
    Canvas(modifier.onGloballyPositioned(state::setSurface)) {
        size = this.size
        // The water is soft, so nobody misses the pixels that the graphics chip does not have to paint.
        val scale = (FINEST_DENSITY / density).coerceAtMost(1f)
        val painted = IntSize((size.width * scale).roundToInt().coerceAtLeast(1), (size.height * scale).roundToInt().coerceAtLeast(1))
        painter.prepare(state, colors, ground, shore(), light, Size(painted.width.toFloat(), painted.height.toFloat()), density * scale, scale, corner)
        layer.compositingStrategy = CompositingStrategy.Offscreen
        layer.record(size = painted) { drawRect(painter.brush) }
        scale(size.width / painted.width, size.height / painted.height, Offset.Zero) { drawLayer(layer) }
    }
}

private const val CALM_FRAME = 30L
private const val QUICK_FRAME = 16L
private const val FRAMES_BETWEEN_CHECKS = 120
private const val TIME_TO_REST = 4_000L
private const val FINEST_DENSITY = 2f
private val ROUND = 30.dp

/** Whether the user, the battery and the heat of the device are fine with things that move by themselves. */
private fun canMove(context: Context): Boolean {
    val power = context.getSystemService(PowerManager::class.java)
    return ValueAnimator.areAnimatorsEnabled() && !power.isPowerSaveMode && power.currentThermalStatus < PowerManager.THERMAL_STATUS_MODERATE
}

/** A small picture of the water, for where there are several to choose from. */
@get:DrawableRes
val Water.picture: Int
    get() = when (this) {
        Water.Lagoon, Water.Wallpaper, Water.Custom -> R.drawable.water_lagoon
        Water.Coral -> R.drawable.water_coral
        Water.Dusk -> R.drawable.water_dusk
        Water.Mangrove -> R.drawable.water_mangrove
        Water.Glacier -> R.drawable.water_glacier
        Water.Abyss -> R.drawable.water_abyss
    }

@Composable
private fun rememberWaterPainter(): WaterPainter {
    val resources = LocalResources.current
    return remember(resources) { WaterPainter(resources.openRawResource(R.raw.water).bufferedReader().use { it.readText() }) }
}

/** Has the graphics chip paint the water, with the program in res/raw/water.agsl. */
private class WaterPainter(program: String) {
    private val shader = RuntimeShader(program).apply { setInputShader("rayMask", RayShape.mask()) }
    val brush = ShaderBrush(shader)

    /** @param scale how large a pixel of the screen is in what is painted. */
    fun prepare(
        state: WaterState,
        colors: WaterColors,
        ground: Color,
        shore: Shore,
        light: Float,
        size: Size,
        density: Float,
        scale: Float,
        corner: Float,
    ) {
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("time", state.time)
        shader.setFloatUniform("shore", shore.line, if (shore.isAbove) -1f else 1f)
        shader.setFloatUniform("light", light)
        shader.setFloatUniform("night", if (colors.isNight) 1f else 0f)
        shader.setFloatUniform("density", density)
        val ripple = state.ripple
        shader.setFloatUniform("touch", ripple?.first?.x ?: 0f, ripple?.first?.y ?: 0f, ripple?.second ?: -1f)
        val ray = state.ray
        shader.setFloatUniform("ray", ray?.center?.x ?: 0f, ray?.center?.y ?: 0f, ray?.angle ?: 0f)
        shader.setFloatUniform("rayShape", ray?.size ?: 0f, ray?.spread ?: 1f)
        val drops = state.drops.take(MAXIMUM_DROPS).flatMap { listOf(it.left, it.top, it.right, it.bottom) }.map { it * scale }
        shader.setFloatUniform("drops", FloatArray(4 * MAXIMUM_DROPS) { drops.getOrElse(it) { 0f } })
        shader.setFloatUniform("corner", corner * scale)
        shader.setColorUniform("deep", colors.deep.toArgb())
        shader.setColorUniform("middle", colors.middle.toArgb())
        shader.setColorUniform("shallow", colors.shallow.toArgb())
        shader.setColorUniform("sand", ground.toArgb())
        // Foam is white in the sun, and only a little lighter than the ground in the dark.
        val isDark = ground.alpha > 0f && ground.luminance() < 0.4f
        shader.setColorUniform("spray", (if (isDark) colors.shallow.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.92f)).toArgb())
    }

    private companion object {
        const val MAXIMUM_DROPS = 2
    }
}
