// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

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
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.ui.theme.BrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp")
class ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) =
        // NB: Water that moves would keep the test waiting for it to come to rest.
        compose.setContent { BrowserTheme(BrowserSettings(look = Look(isWaterMoving = false)), content = content) }

    @Test
    fun `the introduction can be read to its end`() {
        var isDone = false
        show { WelcomeScreen(BrowserSettings(look = Look(isWaterMoving = false)), emptyList(), onChange = {}, onSwitchExtension = { _, _ -> }) { isDone = true } }
        for (title in listOf("Welcome to the lagoon", "Pick a water", "The home page", "Search with", "The toolbar", "Fewer ads, fewer trackers", "Permissions")) {
            compose.onNodeWithText(title).assertIsDisplayed()
            compose.onNodeWithTag("welcome_next").performClick()
        }
        compose.onNodeWithText("The water is fine").assertIsDisplayed()
        compose.onNodeWithTag("welcome_next").performClick()
        assertEquals(true, isDone)
    }

    @Test
    fun `the introduction can be skipped`() {
        var isDone = false
        show { WelcomeScreen(BrowserSettings(), emptyList(), onChange = {}, onSwitchExtension = { _, _ -> }) { isDone = true } }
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
