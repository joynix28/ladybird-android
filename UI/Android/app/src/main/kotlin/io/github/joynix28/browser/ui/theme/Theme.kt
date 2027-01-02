// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Corners
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.Water

/** Whether what is shown belongs to a private tab. */
val LocalIsPrivate = staticCompositionLocalOf { false }

val BrowserSettings.isDark: Boolean
    @Composable get() = when (theme) {
        Theme.System -> isSystemInDarkTheme()
        Theme.Light -> false
        Theme.Dark -> true
    }

/** How the user wants the browser to look. */
val LocalLook = staticCompositionLocalOf { Look() }

/** The water that the browser lies on. */
val LocalWater = staticCompositionLocalOf { WaterColors(Water.Lagoon) }

/** The corners that the user likes, which are rounder the larger something is. */
private fun shapesOf(corners: Corners): Shapes {
    val base = when (corners) {
        Corners.Square -> 3f
        Corners.Soft -> 12f
        Corners.Round -> 22f
    }
    fun shape(factor: Float) = RoundedCornerShape((base * factor).dp)
    return Shapes(
        extraSmall = shape(0.5f),
        small = shape(0.75f),
        medium = shape(1f),
        large = shape(1.25f),
        largeIncreased = shape(1.5f),
        extraLarge = shape(1.75f),
        extraLargeIncreased = shape(2f),
        extraExtraLarge = shape(2.5f),
    )
}

@Composable
fun BrowserTheme(settings: BrowserSettings, isPrivate: Boolean = false, content: @Composable () -> Unit) {
    val look = settings.look
    val isDark = settings.isDark
    val context = LocalContext.current
    val water = remember(look.water, look.customColor, isDark, isPrivate, context) {
        if (isPrivate) PrivateWater else look.waterColors(context)
    }
    val colors = remember(water, isDark, look.isBlack) { if (isPrivate) PrivateColors else colorSchemeOf(water, isDark, look.isBlack) }
    val shownWater = remember(water, isDark) { if (isDark) water.atNight() else water }
    CompositionLocalProvider(LocalIsPrivate provides isPrivate, LocalLook provides look, LocalWater provides shownWater) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            motionScheme = MotionScheme.expressive(),
            shapes = remember(look.corners) { shapesOf(look.corners) },
            typography = BrowserTypography,
        ) {
            // NB: What is not on a surface of its own would be black otherwise, in the dark too.
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                LocalTextStyle provides MaterialTheme.typography.bodyLarge,
                content = content,
            )
        }
    }
}

/** Has what lies on the water be light, whatever the theme is. */
@Composable
fun OnWater(content: @Composable () -> Unit) {
    val water = LocalWater.current
    MaterialTheme(colorScheme = remember(water) { colorSchemeOf(water, isDark = true) }) {
        CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
    }
}

/** Has a part of a screen look as private tabs do, whatever the rest of it looks like. */
@Composable
fun PrivateColorsIf(isPrivate: Boolean, content: @Composable () -> Unit) {
    if (!isPrivate) return content()
    CompositionLocalProvider(LocalWater provides PrivateWater) {
        MaterialTheme(colorScheme = PrivateColors) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
        }
    }
}
