package io.github.joynix28.browser.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LookTest {
    private val other = Look(
        accent = Accent.Custom,
        customAccent = 0xFF112233.toInt(),
        icon = AppIcon.Dark,
        isBlack = true,
        toolbarPosition = ToolbarPosition.Top,
        toolbarLayout = ToolbarLayout.Simple,
        shortcut = null,
        showsWholeAddress = true,
        hasLargeButtons = true,
        tabsLayout = TabsLayout.List,
        home = HomeLook(showsShortcuts = false, showsClock = true, address = "https://example.org/"),
        gestures = Gestures(pullsToReload = false, hidesToolbar = true, swipesBetweenTabs = false, swipesUpToTabs = false),
    )

    @Test
    fun `a look is read as it was written`() = listOf(Look(), other).forEach { assertEquals(it, Look.fromJson(it.toJson())) }

    @Test
    fun `a look of a later version keeps what this one knows`() {
        val look = Look.fromJson("""{"accent":"Pink","tabsLayout":"Spiral","gestures":{"hidesToolbar":true,"shakes":true},"sound":"loud"}""")
        assertEquals(Look(accent = Accent.Pink, gestures = Gestures(hidesToolbar = true)), look)
    }

    @Test
    fun `a look of the first betas loses what is gone`() {
        val look = Look.fromJson("""{"accent":"Teal","corners":"Round","toolbar":{"before":["Back"],"after":["Menu"]},"isBlack":true}""")
        assertEquals(Look(isBlack = true), look)
    }

    @Test
    fun `what is not a look is none`() = listOf("", "null", "[]", "{", "\"Pink\"", "{\"home\":4}").forEach {
        assertNull(it, Look.fromJson(it))
    }

    @Test
    fun `a color of the user is never transparent`() =
        assertEquals(0xFF112233.toInt(), Look.fromJson("""{"accent":"Custom","customAccent":1122867}""")?.accentColor)
}
