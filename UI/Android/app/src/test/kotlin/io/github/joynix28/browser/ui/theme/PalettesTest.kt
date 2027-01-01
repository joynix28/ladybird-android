package io.github.joynix28.browser.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.settings.Accent
import io.github.joynix28.browser.settings.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PalettesTest {
    private val accents = Accent.entries.mapNotNull(Accent::argb) + listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFF00.toInt())

    private fun contrast(first: Color, second: Color): Float {
        val (light, dark) = listOf(first.luminance(), second.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun ColorScheme.textColors() = mapOf(
        "primary" to (primary to onPrimary),
        "primaryContainer" to (primaryContainer to onPrimaryContainer),
        "secondaryContainer" to (secondaryContainer to onSecondaryContainer),
        "tertiaryContainer" to (tertiaryContainer to onTertiaryContainer),
        "surface" to (surface to onSurface),
        "surface, less so" to (surface to onSurfaceVariant),
        "surfaceContainer" to (surfaceContainer to onSurface),
        "surfaceContainerHighest" to (surfaceContainerHighest to onSurface),
        "surface, accent" to (surface to primary),
    )

    /** https://www.w3.org/TR/WCAG22/#contrast-minimum */
    @Test
    fun `text can be read in every color`() {
        for (accent in accents) for (palette in Palette.entries) for (isDark in listOf(false, true)) {
            val colors = colorSchemeOf(accent, palette, isDark)
            for (scheme in listOfNotNull(colors, colors.onBlack().takeIf { isDark })) {
                scheme.textColors().forEach { (role, pair) ->
                    val ratio = contrast(pair.first, pair.second)
                    assertTrue("$role of ${accent.toUInt().toString(16)}, $palette, dark $isDark: $ratio", ratio >= 4.5f)
                }
            }
        }
    }

    @Test
    fun `black is black`() {
        val colors = colorSchemeOf(0xFF5B5BD6.toInt(), Palette.Balanced, isDark = true).onBlack()
        assertEquals(Color.Black, colors.surface)
        assertEquals(Color.Black, colors.background)
    }

    @Test
    fun `black and white has no color`() {
        val colors = colorSchemeOf(0xFFE5484D.toInt(), Palette.Monochrome, isDark = false)
        listOf(colors.primary, colors.tertiary, colors.surfaceContainer).forEach {
            assertEquals(it.red, it.green, 0.01f)
            assertEquals(it.green, it.blue, 0.01f)
        }
    }
}
