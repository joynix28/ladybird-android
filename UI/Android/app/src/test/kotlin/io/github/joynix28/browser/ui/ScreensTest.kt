package io.github.joynix28.browser.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.engine.PermissionOutcome
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.pages.SearchEngineIcons
import io.github.joynix28.browser.settings.Accent
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.ui.theme.BrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp")
class ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    /** There is no network in a test, so every icon is the letter of its site. */
    private val icons = SearchEngineIcons(File(System.getProperty("java.io.tmpdir"), "icons").apply(::fill))

    private fun fill(directory: File) {
        directory.mkdirs()
        SearchEngine.entries.forEach { File(directory, it.name).writeBytes(byteArrayOf()) }
    }

    private fun show(content: @Composable () -> Unit) =
        compose.setContent { BrowserTheme(BrowserSettings(look = Look(accent = Accent.Turquoise)), content = content) }

    @Test
    fun `the introduction can be read to its end`() {
        var isDone = false
        show { WelcomeScreen(BrowserSettings(), icons, emptyList(), onChange = {}, onSwitchExtension = { _, _ -> }) { isDone = true } }
        compose.onNodeWithText("Search engine").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Ads and trackers").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Permissions").assertIsDisplayed()
        compose.onNodeWithText("Start browsing").performClick()
        assertEquals(true, isDone)
    }

    @Test
    fun `the introduction can be skipped`() {
        var isDone = false
        show { WelcomeScreen(BrowserSettings(), icons, emptyList(), onChange = {}, onSwitchExtension = { _, _ -> }) { isDone = true } }
        compose.onNodeWithTag("welcome_skip").performClick()
        assertEquals(true, isDone)
    }

    @Test
    fun `a permission names the site and what it asks for`() {
        val outcomes = mutableListOf<PermissionOutcome>()
        val question = Question.AskPermission(1, 2, Permission.Camera, "https://meet.example.com", isDeniedBySystem = false)
        show { PermissionSheet(question, outcomes::add) }
        compose.onNode(hasText("meet.example.com", substring = true)).assertIsDisplayed()
        compose.onNodeWithText("This time only").performClick()
        assertEquals(listOf(PermissionOutcome.AllowOnce), outcomes)
    }

    @Test
    fun `a permission that the system refuses cannot be given`() {
        val question = Question.AskPermission(1, 2, Permission.Camera, "https://meet.example.com", isDeniedBySystem = true)
        show { PermissionSheet(question) {} }
        compose.onNodeWithText("Allow").assertDoesNotExist()
        compose.onNodeWithText("OK").assertIsDisplayed()
    }
}
