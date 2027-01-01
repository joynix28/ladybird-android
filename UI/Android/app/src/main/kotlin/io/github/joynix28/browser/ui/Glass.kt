package io.github.joynix28.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

val ColorScheme.isDark: Boolean get() = surface.luminance() < 0.5f

/** The colors that stand for the browser, from one end to the other. */
val signatureColors: List<Color>
    @Composable @ReadOnlyComposable
    get() = with(MaterialTheme.colorScheme) { listOf(primary, tertiary) }

/** Something that floats over the rest: it lets a little through, light falls on its edge, and it has a soft shadow. */
@Composable
fun Modifier.glass(shape: Shape, elevation: Dp = 24.dp, opacity: Float = 0.92f): Modifier {
    val colors = MaterialTheme.colorScheme
    val fill = (if (colors.isDark) colors.surfaceContainerHigh else colors.surfaceContainerLowest).copy(alpha = opacity)
    val shadow = Shadow(
        radius = elevation,
        color = Color.Black.copy(alpha = if (colors.isDark) 0.5f else 0.16f),
        offset = DpOffset(0.dp, elevation / 3),
    )
    return dropShadow(shape, shadow).background(fill, shape).lightEdge(shape).clip(shape)
}

/** A hairline that is light where light falls from above, and hardly there below. */
@Composable
fun Modifier.lightEdge(shape: Shape): Modifier {
    val colors = MaterialTheme.colorScheme
    val (top, bottom) = if (colors.isDark) {
        Color.White.copy(alpha = 0.18f) to Color.White.copy(alpha = 0.05f)
    } else {
        Color.White to colors.outlineVariant.copy(alpha = 0.55f)
    }
    return border(1.dp, Brush.verticalGradient(listOf(top, bottom)), shape)
}

/** The color of a card on a page of the browser, which sets it off from the page without a hard border. */
val cardColor: Color
    @Composable @ReadOnlyComposable
    get() = with(MaterialTheme.colorScheme) {
        if (isDark) Color.White.copy(alpha = 0.06f).compositeOver(surface) else surfaceContainerLowest
    }

/** The color of a card that lets a little of the background through. */
val translucentCardColor: Color
    @Composable @ReadOnlyComposable
    get() = if (MaterialTheme.colorScheme.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.62f)
