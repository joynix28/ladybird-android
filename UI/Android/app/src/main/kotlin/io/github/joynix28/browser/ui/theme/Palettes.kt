package io.github.joynix28.browser.ui.theme

import androidx.annotation.ColorInt
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils

/** All shades of a color, from 0 for black to 100 for white, which look as light as each other in every color. */
private class Shades(@ColorInt color: Int) {
    private val hue: Float
    private val chroma: Float

    init {
        val (hue, chroma) = FloatArray(3).also { ColorUtils.colorToM3HCT(color, it) }
        this.hue = hue
        this.chroma = chroma
    }

    fun at(lightness: Int, strength: Float = 1f): Color = Color(ColorUtils.M3HCTToColor(hue, chroma * strength, lightness.toFloat()))
}

/** White, grays and black, with the accent of the user for what can be pressed or is switched on. */
fun colorSchemeOf(@ColorInt accent: Int, isDark: Boolean, isBlack: Boolean = false): ColorScheme =
    if (isDark) darkColors(Shades(accent), isBlack) else lightColors(Shades(accent))

private fun lightColors(accent: Shades) = lightColorScheme(
    primary = accent.at(38),
    onPrimary = Color.White,
    primaryContainer = accent.at(91, 0.45f),
    onPrimaryContainer = accent.at(18),
    inversePrimary = accent.at(78),
    secondary = Color(0xFF55605C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7ECE9),
    onSecondaryContainer = Color(0xFF161B19),
    tertiary = accent.at(38),
    onTertiary = Color.White,
    tertiaryContainer = accent.at(91, 0.45f),
    onTertiaryContainer = accent.at(18),
    background = Color.White,
    onBackground = Color(0xFF161B19),
    surface = Color.White,
    onSurface = Color(0xFF161B19),
    surfaceVariant = Color(0xFFECEFED),
    onSurfaceVariant = Color(0xFF59635F),
    surfaceTint = Color.White,
    inverseSurface = Color(0xFF262C2A),
    inverseOnSurface = Color(0xFFF1F4F2),
    outline = Color(0xFF7F8B86),
    outlineVariant = Color(0xFFDFE4E1),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE2E6E4),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F8F7),
    surfaceContainer = Color(0xFFF1F4F2),
    surfaceContainerHigh = Color(0xFFEAEEEC),
    surfaceContainerHighest = Color(0xFFE3E8E5),
)

private fun darkColors(accent: Shades, isBlack: Boolean) = darkColorScheme(
    primary = accent.at(76),
    onPrimary = accent.at(14),
    primaryContainer = accent.at(28, 0.7f),
    onPrimaryContainer = accent.at(92, 0.5f),
    inversePrimary = accent.at(38),
    secondary = Color(0xFFB0BBB6),
    onSecondary = Color(0xFF1F2624),
    secondaryContainer = Color(0xFF343B39),
    onSecondaryContainer = Color(0xFFE9EDEB),
    tertiary = accent.at(76),
    onTertiary = accent.at(14),
    tertiaryContainer = accent.at(28, 0.7f),
    onTertiaryContainer = accent.at(92, 0.5f),
    background = if (isBlack) Color.Black else Color(0xFF191C1B),
    onBackground = Color(0xFFE9EDEB),
    surface = if (isBlack) Color.Black else Color(0xFF191C1B),
    onSurface = Color(0xFFE9EDEB),
    surfaceVariant = Color(0xFF2E3432),
    onSurfaceVariant = Color(0xFFA9B4AF),
    surfaceTint = Color(0xFF191C1B),
    inverseSurface = Color(0xFFE9EDEB),
    inverseOnSurface = Color(0xFF191C1B),
    outline = Color(0xFF7C8883),
    outlineVariant = Color(0xFF343B39),
    surfaceBright = Color(0xFF3A413F),
    surfaceDim = if (isBlack) Color.Black else Color(0xFF191C1B),
    surfaceContainerLowest = if (isBlack) Color.Black else Color(0xFF131615),
    surfaceContainerLow = if (isBlack) Color(0xFF0E100F) else Color(0xFF1F2322),
    surfaceContainer = if (isBlack) Color(0xFF151817) else Color(0xFF252A28),
    surfaceContainerHigh = if (isBlack) Color(0xFF1E2220) else Color(0xFF2D3331),
    surfaceContainerHighest = if (isBlack) Color(0xFF282D2B) else Color(0xFF373E3B),
)

/** Private tabs have a color of their own in every theme, so that nobody takes them for others. */
val PrivateColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFC9B6F2),
    onPrimary = Color(0xFF2A1C4A),
    primaryContainer = Color(0xFF4A3A70),
    onPrimaryContainer = Color(0xFFEDE4FF),
    secondary = Color(0xFFC3BACF),
    onSecondary = Color(0xFF2B2634),
    secondaryContainer = Color(0xFF443C52),
    onSecondaryContainer = Color(0xFFEFEAF6),
    background = Color(0xFF262032),
    onBackground = Color(0xFFEFEAF6),
    surface = Color(0xFF262032),
    onSurface = Color(0xFFEFEAF6),
    surfaceVariant = Color(0xFF3E364B),
    onSurfaceVariant = Color(0xFFBDB3CB),
    surfaceTint = Color(0xFF262032),
    outline = Color(0xFF94899F),
    outlineVariant = Color(0xFF453C53),
    surfaceContainerLowest = Color(0xFF1E1929),
    surfaceContainerLow = Color(0xFF2C253A),
    surfaceContainer = Color(0xFF332B42),
    surfaceContainerHigh = Color(0xFF3C334C),
    surfaceContainerHighest = Color(0xFF463C58),
)
