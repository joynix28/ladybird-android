// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.tabs

import androidx.compose.runtime.Immutable
import io.github.joynix28.browser.engine.BROWSER_WINDOW
import io.github.joynix28.browser.engine.PageEdges
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.pages.PageAddress
import java.io.File

/**
 * A tab of the browser.
 *
 * A tab only has a page once the user looks at it: one from an earlier session costs no memory until then.
 */
@Immutable
data class Tab(
    /** Stays the same for as long as the tab is open, also from one start of the browser to the next. */
    val id: Long,
    val isPrivate: Boolean,
    /** The view of the engine that holds the page, if there is one. */
    val viewId: Long? = null,
    val page: PageState = PageState(),
    val lastUsed: Long = 0,
    /** The tab that this one was opened from, which the user gets back to on closing it. */
    val openedFrom: Long? = null,
    val snapshot: File? = null,
    /** When the snapshot was taken, as its file keeps its name. */
    val snapshotTime: Long = 0,
    val isFullscreen: Boolean = false,
    /** Whether the page is the one that sites have for computers, and as wide as there. */
    val isDesktop: Boolean = false,
    /** The colors that the page has along its edges, once it showed something. */
    val edges: PageEdges? = null,
    /** The window that the tab is in, which is that of a web application if the tab is not one of the browser. */
    val window: Int = BROWSER_WINDOW,
    /** The address that the user asked for, until the page of another one is there. */
    val pendingUrl: String? = null,
    /** The group that the user put the tab in, if any. */
    val group: Long? = null,
) {
    val url: String
        get() = pendingUrl ?: page.displayedUrl.ifEmpty { page.url }

    val address: PageAddress
        get() = PageAddress(url)

    val isNewTab: Boolean
        get() = address.isNewTab

    val title: String
        get() = page.title.ifBlank { address.site }

    /** Whether the page does something that would stop along with it. */
    val isBusy: Boolean
        get() = page.indicators.isNotEmpty()
}

@Immutable
data class TabsState(
    val tabs: List<Tab> = emptyList(),
    val selectedId: Long? = null,
    /** Whether the tabs of the last session are known by now. */
    val isRestored: Boolean = false,
    val groups: List<TabGroup> = emptyList(),
) {
    val selected: Tab?
        get() = tabs.find { it.id == selectedId }

    val regular: List<Tab>
        get() = tabs.filter { !it.isPrivate && it.window == BROWSER_WINDOW }

    val private: List<Tab>
        get() = tabs.filter { it.isPrivate && it.window == BROWSER_WINDOW }

    fun find(id: Long): Tab? = tabs.find { it.id == id }

    /** The one tab of a web application. */
    fun inWindow(window: Int): Tab? = tabs.find { it.window == window }

    fun findByView(viewId: Long?): Tab? = if (viewId == null) null else tabs.find { it.viewId == viewId }

    /** The state with a changed tab. */
    fun update(id: Long, change: (Tab) -> Tab): TabsState =
        copy(tabs = tabs.map { tab -> if (tab.id == id) change(tab) else tab })

    /**
     * The state without a tab. Closing the selected tab selects the one that it was opened from, or else the one next to
     * it, and never goes from private to regular tabs while there are private ones.
     */
    fun close(id: Long): TabsState {
        val closed = find(id) ?: return this
        val remaining = tabs.filterNot { it.id == id }
        if (selectedId != id) return copy(tabs = remaining)
        val siblings = if (closed.isPrivate) private else regular
        val index = siblings.indexOfFirst { it.id == id }
        val next = remaining.find { it.id == closed.openedFrom && it.isPrivate == closed.isPrivate }
            ?: siblings.getOrNull(index + 1)
            ?: siblings.getOrNull(index - 1)
            ?: remaining.filter { it.window == BROWSER_WINDOW }.maxByOrNull(Tab::lastUsed)
        return copy(tabs = remaining, selectedId = next?.id)
    }

    fun groupOf(tab: Tab): TabGroup? = tab.group?.let { id -> groups.find { it.id == id } }

    /** The state without a group. Its tabs stay. */
    fun removeGroup(id: Long): TabsState =
        copy(groups = groups.filterNot { it.id == id }, tabs = tabs.map { if (it.group == id) it.copy(group = null) else it })

    /** The state with a tab added, next to the one that it was opened from. */
    fun add(tab: Tab, select: Boolean): TabsState {
        val siblingIndex = tabs.indexOfLast { it.id == tab.openedFrom || (tab.openedFrom != null && it.openedFrom == tab.openedFrom) }
        val index = if (siblingIndex >= 0) siblingIndex + 1 else tabs.size
        return copy(
            tabs = tabs.toMutableList().apply { add(index, tab) },
            selectedId = if (select || selectedId == null) tab.id else selectedId,
        )
    }

    fun move(id: Long, toIndex: Int): TabsState {
        val tab = find(id) ?: return this
        val remaining = tabs.filterNot { it.id == id }
        return copy(tabs = remaining.toMutableList().apply { add(toIndex.coerceIn(0, remaining.size), tab) })
    }
}
