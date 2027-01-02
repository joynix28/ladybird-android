package io.github.joynix28.browser.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.joynix28.browser.R

/** Atkinson Hyperlegible Next, which the Braille Institute drew so that no letter is taken for another. */
val LegibleFont = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.atkinson, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

private fun style(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = FontFamily.Default, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp, letterSpacing = 0.sp)

private val display = style(40, 46, FontWeight.SemiBold)
private val headline = style(24, 30, FontWeight.SemiBold)
private val pageTitle = style(21, 27, FontWeight.Medium)
private val rowTitle = style(17, 23)
private val sectionTitle = style(15, 20, FontWeight.SemiBold)
private val detail = style(14, 19)
private val small = style(13, 17)
private val button = style(15, 20, FontWeight.SemiBold)

val BrowserTypography = Typography(
    displayLarge = display,
    displayMedium = display,
    displaySmall = style(34, 40, FontWeight.SemiBold),
    headlineLarge = style(28, 34, FontWeight.SemiBold),
    headlineMedium = headline,
    headlineSmall = headline,
    titleLarge = pageTitle,
    titleMedium = style(17, 23, FontWeight.Medium),
    titleSmall = sectionTitle,
    bodyLarge = rowTitle,
    bodyMedium = detail,
    bodySmall = small,
    labelLarge = button,
    labelMedium = style(13, 17, FontWeight.Medium),
    labelSmall = style(12, 16, FontWeight.Medium),
    displayLargeEmphasized = display,
    displayMediumEmphasized = display,
    displaySmallEmphasized = style(34, 40, FontWeight.Bold),
    headlineLargeEmphasized = style(28, 34, FontWeight.Bold),
    headlineMediumEmphasized = headline,
    headlineSmallEmphasized = headline,
    titleLargeEmphasized = style(21, 27, FontWeight.SemiBold),
    titleMediumEmphasized = style(17, 23, FontWeight.SemiBold),
    titleSmallEmphasized = sectionTitle,
    bodyLargeEmphasized = style(17, 23, FontWeight.Medium),
    bodyMediumEmphasized = style(14, 19, FontWeight.Medium),
    bodySmallEmphasized = style(13, 17, FontWeight.Medium),
    labelLargeEmphasized = button,
    labelMediumEmphasized = style(13, 17, FontWeight.SemiBold),
    labelSmallEmphasized = style(12, 16, FontWeight.Bold),
)
