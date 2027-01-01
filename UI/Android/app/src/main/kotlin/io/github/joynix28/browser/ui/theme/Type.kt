package io.github.joynix28.browser.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.TypeFace

private val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

/**
 * Inter, whose letters are drawn in one way for small text and in another for large.
 *
 * @param opticalSize the size that the letters are drawn for, from 14 to 32.
 */
private fun inter(opticalSize: Float) = FontFamily(
    weights.map { weight ->
        Font(
            R.font.inter,
            weight,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight.weight),
                FontVariation.Setting("opsz", opticalSize),
            ),
        )
    },
)

private val interText = inter(14f)
private val interDisplay = inter(32f)

/** The styles of Material 3 in the font that the user chose. */
fun typographyOf(face: TypeFace): Typography = when (face) {
    TypeFace.System -> Typography()
    TypeFace.Elegant -> Typography().withFonts(interText, interDisplay)
}

private fun Typography.withFonts(text: FontFamily, display: FontFamily): Typography {
    // Large letters need less room between them, and small ones a little more.
    fun TextStyle.large(weight: FontWeight = FontWeight.SemiBold, spacing: TextUnit = (-0.022).em) =
        copy(fontFamily = display, fontWeight = weight, letterSpacing = spacing)

    fun TextStyle.small(weight: FontWeight, spacing: TextUnit = (-0.006).em) =
        copy(fontFamily = text, fontWeight = weight, letterSpacing = spacing)

    return copy(
        displayLarge = displayLarge.large(),
        displayMedium = displayMedium.large(),
        displaySmall = displaySmall.large(),
        headlineLarge = headlineLarge.large(),
        headlineMedium = headlineMedium.large(),
        headlineSmall = headlineSmall.large(spacing = (-0.018).em),
        titleLarge = titleLarge.large(spacing = (-0.016).em),
        titleMedium = titleMedium.small(FontWeight.SemiBold),
        titleSmall = titleSmall.small(FontWeight.SemiBold),
        bodyLarge = bodyLarge.small(FontWeight.Normal, (-0.011).em),
        bodyMedium = bodyMedium.small(FontWeight.Normal),
        bodySmall = bodySmall.small(FontWeight.Normal, 0.em),
        labelLarge = labelLarge.small(FontWeight.SemiBold),
        labelMedium = labelMedium.small(FontWeight.Medium, 0.em),
        labelSmall = labelSmall.small(FontWeight.Medium, 0.005.em),
        displayLargeEmphasized = displayLargeEmphasized.large(FontWeight.Bold),
        displayMediumEmphasized = displayMediumEmphasized.large(FontWeight.Bold),
        displaySmallEmphasized = displaySmallEmphasized.large(FontWeight.Bold),
        headlineLargeEmphasized = headlineLargeEmphasized.large(FontWeight.Bold),
        headlineMediumEmphasized = headlineMediumEmphasized.large(FontWeight.Bold),
        headlineSmallEmphasized = headlineSmallEmphasized.large(FontWeight.Bold),
        titleLargeEmphasized = titleLargeEmphasized.large(FontWeight.Bold, (-0.016).em),
        titleMediumEmphasized = titleMediumEmphasized.small(FontWeight.Bold),
        titleSmallEmphasized = titleSmallEmphasized.small(FontWeight.Bold),
        bodyLargeEmphasized = bodyLargeEmphasized.small(FontWeight.Medium, (-0.011).em),
        bodyMediumEmphasized = bodyMediumEmphasized.small(FontWeight.Medium),
        bodySmallEmphasized = bodySmallEmphasized.small(FontWeight.Medium, 0.em),
        labelLargeEmphasized = labelLargeEmphasized.small(FontWeight.Bold),
        labelMediumEmphasized = labelMediumEmphasized.small(FontWeight.SemiBold, 0.em),
        labelSmallEmphasized = labelSmallEmphasized.small(FontWeight.Bold, 0.em),
    )
}
