package io.github.joynix28.browser.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.Theme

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

/** The same corners everywhere: small for what is small, and never round as a pill. */
private val shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    largeIncreased = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(16.dp),
    extraLargeIncreased = RoundedCornerShape(18.dp),
    extraExtraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun BrowserTheme(settings: BrowserSettings, isPrivate: Boolean = false, content: @Composable () -> Unit) {
    val look = settings.look
    CompositionLocalProvider(LocalIsPrivate provides isPrivate, LocalLook provides look) {
        MaterialExpressiveTheme(
            colorScheme = if (isPrivate) PrivateColors else colorSchemeOf(look, settings.isDark),
            motionScheme = MotionScheme.standard(),
            shapes = shapes,
            typography = BrowserTypography,
        ) {
            // NB: What is not on a surface of its own would be black otherwise, in the dark too.
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
        }
    }
}

@Composable
private fun colorSchemeOf(look: Look, isDark: Boolean): ColorScheme {
    val context = LocalContext.current
    val accent = look.accentColor
    return remember(accent, look.isBlack, isDark, context) {
        colorSchemeOf(accent ?: colorOfWallpaper(context), isDark, look.isBlack)
    }
}

fun colorOfWallpaper(context: Context): Int = dynamicLightColorScheme(context).primary.toArgb()
