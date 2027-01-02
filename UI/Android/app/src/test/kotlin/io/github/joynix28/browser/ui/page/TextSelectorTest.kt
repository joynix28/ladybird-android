// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.page

import io.github.joynix28.browser.engine.ContextMenu
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.InputMethodState
import io.github.joynix28.browser.engine.PageInput.Touch
import io.github.joynix28.browser.engine.SelectionEnd
import io.github.joynix28.browser.engine.TextSelection
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSelectorTest {
    private val sent = mutableListOf<String>()
    private val selector = TextSelector(
        EngineCommands { text ->
            val command = Json.parseToJsonElement(text).jsonObject
            val action = command["action"]?.jsonPrimitive?.int ?: command["handle"]?.jsonPrimitive?.content
            sent += listOfNotNull(command["command"]?.jsonPrimitive?.content, action).joinToString(" ")
        },
    )
    private val selection = TextSelection(SelectionEnd(10, 20, 30), SelectionEnd(90, 20, 30))

    private fun menu(link: String? = null, text: String? = null, isEditable: Boolean = false) =
        ContextMenu(1, 5, 5, isEditable, text, link, null, canCopyImage = false, media = null)

    private fun select(touch: Touch) = "selectText ${touch.ordinal}"

    @Test
    fun `a long press on a word selects it`() {
        selector.onLongPress(VIEW, 5f, 5f)
        selector.onDrag(Touch.Up, 5f, 5f)
        assertTrue(selector.onMenu(VIEW, menu()))
        assertEquals(listOf("secondaryClick", select(Touch.Down), select(Touch.Up), "requestSelection"), sent)
        selector.onState(InputMethodState(selection = selection))
        assertEquals(selection, selector.selection)
        assertTrue(selector.isWanted)
        assertFalse(selector.isMoving)
    }

    @Test
    fun `a finger that goes on takes more words`() {
        selector.onLongPress(VIEW, 5f, 5f)
        selector.onDrag(Touch.Move, 40f, 5f)
        selector.onMenu(VIEW, menu())
        selector.onDrag(Touch.Move, 80f, 5f)
        assertTrue(selector.isMoving)
        selector.onDrag(Touch.Up, 80f, 5f)
        val moves = listOf(select(Touch.Down), select(Touch.Move), select(Touch.Move), select(Touch.Up), "requestSelection")
        assertEquals(listOf("secondaryClick") + moves, sent)
        assertFalse(selector.isMoving)
    }

    @Test
    fun `a link has a menu of its own`() {
        selector.onLongPress(VIEW, 5f, 5f)
        assertFalse(selector.onMenu(VIEW, menu(link = "https://example.org/")))
        assertFalse(selector.isWanted)
        assertEquals(listOf("secondaryClick"), sent)
    }

    @Test
    fun `a long press on selected text keeps it`() {
        selector.onLongPress(VIEW, 5f, 5f)
        assertTrue(selector.onMenu(VIEW, menu(text = "word")))
        assertEquals(listOf("secondaryClick", "requestSelection"), sent)
    }

    @Test
    fun `the end that the finger took is the one that moves`() {
        selector.moveHandle(VIEW, EngineCommands.SelectionHandle.End, 100f, 30f)
        selector.moveHandle(VIEW, EngineCommands.SelectionHandle.Moving, 120f, 30f)
        selector.endHandle(VIEW)
        assertEquals(listOf("moveSelectionHandle end", "moveSelectionHandle moving", "requestSelection"), sent)
    }

    @Test
    fun `text that is no longer selected has no handles`() {
        selector.onLongPress(VIEW, 5f, 5f)
        selector.onDrag(Touch.Up, 5f, 5f)
        selector.onMenu(VIEW, menu())
        selector.onState(InputMethodState(selection = selection))
        selector.onState(InputMethodState())
        assertNull(selector.selection)
        assertFalse(selector.isWanted)
    }

    @Test
    fun `an empty field can still be pasted into`() {
        selector.onLongPress(VIEW, 5f, 5f)
        selector.onDrag(Touch.Up, 5f, 5f)
        selector.onMenu(VIEW, menu(isEditable = true))
        selector.onState(InputMethodState(isEnabled = true))
        assertTrue(selector.isWanted)
        assertTrue(selector.isEditable)
    }

    @Test
    fun `the text goes to whoever asked for it`() {
        var text: String? = null
        selector.onState(InputMethodState(selection = selection))
        selector.withText(VIEW) { text = it }
        assertTrue(selector.onMenu(VIEW, menu(text = "two words")))
        assertEquals("two words", text)
    }

    private companion object {
        const val VIEW = 7L
    }
}
