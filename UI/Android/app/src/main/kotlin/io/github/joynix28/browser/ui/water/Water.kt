package io.github.joynix28.browser.ui.water

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.RuntimeShader
import android.os.Build
import android.os.PowerManager
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.Water
import io.github.joynix28.browser.ui.theme.LocalIsPrivate
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.theme.WaterColors
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.sin

/** For water that goes on below whatever it is in. */
const val NO_SHORE = 3f

/** What moves in the water. */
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

/**
 * A lagoon from above, with the light of the sun on its ground. Once in a while, a manta ray swims by.
 *
 * @param shore where the ground comes out of the water, from 0 at the top to 1 at the bottom.
 * @param ground the color of that ground, which is that of what is below the water.
 */
@Composable
fun WaterSurface(
    modifier: Modifier = Modifier,
    state: WaterState = rememberWaterState(),
    shore: Float = NO_SHORE,
    ground: Color = MaterialTheme.colorScheme.surface,
    hasRay: Boolean = true,
) {
    val colors = LocalWater.current
    val look = LocalLook.current
    val context = LocalContext.current
    var size by remember { mutableStateOf(Size(1f, 1f)) }
    val isMoving = look.isWaterMoving && remember(context) { canMove(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(isMoving, hasRay, lifecycle) {
        if (!isMoving) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                // NB: This is slower than the screen on purpose, which can rest in between.
                val wait = if (state.ripple == null) CALM_FRAME else QUICK_FRAME
                delay(wait)
                state.advance(wait / 1000f, size.height / size.width, hasRay)
            }
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val painter = rememberWaterPainter()
        Canvas(modifier) {
            size = this.size
            painter.draw(this, state, colors, ground, shore)
        }
    } else {
        val picture = painterResource(if (LocalIsPrivate.current) R.drawable.water_abyss else look.water.picture)
        val hasPicture = look.water != Water.Wallpaper && look.water != Water.Custom || LocalIsPrivate.current
        Canvas(modifier) { drawStillWater(picture.takeIf { hasPicture }, colors, ground, shore) }
    }
}

private const val CALM_FRAME = 30L
private const val QUICK_FRAME = 16L

/** Whether the user and the battery are fine with things that move by themselves. */
private fun canMove(context: Context): Boolean =
    ValueAnimator.areAnimatorsEnabled() && !context.getSystemService(PowerManager::class.java).isPowerSaveMode

/** What the water looks like where it cannot move. */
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

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun rememberWaterPainter(): WaterPainter {
    val resources = LocalResources.current
    return remember(resources) { WaterPainter(resources.openRawResource(R.raw.water).bufferedReader().use { it.readText() }) }
}

/** Has the graphics chip paint the water, with the program in res/raw/water.agsl. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class WaterPainter(program: String) {
    private val shader = RuntimeShader(program).apply { setInputShader("rayMask", RayShape.mask()) }
    private val brush = ShaderBrush(shader)

    fun draw(scope: DrawScope, state: WaterState, colors: WaterColors, ground: Color, shore: Float) {
        shader.setFloatUniform("size", scope.size.width, scope.size.height)
        shader.setFloatUniform("time", state.time)
        shader.setFloatUniform("shore", shore)
        shader.setFloatUniform("night", if (colors.isNight) 1f else 0f)
        shader.setFloatUniform("density", scope.density)
        shader.setFloatUniform("tilt", 0f, 0f)
        val ripple = state.ripple
        shader.setFloatUniform("touch", ripple?.first?.x ?: 0f, ripple?.first?.y ?: 0f, ripple?.second ?: -1f)
        val ray = state.ray
        shader.setFloatUniform("ray", ray?.center?.x ?: 0f, ray?.center?.y ?: 0f, ray?.angle ?: 0f)
        shader.setFloatUniform("rayShape", ray?.size ?: 0f, ray?.spread ?: 1f)
        shader.setColorUniform("deep", colors.deep.toArgb())
        shader.setColorUniform("middle", colors.middle.toArgb())
        shader.setColorUniform("shallow", colors.shallow.toArgb())
        shader.setColorUniform("sand", ground.toArgb())
        // Foam is white in the sun, and only a little lighter than the ground in the dark.
        val isDark = ground.luminance() < 0.4f
        shader.setColorUniform("spray", (if (isDark) colors.shallow.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.92f)).toArgb())
        scope.drawRect(brush)
    }
}

/** The water of versions of Android that cannot run the program. */
private fun DrawScope.drawStillWater(picture: Painter?, colors: WaterColors, ground: Color, shore: Float) {
    drawRect(Brush.verticalGradient(listOf(colors.deep, colors.middle, colors.shallow), endY = size.height * shore.coerceAtMost(1.2f)))
    if (picture != null) {
        val side = max(size.width, size.height)
        with(picture) { draw(Size(side, side)) }
    }
    if (shore >= 1f) return
    val line = Path().apply {
        moveTo(0f, size.height)
        for (step in 0..SHORE_STEPS) {
            val x = step / SHORE_STEPS.toFloat()
            lineTo(x * size.width, size.height * (shore + 0.022f * sin(x * 6.4f + 0.6f) + 0.010f * sin(x * 13f)))
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(line, ground)
}

private const val SHORE_STEPS = 48
