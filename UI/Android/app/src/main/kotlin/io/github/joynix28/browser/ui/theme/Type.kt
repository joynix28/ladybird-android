// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.joynix28.browser.R

private val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

/** Atkinson Hyperlegible Next, which the Braille Institute drew so that no letter is taken for another. */
val LegibleFont = FontFamily(
    weights.map { Font(R.font.atkinson, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

/** Bricolage Grotesque, by Mathieu Triay, whose letters get tighter and sharper the larger they are. */
private fun titleFont(size: Float) = FontFamily(
    weights.map { weight ->
        Font(
            R.font.bricolage,
            weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.Setting("opsz", size)),
        )
    },
)

private val largeTitles = titleFont(56f)
private val smallTitles = titleFont(22f)

private fun large(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = largeTitles, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp, letterSpacing = (-0.015).em)

private fun title(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = smallTitles, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp, letterSpacing = 0.sp)

private fun text(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = LegibleFont, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp, letterSpacing = 0.sp)

val BrowserTypography = Typography(
    displayLarge = large(54, 56),
    displayMedium = large(44, 47),
    displaySmall = large(36, 40),
    headlineLarge = large(32, 36),
    headlineMedium = large(28, 32),
    headlineSmall = title(24, 29),
    titleLarge = title(21, 26),
    titleMedium = title(18, 23),
    titleSmall = text(15, 20, FontWeight.Bold),
    bodyLarge = text(17, 23),
    bodyMedium = text(15, 20),
    bodySmall = text(13, 17),
    labelLarge = text(16, 20, FontWeight.SemiBold),
    labelMedium = text(13, 17, FontWeight.SemiBold),
    labelSmall = text(12, 16, FontWeight.SemiBold),
    displayLargeEmphasized = large(54, 56, FontWeight.Bold),
    displayMediumEmphasized = large(44, 47, FontWeight.Bold),
    displaySmallEmphasized = large(36, 40, FontWeight.Bold),
    headlineLargeEmphasized = large(32, 36, FontWeight.Bold),
    headlineMediumEmphasized = large(28, 32, FontWeight.Bold),
    headlineSmallEmphasized = title(24, 29, FontWeight.Bold),
    titleLargeEmphasized = title(21, 26, FontWeight.Bold),
    titleMediumEmphasized = title(18, 23, FontWeight.Bold),
    titleSmallEmphasized = text(15, 20, FontWeight.Bold),
    bodyLargeEmphasized = text(17, 23, FontWeight.SemiBold),
    bodyMediumEmphasized = text(15, 20, FontWeight.SemiBold),
    bodySmallEmphasized = text(13, 17, FontWeight.SemiBold),
    labelLargeEmphasized = text(16, 20, FontWeight.Bold),
    labelMediumEmphasized = text(13, 17, FontWeight.Bold),
    labelSmallEmphasized = text(12, 16, FontWeight.Bold),
)
