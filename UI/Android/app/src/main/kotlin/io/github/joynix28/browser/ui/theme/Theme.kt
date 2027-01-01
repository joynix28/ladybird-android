package io.github.joynix28.browser.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Corners
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.Theme

/** Private tabs look the same in every theme, so that nobody takes them for others. */
private val PrivateColors = darkColorScheme(
    primary = Color(0xFFCFBDFE),
    onPrimary = Color(0xFF36275D),
    primaryContainer = Color(0xFF4D3E75),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFCBC3DC),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    background = Color(0xFF141019),
    onBackground = Color(0xFFE7E0EB),
    surface = Color(0xFF141019),
    onSurface = Color(0xFFE7E0EB),
    surfaceVariant = Color(0xFF49454E),
    onSurfaceVariant = Color(0xFFCAC4CF),
    surfaceContainerLowest = Color(0xFF0E0B13),
    surfaceContainerLow = Color(0xFF1C1822),
    surfaceContainer = Color(0xFF201C26),
    surfaceContainerHigh = Color(0xFF2B2731),
    surfaceContainerHighest = Color(0xFF36313C),
    outline = Color(0xFF948F99),
    outlineVariant = Color(0xFF49454E),
)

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

@Composable
fun BrowserTheme(settings: BrowserSettings, isPrivate: Boolean = false, content: @Composable () -> Unit) {
    val look = settings.look
    CompositionLocalProvider(LocalIsPrivate provides isPrivate, LocalLook provides look) {
        MaterialExpressiveTheme(
            colorScheme = if (isPrivate) PrivateColors else colorSchemeOf(look, settings.isDark),
            motionScheme = MotionScheme.expressive(),
            shapes = remember(look.corners) { shapesOf(look.corners) },
            typography = remember(look.typeFace) { typographyOf(look.typeFace) },
            content = content,
        )
    }
}

@Composable
private fun colorSchemeOf(look: Look, isDark: Boolean): ColorScheme {
    val context = LocalContext.current
    val accent = look.accentColor
    return remember(accent, look.palette, look.isBlack, isDark, context) {
        val colors = when {
            accent != null -> colorSchemeOf(accent, look.palette, isDark)
            isDark -> dynamicDarkColorScheme(context)
            else -> dynamicLightColorScheme(context)
        }
        if (isDark && look.isBlack) colors.onBlack() else colors
    }
}

/** The corners of Material 3, rounder or less so. */
private fun shapesOf(corners: Corners): Shapes {
    fun corner(size: Int) = SmoothCornerShape((size * corners.factor).dp)
    return Shapes(
        extraSmall = corner(4),
        small = corner(8),
        medium = corner(12),
        large = corner(16),
        largeIncreased = corner(20),
        extraLarge = corner(28),
        extraLargeIncreased = corner(32),
        extraExtraLarge = corner(48),
    )
}

/** The shape of what is round at both ends, unless the user prefers corners. */
val Corners.pill: Shape
    get() = if (this == Corners.Square || this == Corners.Slight) RoundedCornerShape((28 * factor).dp) else CircleShape
