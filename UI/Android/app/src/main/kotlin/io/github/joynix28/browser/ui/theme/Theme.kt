package io.github.joynix28.browser.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Theme

private val LightColors = lightColorScheme(
    primary = Color(0xFF17605C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB4EEE8),
    onPrimaryContainer = Color(0xFF00201E),
    secondary = Color(0xFF4A6361),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE8E5),
    onSecondaryContainer = Color(0xFF06201E),
    tertiary = Color(0xFF9A4130),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDAD3),
    onTertiaryContainer = Color(0xFF3E0500),
    background = Color(0xFFF7FAF7),
    onBackground = Color(0xFF181D1C),
    surface = Color(0xFFF7FAF7),
    onSurface = Color(0xFF181D1C),
    surfaceVariant = Color(0xFFDAE5E3),
    onSurfaceVariant = Color(0xFF3F4948),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5F2),
    surfaceContainer = Color(0xFFEBEFEC),
    surfaceContainerHigh = Color(0xFFE5E9E7),
    surfaceContainerHighest = Color(0xFFE0E3E1),
    outline = Color(0xFF6F7978),
    outlineVariant = Color(0xFFBEC9C7),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF98D2CC),
    onPrimary = Color(0xFF003734),
    primaryContainer = Color(0xFF00504C),
    onPrimaryContainer = Color(0xFFB4EEE8),
    secondary = Color(0xFFB1CCC9),
    onSecondary = Color(0xFF1C3533),
    secondaryContainer = Color(0xFF334B49),
    onSecondaryContainer = Color(0xFFCDE8E5),
    tertiary = Color(0xFFFFB4A5),
    onTertiary = Color(0xFF5E1607),
    tertiaryContainer = Color(0xFF7B2B1B),
    onTertiaryContainer = Color(0xFFFFDAD3),
    background = Color(0xFF0E1514),
    onBackground = Color(0xFFDEE4E1),
    surface = Color(0xFF0E1514),
    onSurface = Color(0xFFDEE4E1),
    surfaceVariant = Color(0xFF3F4948),
    onSurfaceVariant = Color(0xFFBEC9C7),
    surfaceContainerLowest = Color(0xFF090F0F),
    surfaceContainerLow = Color(0xFF171D1C),
    surfaceContainer = Color(0xFF1B2120),
    surfaceContainerHigh = Color(0xFF252B2A),
    surfaceContainerHighest = Color(0xFF303635),
    outline = Color(0xFF889391),
    outlineVariant = Color(0xFF3F4948),
)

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

@Composable
fun BrowserTheme(settings: BrowserSettings, isPrivate: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors: ColorScheme = when {
        isPrivate -> PrivateColors
        settings.usesDynamicColor ->
            if (settings.isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        settings.isDark -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(LocalIsPrivate provides isPrivate) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}
