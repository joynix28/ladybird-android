// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.tabs

import io.github.joynix28.browser.engine.PageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class TabsStateTest {
    private fun tab(id: Long, isPrivate: Boolean = false, openedFrom: Long? = null, lastUsed: Long = 0) =
        Tab(id, isPrivate, openedFrom = openedFrom, lastUsed = lastUsed, page = PageState(url = "https://example.com/$id"))

    private fun state(vararg tabs: Tab, selected: Long?) = TabsState(tabs.toList(), selected, isRestored = true)

    private val TabsState.ids: List<Long>
        get() = tabs.map(Tab::id)

    @Test
    fun `closing the selected tab selects the next one`() {
        assertEquals(3L, state(tab(1), tab(2), tab(3), selected = 2).close(2).selectedId)
    }

    @Test
    fun `closing the last tab of the list selects the one before`() {
        assertEquals(2L, state(tab(1), tab(2), tab(3), selected = 3).close(3).selectedId)
    }

    @Test
    fun `closing a tab goes back to the one that it was opened from`() {
        assertEquals(1L, state(tab(1), tab(2), tab(3, openedFrom = 1), tab(4), selected = 3).close(3).selectedId)
    }

    @Test
    fun `closing another tab keeps the selected one`() {
        assertEquals(1L, state(tab(1), tab(2), selected = 1).close(2).selectedId)
    }

    @Test
    fun `closing the only tab selects none`() {
        val closed = state(tab(1), selected = 1).close(1)
        assertNull(closed.selectedId)
        assertEquals(emptyList<Long>(), closed.ids)
    }

    @Test
    fun `closing a private tab stays with the private ones`() {
        val state = state(tab(1), tab(2, isPrivate = true), tab(3), tab(4, isPrivate = true), selected = 4)
        assertEquals(2L, state.close(4).selectedId)
    }

    @Test
    fun `closing the last private tab goes back to the regular tab used last`() {
        val state = state(tab(1, lastUsed = 5), tab(2, lastUsed = 9), tab(3, isPrivate = true), selected = 3)
        assertEquals(2L, state.close(3).selectedId)
    }

    @Test
    fun `a private tab is never left for the regular one that it was opened from while there are others`() {
        val state = state(tab(1), tab(2, isPrivate = true), tab(3, isPrivate = true, openedFrom = 1), selected = 3)
        assertEquals(2L, state.close(3).selectedId)
    }

    @Test
    fun `closing a tab that is not there changes nothing`() {
        val state = state(tab(1), selected = 1)
        assertSame(state, state.close(9))
    }

    @Test
    fun `a tab is added next to the one that it was opened from`() {
        val state = state(tab(1), tab(2), selected = 1).add(tab(3, openedFrom = 1), select = false)
        assertEquals(listOf(1L, 3L, 2L), state.ids)
        assertEquals(1L, state.selectedId)
    }

    @Test
    fun `tabs opened from the same one keep their order`() {
        val state = state(tab(1), tab(2), selected = 1)
            .add(tab(3, openedFrom = 1), select = false)
            .add(tab(4, openedFrom = 1), select = false)
        assertEquals(listOf(1L, 3L, 4L, 2L), state.ids)
    }

    @Test
    fun `other tabs are added at the end`() {
        val state = state(tab(1), tab(2), selected = 1).add(tab(3), select = true)
        assertEquals(listOf(1L, 2L, 3L), state.ids)
        assertEquals(3L, state.selectedId)
    }

    @Test
    fun `the first tab is selected`() {
        assertEquals(1L, TabsState().add(tab(1), select = false).selectedId)
    }

    @Test
    fun `tabs are moved`() {
        val state = state(tab(1), tab(2), tab(3), selected = 1)
        assertEquals(listOf(2L, 1L, 3L), state.move(1, 1).ids)
        assertEquals(listOf(2L, 3L, 1L), state.move(1, 99).ids)
        assertEquals(listOf(3L, 1L, 2L), state.move(3, -5).ids)
        assertSame(state, state.move(9, 0))
    }

    @Test
    fun `the address asked for is shown until the page is there`() {
        val page = PageState(url = "https://old.example/", displayedUrl = "https://old.example/")
        assertEquals("https://new.example/", Tab(1, false, page = page, pendingUrl = "https://new.example/").url)
        assertEquals("https://old.example/", Tab(1, false, page = page).url)
    }

    @Test
    fun `a page without a title is named after its site`() {
        assertEquals("example.com", Tab(1, false, page = PageState(url = "https://www.example.com/a")).title)
        assertEquals("Example", Tab(1, false, page = PageState(url = "https://www.example.com/a", title = "Example")).title)
    }
}
