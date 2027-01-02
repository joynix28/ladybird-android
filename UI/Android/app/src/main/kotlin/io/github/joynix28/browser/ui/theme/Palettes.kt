package io.github.joynix28.browser.ui.theme

import android.content.Context
import androidx.annotation.ColorInt
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.Water

/** What the water is painted with, from far away to the dry ground. */
@Immutable
data class WaterColors(val deep: Color, val middle: Color, val shallow: Color, val sand: Color, val isNight: Boolean = false) {
    constructor(water: Water) : this(Color(water.deep), Color(water.middle), Color(water.shallow), Color(water.sand), water == Water.Abyss)

    /** The same water after sunset. */
    fun atNight(): WaterColors = if (isNight) {
        this
    } else {
        copy(
            deep = Shades(deep).at(6, 24f),
            middle = Shades(middle).at(20, 30f),
            shallow = Shades(shallow).at(52, 40f),
        )
    }

    companion object {
        /** A water of any color that the user likes. */
        fun around(@ColorInt color: Int): WaterColors {
            val shades = Shades(Color(color))
            return WaterColors(shades.at(24), shades.at(54), shades.at(87), shades.turned(150f).at(92, 26f))
        }
    }
}

/** The water that the user chose. */
fun Look.waterColors(context: Context): WaterColors = when (water) {
    Water.Wallpaper -> WaterColors.around(dynamicLightColorScheme(context).primary.toArgb())
    Water.Custom -> WaterColors.around(customColor)
    else -> WaterColors(water)
}

/** All shades of a color, from 0 for black to 100 for white, which look as light as each other in every color. */
private class Shades(private val hue: Float, private val chroma: Float) {
    constructor(hueAndChroma: Pair<Float, Float>) : this(hueAndChroma.first, hueAndChroma.second)

    constructor(color: Color) : this(FloatArray(3).also { ColorUtils.colorToM3HCT(color.toArgb(), it) }.let { it[0] to it[1] })

    /** @param strength how colorful it is at most. A color that has little to begin with never has more. */
    fun at(lightness: Int, strength: Float = 120f): Color =
        Color(ColorUtils.M3HCTToColor(hue, chroma.coerceAtMost(strength), lightness.toFloat()))

    /** The shades on another side of the color wheel. */
    fun turned(degrees: Float): Shades = Shades((hue + degrees).mod(360f), chroma)
}

/** The colors of the browser, all of which come from its water. */
fun colorSchemeOf(water: WaterColors, isDark: Boolean, isBlack: Boolean = false): ColorScheme =
    if (isDark) darkColors(water, isBlack) else lightColors(water)

private fun lightColors(water: WaterColors): ColorScheme {
    val deep = Shades(water.deep)
    val middle = Shades(water.middle)
    val sand = Shades(water.sand)
    return lightColorScheme(
        primary = middle.at(40, 66f),
        onPrimary = Color.White,
        primaryContainer = Shades(water.shallow).at(91, 28f),
        onPrimaryContainer = deep.at(16, 36f),
        inversePrimary = middle.at(80, 40f),
        secondary = deep.at(32, 30f),
        onSecondary = Color.White,
        secondaryContainer = middle.at(92, 14f),
        onSecondaryContainer = deep.at(18, 24f),
        tertiary = sand.at(38, 48f),
        onTertiary = Color.White,
        tertiaryContainer = sand.at(91, 34f),
        onTertiaryContainer = sand.at(18, 34f),
        background = middle.at(97, 9f),
        onBackground = deep.at(12, 14f),
        surface = middle.at(97, 9f),
        onSurface = deep.at(12, 14f),
        surfaceVariant = middle.at(91, 9f),
        onSurfaceVariant = deep.at(38, 12f),
        surfaceTint = middle.at(97, 9f),
        inverseSurface = deep.at(18, 16f),
        inverseOnSurface = middle.at(95, 6f),
        outline = deep.at(54, 10f),
        outlineVariant = middle.at(85, 9f),
        surfaceBright = Color.White,
        surfaceDim = middle.at(88, 9f),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = middle.at(96, 10f),
        surfaceContainer = middle.at(94, 11f),
        surfaceContainerHigh = middle.at(92, 12f),
        surfaceContainerHighest = middle.at(90, 13f),
    )
}

private fun darkColors(water: WaterColors, isBlack: Boolean): ColorScheme {
    val deep = Shades(water.deep)
    val middle = Shades(water.middle)
    val shallow = Shades(water.shallow)
    val sand = Shades(water.sand)
    val surface = if (isBlack) Color.Black else deep.at(7, 13f)
    return darkColorScheme(
        primary = shallow.at(82, 42f),
        onPrimary = deep.at(14, 36f),
        primaryContainer = middle.at(30, 42f),
        onPrimaryContainer = shallow.at(93, 24f),
        inversePrimary = middle.at(40, 66f),
        secondary = shallow.at(78, 16f),
        onSecondary = deep.at(16, 18f),
        secondaryContainer = deep.at(25, 18f),
        onSecondaryContainer = shallow.at(92, 10f),
        tertiary = sand.at(84, 42f),
        onTertiary = sand.at(16, 30f),
        tertiaryContainer = sand.at(28, 36f),
        onTertiaryContainer = sand.at(92, 28f),
        background = surface,
        onBackground = shallow.at(93, 6f),
        surface = surface,
        onSurface = shallow.at(93, 6f),
        surfaceVariant = deep.at(24, 14f),
        onSurfaceVariant = shallow.at(75, 9f),
        surfaceTint = surface,
        inverseSurface = shallow.at(92, 8f),
        inverseOnSurface = deep.at(14, 14f),
        outline = shallow.at(56, 9f),
        outlineVariant = deep.at(26, 13f),
        surfaceBright = deep.at(28, 16f),
        surfaceDim = surface,
        surfaceContainerLowest = if (isBlack) Color.Black else deep.at(4, 11f),
        surfaceContainerLow = deep.at(if (isBlack) 6 else 11, 14f),
        surfaceContainer = deep.at(if (isBlack) 9 else 14, 15f),
        surfaceContainerHigh = deep.at(if (isBlack) 13 else 18, 16f),
        surfaceContainerHighest = deep.at(if (isBlack) 17 else 23, 17f),
    )
}

/** Private tabs are in the deep in every theme, so that nobody takes them for others. */
val PrivateWater = WaterColors(Water.Abyss)
val PrivateColors: ColorScheme = colorSchemeOf(PrivateWater, isDark = true)
