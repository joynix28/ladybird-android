package io.github.joynix28.browser.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.settings.Accent
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.DownloadRemoval
import io.github.joynix28.browser.settings.LinkOpening
import io.github.joynix28.browser.settings.Shield
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.settings.ToolbarPosition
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
    private var settings = BrowserSettings()

    private val actions = object : SettingsActions {
        override fun open(screen: Screen) {}

        override fun openUrl(url: String) {}

        override fun change(change: (BrowserSettings) -> BrowserSettings) {
            settings = change(settings)
        }

        override fun goBack() {}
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
    fun `a color is chosen by its dot`() {
        showCustomize()
        scrollTo("accent_Purple")
        compose.onNodeWithTag("accent_Purple").performClick()
        assertEquals(Accent.Purple, settings.look.accent)
    }

    @Test
    fun `a shield can be taken down on its own`() {
        compose.setContent {
            BrowserTheme(settings) {
                ProtectionScreen(
                    settings,
                    blockedTotal = 12,
                    actions = object : ProtectionActions {
                        override fun change(change: (BrowserSettings) -> BrowserSettings) = actions.change(change)

                        override fun openLists() {}

                        override fun openRules() {}

                        override fun clearSiteData() {}
                    },
                    onBack = {},
                )
            }
        }
        compose.onNode(hasText("12 things", substring = true)).assertIsDisplayed()
        assertTrue(Shield.Ads in settings.protection.shields)
        scrollTo("shield_ads")
        compose.onNodeWithTag("shield_ads").performClick()
        assertFalse(Shield.Ads in settings.protection.shields)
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
