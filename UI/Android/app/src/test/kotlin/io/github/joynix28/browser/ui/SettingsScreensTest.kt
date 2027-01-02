// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.engine.InstalledExtension
import io.github.joynix28.browser.extensions.BundledExtension
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Command
import io.github.joynix28.browser.settings.DownloadRemoval
import io.github.joynix28.browser.settings.HttpsOnly
import io.github.joynix28.browser.settings.Labels
import io.github.joynix28.browser.settings.LinkOpening
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.Technology
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.settings.Water
import io.github.joynix28.browser.ui.theme.BrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp")
class SettingsScreensTest {
    @get:Rule
    val compose = createComposeRule()

    /** What the user has chosen by the end of a test. */
    private var settings = BrowserSettings(look = Look(isWaterMoving = false))

    private val actions = object : SettingsActions {
        override fun open(screen: Screen) {}

        override fun openUrl(url: String) {}

        override fun change(change: (BrowserSettings) -> BrowserSettings) {
            settings = change(settings)
        }

        override fun goBack() {}

        override fun leave() {}
    }

    private fun scrollTo(tag: String) {
        compose.onNodeWithTag("list").performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun showCustomize() = compose.setContent { BrowserTheme(settings) { CustomizeScreen(settings, actions) } }

    @Test
    fun `the theme is one of three`() {
        showCustomize()
        compose.onNodeWithTag("theme_System").assertIsSelected()
        compose.onNodeWithTag("theme_Dark").performClick()
        assertEquals(Theme.Dark, settings.theme)
    }

    @Test
    fun `the address bar can be at the top`() {
        showCustomize()
        scrollTo("toolbar_top")
        compose.onNodeWithTag("toolbar_top").performClick()
        assertEquals(ToolbarPosition.Top, settings.look.toolbarPosition)
    }

    @Test
    fun `the toolbar can be a simple one`() {
        showCustomize()
        scrollTo("layout_Simple")
        compose.onNodeWithTag("layout_Simple").performClick()
        assertEquals(ToolbarLayout.Simple, settings.look.toolbarLayout)
    }

    @Test
    fun `a water is chosen by its picture`() {
        showCustomize()
        compose.onNodeWithTag("water_Dusk").performClick()
        assertEquals(Water.Dusk, settings.look.water)
    }

    private fun showButtons() = compose.setContent { BrowserTheme(settings) { ButtonSettings(settings, actions) } }

    @Test
    fun `a button can be taken out of the toolbar and its place changed`() {
        showButtons()
        scrollTo("toolbar_button_Forward")
        compose.onNodeWithTag("toolbar_button_Forward").performClick()
        assertFalse(Command.Forward in settings.look.toolbarButtons)
        settings = BrowserSettings(look = Look(isWaterMoving = false))
        scrollTo("toolbar_button_NewTab_up")
        compose.onNodeWithTag("toolbar_button_NewTab_up").performClick()
        assertEquals(listOf(Command.Back, Command.NewTab, Command.Forward, Command.Tabs, Command.Menu), settings.look.toolbarButtons)
    }

    @Test
    fun `the button of the menu stays`() {
        showButtons()
        scrollTo("toolbar_button_Menu")
        compose.onNodeWithTag("toolbar_button_Menu").assertIsNotEnabled()
    }

    @Test
    fun `buttons can have names`() {
        showButtons()
        compose.onNodeWithTag("toolbar_labels_Names").performClick()
        assertEquals(Labels.Names, settings.look.toolbarLabels)
    }

    private fun extension(id: String, name: String) = InstalledExtension(
        id = id,
        name = name,
        version = "1.2",
        isEnabled = true,
        isRunning = true,
        isAllowedInPrivateTabs = true,
        hasOptions = true,
        error = null,
        rights = emptyList(),
    )

    @Test
    fun `a blocker can be turned off or opened from the protection`() {
        val changes = mutableListOf<Pair<String, Boolean>>()
        var opened: String? = null
        var isFinished = false
        compose.setContent {
            BrowserTheme(settings) {
                ProtectionScreen(
                    settings,
                    extensions = listOf(extension(BundledExtension.Ghostery.id, "Ghostery"), extension("notes@example.com", "Notes")),
                    isGhosteryWaiting = true,
                    actions = object : ProtectionActions {
                        override fun change(change: (BrowserSettings) -> BrowserSettings) = actions.change(change)

                        override fun setExtensionEnabled(id: String, isEnabled: Boolean) {
                            changes += id to isEnabled
                        }

                        override fun openExtension(id: String) {
                            opened = id
                        }

                        override fun finishGhostery() {
                            isFinished = true
                        }

                        override fun open(screen: Screen) {}
                    },
                    onBack = {},
                )
            }
        }
        compose.onNodeWithText("Notes").assertDoesNotExist()
        compose.onNodeWithText("Ghostery").performClick()
        assertEquals(BundledExtension.Ghostery.id, opened)
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        assertEquals(listOf(BundledExtension.Ghostery.id to false), changes)
        compose.onNodeWithTag("ghostery_start").performClick()
        assertTrue(isFinished)
        scrollTo("https_only")
        compose.onNodeWithTag("https_only").performClick()
        compose.onNodeWithText("In all tabs").performClick()
        assertEquals(HttpsOnly.Everywhere, settings.protection.httpsOnly)
    }

    @Test
    fun `a choice in a question closes it`() {
        var chosen: LinkOpening? = null
        var isOpen = true
        compose.setContent {
            BrowserTheme(settings) {
                ChoiceDialog("Links", LinkOpening.entries, LinkOpening.Ask, { it.name }, { isOpen = false }) { chosen = it }
            }
        }
        compose.onNodeWithText("Never").performClick()
        assertEquals(LinkOpening.Never, chosen)
        assertFalse(isOpen)
    }

    @Test
    fun `what becomes of a file is asked for to start with`() = assertEquals(DownloadRemoval.Ask, BrowserSettings().downloadRemoval)
}
