package io.github.joynix28.browser.ui.theme

import androidx.annotation.ColorInt
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.core.graphics.ColorUtils
import io.github.joynix28.browser.settings.Palette

/** All shades of a color, from 0 for black to 100 for white, which look as light as each other in every color. */
private class Tones(private val hue: Float, private val chroma: Float) {
    operator fun get(tone: Int): Color =
        Color(ColorUtils.M3HCTToColor((hue % 360 + 360) % 360, chroma.coerceAtLeast(0f), tone.toFloat()))
}

private class TonesOfScheme(accent: Int, palette: Palette) {
    val primary: Tones
    val secondary: Tones
    val tertiary: Tones
    val neutral: Tones
    val neutralVariant: Tones

    init {
        val (hue, chroma) = FloatArray(3).also { ColorUtils.colorToM3HCT(accent, it) }
        // A gray has a hue as well, which nobody sees and nobody asked for.
        val isGray = chroma < GRAY_CHROMA

        fun tones(turn: Float, strength: Float) = Tones(hue + turn, if (isGray) minOf(strength, chroma) else strength)
        when (palette) {
            Palette.Balanced -> {
                primary = tones(0f, chroma.coerceIn(36f, 56f))
                secondary = tones(0f, 16f)
                tertiary = tones(60f, 26f)
                neutral = tones(0f, 5f)
                neutralVariant = tones(0f, 9f)
            }
            Palette.Vivid -> {
                primary = tones(0f, 120f)
                secondary = tones(15f, 32f)
                tertiary = tones(35f, 44f)
                neutral = tones(0f, 10f)
                neutralVariant = tones(0f, 14f)
            }
            Palette.Playful -> {
                primary = tones(0f, 52f)
                secondary = tones(110f, 32f)
                tertiary = tones(-110f, 44f)
                neutral = tones(20f, 10f)
                neutralVariant = tones(20f, 14f)
            }
            Palette.Muted -> {
                primary = tones(0f, 18f)
                secondary = tones(0f, 8f)
                tertiary = tones(60f, 14f)
                neutral = tones(0f, 3f)
                neutralVariant = tones(0f, 5f)
            }
            Palette.Monochrome -> {
                primary = tones(0f, 0f)
                secondary = primary
                tertiary = primary
                neutral = primary
                neutralVariant = primary
            }
        }
    }

    private companion object {
        const val GRAY_CHROMA = 12f
    }
}

/** The colors of Material 3 for an accent, each role with the tone that https://m3.material.io/styles/color/roles gives it. */
fun colorSchemeOf(@ColorInt accent: Int, palette: Palette, isDark: Boolean): ColorScheme =
    TonesOfScheme(accent, palette).run { if (isDark) toDarkScheme() else toLightScheme() }

private fun TonesOfScheme.toLightScheme() = lightColorScheme(
    primary = primary[40],
    onPrimary = primary[100],
    primaryContainer = primary[90],
    onPrimaryContainer = primary[10],
    inversePrimary = primary[80],
    secondary = secondary[40],
    onSecondary = secondary[100],
    secondaryContainer = secondary[90],
    onSecondaryContainer = secondary[10],
    tertiary = tertiary[40],
    onTertiary = tertiary[100],
    tertiaryContainer = tertiary[90],
    onTertiaryContainer = tertiary[10],
    background = neutral[98],
    onBackground = neutral[10],
    surface = neutral[98],
    onSurface = neutral[10],
    surfaceVariant = neutralVariant[90],
    onSurfaceVariant = neutralVariant[30],
    surfaceTint = primary[40],
    inverseSurface = neutral[20],
    inverseOnSurface = neutral[95],
    outline = neutralVariant[50],
    outlineVariant = neutralVariant[80],
    surfaceBright = neutral[98],
    surfaceDim = neutral[87],
    surfaceContainerLowest = neutral[100],
    surfaceContainerLow = neutral[96],
    surfaceContainer = neutral[94],
    surfaceContainerHigh = neutral[92],
    surfaceContainerHighest = neutral[90],
)

private fun TonesOfScheme.toDarkScheme() = darkColorScheme(
    primary = primary[80],
    onPrimary = primary[20],
    primaryContainer = primary[30],
    onPrimaryContainer = primary[90],
    inversePrimary = primary[40],
    secondary = secondary[80],
    onSecondary = secondary[20],
    secondaryContainer = secondary[30],
    onSecondaryContainer = secondary[90],
    tertiary = tertiary[80],
    onTertiary = tertiary[20],
    tertiaryContainer = tertiary[30],
    onTertiaryContainer = tertiary[90],
    background = neutral[6],
    onBackground = neutral[90],
    surface = neutral[6],
    onSurface = neutral[90],
    surfaceVariant = neutralVariant[30],
    onSurfaceVariant = neutralVariant[80],
    surfaceTint = primary[80],
    inverseSurface = neutral[90],
    inverseOnSurface = neutral[20],
    outline = neutralVariant[60],
    outlineVariant = neutralVariant[30],
    surfaceBright = neutral[24],
    surfaceDim = neutral[6],
    surfaceContainerLowest = neutral[4],
    surfaceContainerLow = neutral[10],
    surfaceContainer = neutral[12],
    surfaceContainerHigh = neutral[17],
    surfaceContainerHighest = neutral[22],
)

/** The same dark colors on black, which the pixels of most phones need no power for. */
fun ColorScheme.onBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = lerp(Color.Black, surfaceContainerLow, 0.5f),
    surfaceContainer = lerp(Color.Black, surfaceContainer, 0.6f),
    surfaceContainerHigh = lerp(Color.Black, surfaceContainerHigh, 0.7f),
    surfaceContainerHighest = lerp(Color.Black, surfaceContainerHighest, 0.8f),
)
