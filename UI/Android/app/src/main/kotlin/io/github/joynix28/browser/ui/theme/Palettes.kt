// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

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
            deep = Shades(deep).at(7, 30f),
            middle = Shades(middle).at(25, 42f),
            shallow = Shades(shallow).at(58, 46f),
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

/**
 * The colors of the browser: paper and ink, with a trace of the water in them. The water itself is for what is chosen, for what is on,
 * and for links.
 */
fun colorSchemeOf(water: WaterColors, isDark: Boolean, isBlack: Boolean = false): ColorScheme =
    if (isDark) darkColors(water, isBlack) else lightColors(water)

private fun lightColors(water: WaterColors): ColorScheme {
    val deep = Shades(water.deep)
    val middle = Shades(water.middle)
    val sand = Shades(water.sand)
    fun paper(lightness: Int) = middle.at(lightness, 2.5f)
    return lightColorScheme(
        primary = middle.at(40, 60f),
        onPrimary = Color.White,
        primaryContainer = Shades(water.shallow).at(92, 20f),
        onPrimaryContainer = deep.at(16, 36f),
        inversePrimary = middle.at(80, 40f),
        secondary = deep.at(34, 16f),
        onSecondary = Color.White,
        secondaryContainer = paper(91),
        onSecondaryContainer = deep.at(12, 10f),
        tertiary = sand.at(38, 48f),
        onTertiary = Color.White,
        tertiaryContainer = sand.at(92, 24f),
        onTertiaryContainer = sand.at(18, 34f),
        background = Color.White,
        onBackground = deep.at(9, 8f),
        surface = Color.White,
        onSurface = deep.at(9, 8f),
        surfaceVariant = paper(92),
        onSurfaceVariant = deep.at(39, 6f),
        surfaceTint = Color.White,
        inverseSurface = deep.at(14, 10f),
        inverseOnSurface = paper(97),
        outline = deep.at(55, 5f),
        outlineVariant = paper(88),
        surfaceBright = Color.White,
        surfaceDim = paper(90),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = paper(98),
        surfaceContainer = paper(96),
        surfaceContainerHigh = paper(95),
        surfaceContainerHighest = paper(92),
    )
}

private fun darkColors(water: WaterColors, isBlack: Boolean): ColorScheme {
    val deep = Shades(water.deep)
    val middle = Shades(water.middle)
    val shallow = Shades(water.shallow)
    val sand = Shades(water.sand)
    fun night(lightness: Int) = deep.at(if (isBlack) (lightness - 5).coerceAtLeast(0) else lightness, 5f)
    val surface = if (isBlack) Color.Black else night(6)
    return darkColorScheme(
        primary = shallow.at(82, 38f),
        onPrimary = deep.at(14, 36f),
        primaryContainer = middle.at(28, 30f),
        onPrimaryContainer = shallow.at(93, 20f),
        inversePrimary = middle.at(40, 60f),
        secondary = shallow.at(78, 10f),
        onSecondary = deep.at(16, 12f),
        secondaryContainer = night(24),
        onSecondaryContainer = shallow.at(93, 5f),
        tertiary = sand.at(84, 42f),
        onTertiary = sand.at(16, 30f),
        tertiaryContainer = sand.at(26, 28f),
        onTertiaryContainer = sand.at(92, 28f),
        background = surface,
        onBackground = shallow.at(93, 4f),
        surface = surface,
        onSurface = shallow.at(93, 4f),
        surfaceVariant = night(22),
        onSurfaceVariant = shallow.at(72, 5f),
        surfaceTint = surface,
        inverseSurface = shallow.at(92, 6f),
        inverseOnSurface = deep.at(14, 10f),
        outline = shallow.at(56, 5f),
        outlineVariant = night(22),
        surfaceBright = night(26),
        surfaceDim = surface,
        surfaceContainerLowest = if (isBlack) Color.Black else night(4),
        surfaceContainerLow = night(10),
        surfaceContainer = night(13),
        surfaceContainerHigh = night(17),
        surfaceContainerHighest = night(22),
    )
}

/** Private tabs are in the deep in every theme, so that nobody takes them for others. */
val PrivateWater = WaterColors(Water.Abyss)
val PrivateColors: ColorScheme = colorSchemeOf(PrivateWater, isDark = true)
