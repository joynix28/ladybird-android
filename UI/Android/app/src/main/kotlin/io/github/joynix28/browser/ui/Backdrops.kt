package io.github.joynix28.browser.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import io.github.joynix28.browser.settings.Backdrop
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Colors behind what is on a page of the browser, which move slowly unless the user asked the system for less motion. */
@Composable
fun BackdropCanvas(backdrop: Backdrop, modifier: Modifier = Modifier, isAnimated: Boolean = true) {
    if (backdrop == Backdrop.Plain) return
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val moves = isAnimated && remember(context) { areAnimationsOn(context) }
    val turn = if (moves) {
        val transition = rememberInfiniteTransition(label = "backdrop")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = InfiniteRepeatableSpec(tween(TURN_IN_MILLISECONDS, easing = LinearEasing), RepeatMode.Restart),
            label = "turn",
        )
        value
    } else {
        0.15f
    }
    Canvas(modifier) {
        when (backdrop) {
            Backdrop.Plain -> {}
            Backdrop.Glow -> drawGlow(colors.primaryContainer, turn)
            Backdrop.Aurora -> drawAurora(colors.primary, colors.tertiary, turn)
            Backdrop.Mesh -> drawMesh(listOf(colors.primary, colors.tertiary, colors.secondary, colors.primaryContainer), turn)
        }
    }
}

private const val TURN_IN_MILLISECONDS = 40_000

private fun areAnimationsOn(context: Context): Boolean =
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) > 0f

/** A position on a circle around ([x], [y]), which are parts of the size of the canvas. */
private fun DrawScope.around(x: Float, y: Float, radius: Float, turn: Float): Offset {
    val angle = turn * 2 * PI.toFloat()
    return Offset(size.width * (x + radius * cos(angle)), size.height * (y + radius * sin(angle)))
}

private fun DrawScope.drawBlob(color: Color, center: Offset, radius: Float) = drawCircle(
    Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius),
    radius,
    center,
)

private fun DrawScope.drawGlow(color: Color, turn: Float) =
    drawBlob(color.copy(alpha = 0.9f), around(0.5f, 0.1f, 0.08f, turn), size.maxDimension * 0.55f)

private fun DrawScope.drawAurora(first: Color, second: Color, turn: Float) {
    drawBlob(first.copy(alpha = 0.32f), around(0.15f, 0.12f, 0.12f, turn), size.maxDimension * 0.5f)
    drawBlob(second.copy(alpha = 0.26f), around(0.9f, 0.3f, 0.1f, turn + 0.4f), size.maxDimension * 0.45f)
    drawBlob(first.copy(alpha = 0.16f), around(0.5f, 0.9f, 0.14f, turn + 0.7f), size.maxDimension * 0.5f)
}

private fun DrawScope.drawMesh(colors: List<Color>, turn: Float) {
    val places = listOf(0.1f to 0.1f, 0.95f to 0.2f, 0.1f to 0.75f, 0.9f to 0.95f)
    places.forEachIndexed { index, (x, y) ->
        drawBlob(colors[index].copy(alpha = 0.34f), around(x, y, 0.1f, turn + index * 0.25f), size.maxDimension * 0.42f)
    }
}
