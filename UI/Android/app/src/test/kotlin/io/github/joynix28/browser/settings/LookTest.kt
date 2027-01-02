// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LookTest {
    private val other = Look(
        water = Water.Custom,
        customColor = 0xFF112233.toInt(),
        isWaterMoving = false,
        icon = AppIcon.Deep,
        isBlack = true,
        toolbarPosition = ToolbarPosition.Top,
        toolbarLayout = ToolbarLayout.Simple,
        isToolbarFloating = true,
        toolbarButtons = listOf(Command.Share, Command.Menu),
        toolbarLabels = Labels.Names,
        hasHomeButton = false,
        showsWholeAddress = true,
        buttonSize = ButtonSize.Large,
        corners = Corners.Square,
        menuButtons = listOf(Command.Settings),
        menuLabels = Labels.Icons,
        tabsLayout = TabsLayout.List,
        home = HomeLook(WaterHeight.Low, listOf(HomeBlock.History), ButtonSize.Small, showsClock = true, address = "https://example.org/"),
        gestures = Gestures(pullsToReload = false, hidesToolbar = true, swipesBetweenTabs = false, swipesUpToTabs = false),
    )

    @Test
    fun `a look is read as it was written`() = listOf(Look(), other).forEach { assertEquals(it, Look.fromJson(it.toJson())) }

    @Test
    fun `a look of a later version keeps what this one knows`() {
        val text = """{"water":"Coral","tabsLayout":"Spiral","toolbarButtons":["Back","Teleport","Menu"],"gestures":{"hidesToolbar":true,"shakes":true},"sound":"loud"}"""
        val expected = Look(water = Water.Coral, toolbarButtons = listOf(Command.Back, Command.Menu), gestures = Gestures(hidesToolbar = true))
        assertEquals(expected, Look.fromJson(text))
    }

    @Test
    fun `what is not a look is none`() = listOf("", "null", "[]", "{", "\"Coral\"", "{\"home\":4}").forEach { assertNull(it, Look.fromJson(it)) }

    @Test
    fun `a color of the user is never transparent`() =
        assertEquals(0xFF112233.toInt(), Look.fromJson("""{"water":"Custom","customColor":1122867}""")?.customColor)
}
