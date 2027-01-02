// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.settings.Water
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PalettesTest {
    private val waters = (Water.entries - Water.Wallpaper - Water.Custom).associate { it.name to WaterColors(it) } +
        listOf(0xFF000000, 0xFFFFFFFF, 0xFFFFFF00, 0xFF7A5CD6).associate { "#%08X".format(it) to WaterColors.around(it.toInt()) }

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
    fun `text can be read in every water`() {
        for ((name, water) in waters) {
            val schemes = mapOf(
                "light" to colorSchemeOf(water, isDark = false),
                "dark" to colorSchemeOf(water, isDark = true),
                "black" to colorSchemeOf(water, isDark = true, isBlack = true),
            )
            schemes.forEach { (theme, scheme) -> checkTexts("$name, $theme", scheme) }
        }
        checkTexts("private", PrivateColors)
    }

    /** NB: The toolbar and the names of the sites are white, and lie where the water is deep. */
    @Test
    fun `white can be read on deep water`() = waters.forEach { (name, water) ->
        for ((time, colors) in mapOf("day" to water, "night" to water.atNight())) {
            val ratio = contrast(colors.deep, Color.White)
            assertTrue("$name at $time: $ratio", ratio >= 4.5f)
        }
    }

    private fun checkTexts(name: String, scheme: ColorScheme) = scheme.textColors().forEach { (role, pair) ->
        val ratio = contrast(pair.first, pair.second)
        assertTrue("$role of $name: $ratio", ratio >= 4.5f)
    }

    @Test
    fun `black is black`() {
        val colors = colorSchemeOf(WaterColors(Water.Lagoon), isDark = true, isBlack = true)
        assertEquals(Color.Black, colors.surface)
        assertEquals(Color.Black, colors.background)
    }

    @Test
    fun `pages of the browser are white whatever the water is`() = waters.values.forEach { water ->
        assertEquals(Color.White, colorSchemeOf(water, isDark = false).surface)
    }
}
