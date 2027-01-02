// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.tabs

import io.github.joynix28.browser.engine.BROWSER_WINDOW
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.engine.Viewport
import io.github.joynix28.browser.settings.Tone
import io.github.joynix28.browser.settings.desktopUserAgent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * The open tabs, and the views of the engine that hold their pages.
 *
 * NB: All of this runs on the main thread.
 */
class TabManager(
    private val commands: EngineCommands,
    private val session: SessionStore,
    private val snapshotDirectory: File,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(TabsState())
    val state: StateFlow<TabsState> = _state.asStateFlow()

    private val _closed = MutableStateFlow<List<Tab>>(emptyList())

    /** The regular tabs that were closed since the browser started, the last one first. */
    val closed: StateFlow<List<Tab>> = _closed.asStateFlow()

    private val viewports = mutableMapOf<Int, Viewport>()

    /** The windows of web applications that are on the screen. */
    private val shownWindows = mutableSetOf<Int>()

    /** What the engine says to sites that it is, as long as the tab does not ask for the pages for computers. */
    private var userAgent: String? = null
    private var sentUserAgent: String? = null

    /** Whether new tabs ask for the pages for computers. */
    var opensDesktopSites = false
    private var prefersDark = false
    private var isEngineRunning = false
    var isInForeground = false
        private set
    private var nextId = 1L

    /** What the engine was asked to open in a view that it is still making. */
    private data class RequestedPage(val url: String, val navigation: String?)

    private val requested = mutableMapOf<Long, RequestedPage>()

    // --- The engine

    suspend fun restore(restoresTabs: Boolean) {
        val saved = if (restoresTabs) session.load() else TabsState(isRestored = true)
        nextId = maxOf(nextId, (saved.tabs.maxOfOrNull(Tab::id) ?: 0) + 1, (saved.groups.maxOfOrNull(TabGroup::id) ?: 0) + 1)
        // NB: A tab can be open by now, as when another application opened a page in the browser.
        _state.update { current ->
            TabsState(
                tabs = saved.tabs + current.tabs,
                selectedId = current.selectedId ?: saved.selectedId ?: saved.tabs.lastOrNull()?.id,
                isRestored = true,
                groups = saved.groups + current.groups,
            )
        }
        snapshotDirectory.listFiles().orEmpty().forEach { file ->
            val tab = file.nameWithoutExtension.toLongOrNull()?.let { _state.value.find(it) }
            if (tab == null) file.delete() else update(tab.id) { it.copy(snapshot = file) }
        }
        if (_state.value.tabs.none { it.window == BROWSER_WINDOW }) open(url = null) else openPageOfSelectedTab()
        keepSessionSaved(restoresTabs)
    }

    /** The tabs of the last session, without opening any. */
    suspend fun loadSaved(): List<Tab> = session.load().regular.map { tab ->
        tab.copy(snapshot = File(snapshotDirectory, "${tab.id}.png").takeIf(File::exists))
    }

    @OptIn(FlowPreview::class)
    private fun keepSessionSaved(savesTabs: Boolean) {
        if (!savesTabs) return
        scope.launch {
            state.filter { it.isRestored }
                .distinctUntilChangedBy { state -> Triple(state.selectedId, state.groups, state.regular.map { listOf(it.id, it.url, it.title, it.group) }) }
                .debounce(SAVE_DELAY_IN_MILLISECONDS)
                .collect(session::save)
        }
    }

    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.Started -> {
                isEngineRunning = true
                sentUserAgent = null
                openPageOfSelectedTab()
                _state.value.tabs.filter { it.window in shownWindows }.forEach(::openPage)
            }
            EngineEvent.Stopped -> {
                isEngineRunning = false
                requested.clear()
                _state.update { state -> state.copy(tabs = state.tabs.map { it.copy(viewId = null) }) }
            }
            is EngineEvent.TabCreated -> attachView(event)
            is EngineEvent.TabOpened -> adoptView(event)
            is EngineEvent.OpenUrls -> {
                val source = _state.value.findByView(event.sourceViewId)
                event.urls.forEach { url ->
                    open(url, event.isPrivate, select = event.activate, openedFrom = source?.id)
                }
            }
            is EngineEvent.OpenNavigation -> {
                val source = _state.value.findByView(event.sourceViewId)
                open(event.url, event.isPrivate, event.activate, source?.id, event.navigation)
            }
            is EngineEvent.TabActivated ->
                _state.value.findByView(event.viewId)?.let { if (it.window == BROWSER_WINDOW) select(it.id) }
            is EngineEvent.TabClosed -> _state.value.findByView(event.viewId)?.let { close(it.id) }
            is EngineEvent.TabChanged -> updateView(event.viewId) { tab ->
                // The engine still tells of the page before, until the server of the next one answers.
                val isThere = event.state.displayedUrl.isNotEmpty() && event.state.displayedUrl != tab.page.displayedUrl
                tab.copy(page = event.state, pendingUrl = tab.pendingUrl.takeUnless { isThere || !event.state.isLoading })
            }
            is EngineEvent.FullscreenChanged -> {
                updateView(event.viewId) { it.copy(isFullscreen = event.isFullscreen) }
                commands.setFullscreen(event.viewId, event.isFullscreen)
            }
            is EngineEvent.PageEdgesChanged -> updateView(event.viewId) { it.copy(edges = event.edges) }
            is EngineEvent.SnapshotTaken -> event.path?.let { path ->
                updateView(event.viewId) { it.copy(snapshot = File(path), snapshotTime = now()) }
            }
            else -> {}
        }
    }

    private fun attachView(event: EngineEvent.TabCreated) {
        val request = requested.remove(event.request)
        val tab = _state.value.find(event.request)
        if (event.viewId == null) {
            tab?.let { update(it.id) { failed -> failed.copy(page = failed.page.copy(hasCrashed = true)) } }
            return
        }
        // The user closed the tab before it had its page.
        if (tab == null) {
            commands.closeTab(event.viewId)
            return
        }
        update(tab.id) { it.copy(viewId = event.viewId) }
        // The user asked for another page before the view was there to load it.
        if (request != null && tab.url != request.url) commands.load(event.viewId, tab.url)
        if (_state.value.selectedId == tab.id) show(event.viewId)
        if (tab.window in shownWindows) commands.showTab(event.viewId, tab.window)
        putTabsToSleep()
    }

    /**
     * Takes their pages from the tabs that the user has not been in for the longest time. They load again once the user
     * comes back, with their history.
     *
     * NB: Android ends the oldest programs that an application started once there are more than 32 of them, and that takes
     *     the whole engine down. Each site that a page shows something of has two, as it is in a sandbox.
     */
    private fun putTabsToSleep() {
        val awake = _state.value.tabs.filter {
            it.viewId != null && it.id != _state.value.selectedId && !it.isBusy && it.window == BROWSER_WINDOW
        }
        for (tab in awake.sortedByDescending(Tab::lastUsed).drop(MAXIMUM_PAGES_IN_BACKGROUND)) {
            update(tab.id) { it.copy(viewId = null, page = it.page.copy(isLoading = false), isFullscreen = false) }
            tab.viewId?.let { commands.putTabToSleep(it, tab.id) }
        }
    }

    /** A page opened a tab, whose view the engine has made already. */
    private fun adoptView(event: EngineEvent.TabOpened) {
        val source = _state.value.findByView(event.sourceViewId)
        val tab = Tab(
            id = nextId++,
            isPrivate = event.isPrivate ?: source?.isPrivate ?: false,
            viewId = event.viewId,
            page = event.state,
            lastUsed = now(),
            openedFrom = source?.id,
            group = source?.group,
        )
        _state.value.findByView(event.viewId)?.let(::viewportOf)?.let { commands.setViewport(event.viewId, it) }
        _state.update { it.add(tab, select = false) }
        if (event.activate) select(tab.id)
        putTabsToSleep()
    }

    /** Asks the engine for the page of the selected tab, unless it has one. */
    private fun openPageOfSelectedTab(navigation: String? = null) {
        val tab = _state.value.selected ?: return
        openPage(tab, navigation)
        tab.viewId?.let(::show)
    }

    private fun openPage(tab: Tab, navigation: String? = null) {
        val viewport = viewportOf(tab) ?: return
        if (!isEngineRunning || tab.viewId != null || tab.id in requested || tab.isNewTab) return
        requested[tab.id] = RequestedPage(tab.url, navigation)
        if (tab.id == _state.value.selectedId) sendUserAgent()
        commands.openTab(
            request = tab.id,
            viewport = viewport,
            isPrivate = tab.isPrivate,
            prefersDark = prefersDark,
            url = tab.url,
            navigation = navigation,
            isNewAddress = tab.pendingUrl != null,
            window = tab.window,
        )
    }

    private fun show(viewId: Long) {
        if (isInForeground) commands.showTab(viewId)
    }

    // --- The user

    /** Opens a tab, which is a new tab without an address. Returns its ID. */
    fun open(
        url: String?,
        isPrivate: Boolean = false,
        select: Boolean = true,
        openedFrom: Long? = null,
        navigation: String? = null,
        group: Long? = null,
    ): Long {
        val id = nextId++
        val source = openedFrom?.let(_state.value::find)
        val tab = Tab(
            id = id,
            isPrivate = isPrivate,
            page = PageState(url = url.orEmpty(), displayedUrl = url.orEmpty()),
            lastUsed = now(),
            openedFrom = openedFrom,
            pendingUrl = url,
            isDesktop = source?.isDesktop ?: opensDesktopSites,
            group = (group ?: source?.group).takeUnless { isPrivate },
        )
        if (select) takeSnapshotOfSelectedTab()
        _state.update { it.add(tab, select = false) }
        // The navigation waits in the engine for the view, so a tab in the background gets its view at once.
        if (navigation != null) openPage(tab, navigation)
        if (select || _state.value.selectedId == id) select(id, takesSnapshot = false)
        return id
    }

    fun select(id: Long, takesSnapshot: Boolean = true) {
        val tab = _state.value.find(id) ?: return
        if (takesSnapshot && _state.value.selectedId != id) takeSnapshotOfSelectedTab()
        val previous = _state.value.selected
        _state.update { it.copy(selectedId = id).update(id) { selected -> selected.copy(lastUsed = now()) } }
        if (tab.viewId == null) previous?.viewId?.let(commands::hideTab)
        sendUserAgent()
        openPageOfSelectedTab()
    }

    /** Goes to the regular tab that the user was in last. */
    fun selectRegular() {
        val tab = _state.value.regular.maxByOrNull(Tab::lastUsed)
        if (tab != null) select(tab.id) else open(url = null)
    }

    fun close(id: Long) {
        val tab = _state.value.find(id) ?: return
        val wasSelected = _state.value.selectedId == id
        _state.update { it.close(id) }
        if (tab.viewId != null) commands.closeTab(tab.viewId) else commands.forgetTab(id)
        if (tab.isPrivate) {
            tab.snapshot?.delete()
            if (_state.value.private.isEmpty()) commands.endPrivateSession()
        } else if (!tab.isNewTab && tab.window == BROWSER_WINDOW) {
            val closedTab = tab.copy(viewId = null, page = tab.page.copy(isLoading = false), isFullscreen = false)
            _closed.update { (listOf(closedTab) + it).take(MAXIMUM_CLOSED_TABS) }
        }
        if (wasSelected) openPageOfSelectedTab()
    }

    fun closeAll(isPrivate: Boolean) {
        _state.value.run { if (isPrivate) private else regular }.forEach { close(it.id) }
    }

    fun forgetClosedTabs() {
        _closed.value = emptyList()
    }

    fun reopenClosedTab(id: Long? = _closed.value.firstOrNull()?.id) {
        val tab = _closed.value.find { it.id == id } ?: return
        _closed.update { tabs -> tabs.filterNot { it.id == id } }
        open(tab.url)
    }

    // --- Groups

    fun addGroup(name: String, tone: Tone, tabId: Long? = null): Long {
        val group = TabGroup(nextId++, name, tone)
        _state.update { it.copy(groups = it.groups + group) }
        if (tabId != null) putInGroup(tabId, group.id)
        return group.id
    }

    fun changeGroup(group: TabGroup) =
        _state.update { state -> state.copy(groups = state.groups.map { if (it.id == group.id) group else it }) }

    fun removeGroup(id: Long) = _state.update { it.removeGroup(id) }

    fun putInGroup(tabId: Long, group: Long?) = update(tabId) { it.copy(group = group) }

    fun move(id: Long, toIndex: Int) = _state.update { it.move(id, toIndex) }

    /** Goes to an address in a tab, which gets its page then if it had none. */
    fun load(id: Long, url: String) {
        val tab = _state.value.find(id) ?: return
        update(id) { it.copy(pendingUrl = url, page = it.page.copy(hasCrashed = false)) }
        if (tab.viewId != null) {
            commands.load(tab.viewId, url)
        } else if (_state.value.selectedId == id) {
            openPageOfSelectedTab()
        }
    }

    // --- Pages for computers

    /** The area that the page of a tab gets, once there is a window. */
    fun viewportOf(tab: Tab): Viewport? = viewports[tab.window]?.let { if (tab.isDesktop) it.forDesktopSite() else it }

    fun setDesktop(id: Long, isDesktop: Boolean) {
        val tab = _state.value.find(id) ?: return
        if (tab.isDesktop == isDesktop) return
        val changed = tab.copy(isDesktop = isDesktop)
        update(id) { it.copy(isDesktop = isDesktop) }
        sendUserAgent()
        if (tab.viewId == null) return
        viewportOf(changed)?.let { commands.setViewport(tab.viewId, it) }
        commands.reload(tab.viewId, bypassCache = true)
    }

    fun setUserAgent(userAgent: String) {
        this.userAgent = userAgent
        sendUserAgent()
    }

    /** The engine is the same to every site, so it changes along with the tab that the user is in. */
    private fun sendUserAgent() {
        val mobile = userAgent ?: return
        val wanted = if (_state.value.selected?.isDesktop == true) desktopUserAgent(mobile) else mobile
        if (wanted == sentUserAgent) return
        sentUserAgent = wanted
        commands.setUserAgent(wanted)
    }

    // --- The window

    fun setViewport(viewport: Viewport, window: Int = BROWSER_WINDOW) {
        val previous = viewports.put(window, viewport)
        if (previous == viewport) return
        // NB: The views of the tabs in the background get the size too, so that they need no other layout once shown.
        _state.value.tabs.filter { it.window == window }.forEach { tab ->
            val area = viewportOf(tab)
            if (tab.viewId != null && area != null) commands.setViewport(tab.viewId, area)
        }
        if (previous != null) return
        if (window == BROWSER_WINDOW) openPageOfSelectedTab() else _state.value.inWindow(window)?.let(::openPage)
    }

    // --- Web applications, which have a window and a tab of their own

    /** Opens an address in the window of a web application, unless it is open already. */
    fun openInWindow(window: Int, url: String) {
        if (_state.value.inWindow(window) != null) return
        val tab = Tab(
            id = nextId++,
            isPrivate = false,
            page = PageState(url = url, displayedUrl = url),
            lastUsed = now(),
            pendingUrl = url,
            window = window,
        )
        _state.update { it.copy(tabs = it.tabs + tab) }
        openPage(tab)
    }

    /** The window of a web application came to the screen, or went away. */
    fun setWindowShown(window: Int, isShown: Boolean) {
        if (isShown) shownWindows += window else shownWindows -= window
        val viewId = _state.value.inWindow(window)?.viewId ?: return
        if (isShown) commands.showTab(viewId, window) else commands.hideTab(viewId)
    }

    fun closeWindow(window: Int) {
        shownWindows -= window
        viewports -= window
        _state.value.inWindow(window)?.let { close(it.id) }
    }

    fun setPrefersDark(prefersDark: Boolean) {
        if (this.prefersDark == prefersDark) return
        this.prefersDark = prefersDark
        _state.value.tabs.mapNotNull(Tab::viewId).forEach { commands.setTheme(it, prefersDark) }
    }

    /** A browser in the background shows no page, so that the engine has nothing to paint then. */
    fun setInForeground(isInForeground: Boolean) {
        if (this.isInForeground == isInForeground) return
        this.isInForeground = isInForeground
        val viewId = _state.value.selected?.viewId ?: return
        if (isInForeground) commands.showTab(viewId) else commands.hideTab(viewId)
    }

    fun takeSnapshotOfSelectedTab() {
        val tab = _state.value.selected ?: return
        val viewId = tab.viewId ?: return
        if (tab.isNewTab || !isInForeground) return
        snapshotDirectory.mkdirs()
        commands.takeSnapshot(viewId, File(snapshotDirectory, "${tab.id}.png").path)
    }

    private fun update(id: Long, change: (Tab) -> Tab) = _state.update { it.update(id, change) }

    private fun updateView(viewId: Long, change: (Tab) -> Tab) {
        _state.value.findByView(viewId)?.let { update(it.id, change) }
    }

    private companion object {
        const val SAVE_DELAY_IN_MILLISECONDS = 500L
        const val MAXIMUM_CLOSED_TABS = 25
        const val MAXIMUM_PAGES_IN_BACKGROUND = 2
    }
}
