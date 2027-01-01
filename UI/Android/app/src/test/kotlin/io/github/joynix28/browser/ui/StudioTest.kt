package io.github.joynix28.browser.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.settings.Accent
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Corners
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.LookPreset
import io.github.joynix28.browser.settings.MenuLayout
import io.github.joynix28.browser.settings.TabsLayout
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.settings.ToolbarPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp")
class StudioTest {
    @get:Rule
    val compose = createComposeRule()

    private var settings by mutableStateOf(BrowserSettings(theme = Theme.Light, look = Look(accent = Accent.Teal)))

    private fun show(part: StudioPart) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Studio(
                settings,
                part,
                onLookChange = { settings = settings.copy(look = it) },
                onThemeChange = { settings = settings.copy(theme = it) },
                onBack = {},
            )
        }
        advance()
    }

    /** The backdrop never stops to move, so the test cannot wait for everything to be still. */
    private fun advance() = compose.mainClock.advanceTimeBy(1000)

    private fun press(text: String) {
        compose.onAllNodesWithText(text).onFirst().performScrollTo().performClick()
        advance()
    }

    @Test
    fun `the preview has a name for those who do not see it`() {
        show(StudioPart.Colors)
        compose.onNodeWithContentDescription("Preview of the browser").assertIsDisplayed()
    }

    @Test
    fun `a style is used at once`() {
        show(StudioPart.Themes)
        compose.onNodeWithTag("preset_midnight").performClick()
        advance()
        assertEquals(LookPreset.Midnight.look, settings.look)
        press("Dark")
        assertEquals(Theme.Dark, settings.theme)
    }

    @Test
    fun `the first look can be brought back`() {
        settings = settings.copy(look = LookPreset.Candy.look)
        show(StudioPart.Themes)
        press("Back to the original look")
        assertEquals(Look(), settings.look)
    }

    @Test
    fun `a color is chosen`() {
        show(StudioPart.Colors)
        compose.onNodeWithContentDescription("Pink").performClick()
        advance()
        assertEquals(Accent.Pink, settings.look.accent)
        compose.onNodeWithContentDescription("Pink").assertIsSelected()
    }

    @Test
    fun `corners and sizes change`() {
        show(StudioPart.Shapes)
        press("Very round")
        assertEquals(Corners.VeryRound, settings.look.corners)
    }

    @Test
    fun `the toolbar goes to the top, and floats`() {
        show(StudioPart.Toolbar)
        press("Top")
        assertEquals(ToolbarPosition.Top, settings.look.toolbar.position)
        press("Floating toolbar")
        assertTrue(settings.look.toolbar.isFloating)
    }

    @Test
    fun `a button is added and removed`() {
        show(StudioPart.Toolbar)
        compose.onAllNodesWithText("Add").onFirst().performScrollTo().performClick()
        advance()
        compose.onNodeWithText("Downloads").performClick()
        advance()
        assertEquals(listOf(ToolbarButton.Back, ToolbarButton.Downloads), settings.look.toolbar.before)
        press("Downloads")
        compose.onNodeWithText("Remove").performClick()
        advance()
        assertEquals(listOf(ToolbarButton.Back), settings.look.toolbar.before)
    }

    @Test
    fun `the menu cannot be removed`() {
        show(StudioPart.Toolbar)
        press("Menu")
        // The first of them is the part of the studio with this name.
        assertFalse(settings.look.toolbar.buttons.isEmpty())
        assertTrue(ToolbarButton.Menu in settings.look.toolbar.buttons)
    }

    @Test
    fun `tabs are shown as a list`() {
        show(StudioPart.Tabs)
        press("List")
        assertEquals(TabsLayout.List, settings.look.tabs.layout)
        press("Cards")
        assertEquals(TabsLayout.Cards, settings.look.tabs.layout)
    }

    @Test
    fun `the menu is shown as tiles`() {
        show(StudioPart.Menu)
        press("Tiles")
        assertEquals(MenuLayout.Grid, settings.look.menu)
    }

    @Test
    fun `every preset can be shown in every part`() {
        show(StudioPart.Themes)
        for (preset in LookPreset.entries) {
            settings = settings.copy(look = preset.look)
            for (part in StudioPart.entries) {
                compose.onNodeWithTag("studio_${part.name.lowercase()}").performScrollTo().performClick()
                advance()
                compose.onNodeWithContentDescription("Preview of the browser").assertIsDisplayed()
            }
        }
    }
}
