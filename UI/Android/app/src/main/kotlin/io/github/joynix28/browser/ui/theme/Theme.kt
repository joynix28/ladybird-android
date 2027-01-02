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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.settings.BrowserSettings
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

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    largeIncreased = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp),
    extraLargeIncreased = RoundedCornerShape(36.dp),
    extraExtraLarge = RoundedCornerShape(44.dp),
)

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
            shapes = shapes,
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
