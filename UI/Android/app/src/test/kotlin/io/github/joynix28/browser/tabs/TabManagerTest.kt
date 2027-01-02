// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.tabs

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.engine.Viewport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TabManagerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val sent = mutableListOf<JsonObject>()
    private val viewport = Viewport(1080, 2000, 3.0, 120f)
    private var time = 0L

    private val sentNames: List<String>
        get() = sent.map { it.getValue("command").jsonPrimitive.content }

    /** The pages that are open, without the tabs that have none yet. */
    private val TabManager.urls: List<String>
        get() = state.value.tabs.filterNot(Tab::isNewTab).map(Tab::url)

    private fun TestScope.manager(): TabManager = TabManager(
        commands = EngineCommands { sent += Json.parseToJsonElement(it).jsonObject },
        session = SessionStore(File(folder.root, "session.json"), StandardTestDispatcher(testScheduler)),
        snapshotDirectory = File(folder.root, "snapshots"),
        scope = backgroundScope,
        now = { ++time },
    )

    /** A browser whose window is open and whose engine runs. */
    private suspend fun TestScope.runningManager() = manager().apply {
        restore(restoresTabs = true)
        setViewport(viewport)
        setInForeground(true)
        handle(EngineEvent.Started("Mozilla/5.0", isSandboxDisabled = true, paintsWithGpu = false))
    }

    /** The open tabs are written down a moment after they change. */
    private fun TestScope.waitForSession() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    /** Does what the engine does once it is asked for a tab. */
    private fun TabManager.createRequestedViews(firstView: Long = 100) {
        sent.filter { it["command"]?.jsonPrimitive?.content == "openTab" }.forEachIndexed { index, command ->
            val request = command.getValue("request").jsonPrimitive.long
            handle(EngineEvent.TabCreated(request, firstView + index, PageState()))
        }
        sent.removeAll { it["command"]?.jsonPrimitive?.content == "openTab" }
    }

    @Test
    fun `an address is opened in a view of the engine`() = runTest {
        val tabs = runningManager()
        val id = tabs.open("https://example.com/")
        assertEquals("https://example.com/", sent.single().getValue("url").jsonPrimitive.content)
        tabs.createRequestedViews()
        assertEquals(100L, tabs.state.value.find(id)?.viewId)
        assertEquals(listOf("showTab"), sentNames)
    }

    private fun JsonObject.ratio() = getValue("devicePixelRatio").jsonPrimitive.content.toDouble()

    @Test
    fun `a page for computers is as wide as there, and says so to the site`() = runTest {
        val tabs = runningManager()
        tabs.setUserAgent("Mozilla/5.0 (Linux; Android 10; K) Ladybird/1.0 Mobile Safari/537.36")
        val id = tabs.open("https://example.com/")
        tabs.createRequestedViews()
        sent.clear()
        tabs.setDesktop(id, true)
        assertEquals(listOf("setUserAgent", "setViewport", "reload"), sentNames)
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) Ladybird/1.0 Safari/537.36",
            sent.first().getValue("userAgent").jsonPrimitive.content,
        )
        assertEquals(1100.0, 1080 / sent[1].ratio(), 0.5)
        sent.clear()
        tabs.setDesktop(id, false)
        assertEquals(3.0, sent[1].ratio(), 0.0)
    }

    @Test
    fun `a web application has a tab that the browser does not show`() = runTest {
        val tabs = runningManager()
        val id = tabs.open("https://example.com/")
        tabs.createRequestedViews()
        sent.clear()
        tabs.openInWindow(3, "https://app.example/")
        assertEquals(emptyList<String>(), sentNames)
        tabs.setWindowShown(3, true)
        tabs.setViewport(viewport, window = 3)
        assertEquals("3", sent.single().getValue("window").jsonPrimitive.content)
        tabs.createRequestedViews(firstView = 200)
        assertEquals("3", sent.single().getValue("window").jsonPrimitive.content)
        assertEquals(listOf("showTab"), sentNames)
        assertEquals(id, tabs.state.value.selectedId)
        assertEquals(false, tabs.state.value.regular.any { it.window == 3 })

        tabs.closeWindow(3)
        assertEquals(id, tabs.state.value.selectedId)
        assertEquals(null, tabs.state.value.inWindow(3))
        assertEquals(emptyList<Tab>(), tabs.closed.value)
    }

    @Test
    fun `each tab has its own kind of pages`() = runTest {
        val tabs = runningManager()
        tabs.setUserAgent("(Linux; Android 10; K) Mobile Safari")
        val first = tabs.open("https://example.com/1")
        tabs.open("https://example.com/2")
        tabs.createRequestedViews()
        tabs.setDesktop(first, true)
        sent.clear()
        tabs.select(first)
        assertEquals("(X11; Linux x86_64) Safari", sent.single { "userAgent" in it }.getValue("userAgent").jsonPrimitive.content)
        val third = tabs.open("https://example.com/3", openedFrom = first)
        assertEquals(true, tabs.state.value.find(third)?.isDesktop)
        val fourth = tabs.open("https://example.com/4")
        assertEquals(false, tabs.state.value.find(fourth)?.isDesktop)
    }

    @Test
    fun `new tabs can ask for the pages for computers`() = runTest {
        val tabs = runningManager()
        tabs.opensDesktopSites = true
        tabs.open("https://example.com/")
        assertEquals(1100.0, 1080 / sent.single { it.getValue("command").jsonPrimitive.content == "openTab" }.ratio(), 0.5)
    }

    @Test
    fun `a new tab needs no view`() = runTest {
        val tabs = runningManager()
        tabs.open(url = null)
        assertEquals(emptyList<String>(), sentNames)
        assertTrue(tabs.state.value.selected!!.isNewTab)
    }

    @Test
    fun `an address typed into a new tab gives it a view`() = runTest {
        val tabs = runningManager()
        val id = tabs.open(url = null)
        tabs.load(id, "https://example.com/")
        assertEquals(listOf("openTab"), sentNames)
        assertEquals("https://example.com/", tabs.state.value.selected?.url)
    }

    @Test
    fun `tabs wait for the engine and for the window`() = runTest {
        val tabs = manager()
        tabs.open("https://example.com/")
        assertEquals(emptyList<String>(), sentNames)
        tabs.handle(EngineEvent.Started("", isSandboxDisabled = true, paintsWithGpu = false))
        assertEquals(emptyList<String>(), sentNames)
        tabs.setViewport(viewport)
        assertEquals(listOf("openTab"), sentNames)
    }

    @Test
    fun `a view is asked for once`() = runTest {
        val tabs = runningManager()
        val id = tabs.open("https://example.com/")
        tabs.select(id)
        tabs.select(id)
        assertEquals(1, sentNames.count { it == "openTab" })
    }

    @Test
    fun `a tab that was closed before it had its view leaves none behind`() = runTest {
        val tabs = runningManager()
        val id = tabs.open("https://example.com/")
        tabs.close(id)
        tabs.handle(EngineEvent.TabCreated(id, 100, PageState()))
        assertEquals("closeTab", sentNames.last())
        assertEquals(emptyList<String>(), tabs.urls)
    }

    @Test
    fun `an address asked for before the view was there is loaded`() = runTest {
        val tabs = runningManager()
        val id = tabs.open("https://first.example/")
        tabs.load(id, "https://second.example/")
        tabs.createRequestedViews()
        assertEquals("https://second.example/", sent.first { it["command"]?.jsonPrimitive?.content == "load" }["url"]?.jsonPrimitive?.content)
    }

    @Test
    fun `the tabs of the last session are there, but only the selected one has a page`() = runTest {
        val first = runningManager()
        first.open("https://a.example/")
        val second = first.open("https://b.example/")
        waitForSession()

        sent.clear()
        val tabs = runningManager()
        assertEquals(listOf("https://a.example/", "https://b.example/"), tabs.urls)
        assertEquals(second, tabs.state.value.selectedId)
        assertEquals(1, sentNames.count { it == "openTab" })
    }

    @Test
    fun `private tabs are never kept`() = runTest {
        val first = runningManager()
        first.open("https://secret.example/", isPrivate = true)
        first.open("https://a.example/")
        waitForSession()
        assertFalse(File(folder.root, "session.json").readText().contains("secret"))
        assertEquals(listOf("https://a.example/"), runningManager().urls)
    }

    @Test
    fun `new tabs do not reuse the numbers of old ones`() = runTest {
        val old = runningManager().run { List(3) { open("https://example.com/$it") } }
        waitForSession()
        val new = runningManager().open("https://example.com/new")
        assertFalse(new in old)
    }

    @Test
    fun `a page that another application opened is selected after the session is there`() = runTest {
        runningManager().open("https://old.example/")
        waitForSession()
        val tabs = manager()
        val id = tabs.open("https://new.example/")
        tabs.restore(restoresTabs = true)
        assertEquals(id, tabs.state.value.selectedId)
        assertEquals(2, tabs.state.value.tabs.size)
    }

    @Test
    fun `tabs are only restored if the user wants so`() = runTest {
        runningManager().open("https://old.example/")
        waitForSession()
        val tabs = manager().apply { restore(restoresTabs = false) }
        assertEquals(listOf(""), tabs.state.value.tabs.map(Tab::url))
        assertTrue(tabs.state.value.isRestored)
    }

    @Test
    fun `the session of private tabs ends with the last of them`() = runTest {
        val tabs = runningManager()
        val first = tabs.open("https://a.example/", isPrivate = true)
        val second = tabs.open("https://b.example/", isPrivate = true)
        tabs.close(first)
        assertFalse("endPrivateSession" in sentNames)
        tabs.close(second)
        assertTrue("endPrivateSession" in sentNames)
    }

    @Test
    fun `closed tabs can be opened again, but private ones cannot`() = runTest {
        val tabs = runningManager()
        tabs.close(tabs.open("https://a.example/"))
        tabs.close(tabs.open("https://secret.example/", isPrivate = true))
        tabs.close(tabs.open(url = null))
        assertEquals(listOf("https://a.example/"), tabs.closed.value.map(Tab::url))
        tabs.reopenClosedTab()
        assertEquals("https://a.example/", tabs.state.value.selected?.url)
        assertTrue(tabs.closed.value.isEmpty())
    }

    @Test
    fun `all tabs of a kind are closed`() = runTest {
        val tabs = runningManager()
        tabs.open("https://a.example/")
        tabs.open("https://b.example/", isPrivate = true)
        tabs.open("https://c.example/", isPrivate = true)
        tabs.closeAll(isPrivate = true)
        assertEquals(listOf("https://a.example/"), tabs.urls)
    }

    @Test
    fun `a page that opens another gets a tab next to it`() = runTest {
        val tabs = runningManager()
        tabs.open("https://a.example/")
        tabs.createRequestedViews()
        tabs.open("https://z.example/", select = false)
        tabs.handle(EngineEvent.TabOpened(200, 100, activate = true, isPrivate = null, state = PageState(url = "https://b.example/")))
        assertEquals(
            listOf("https://a.example/", "https://b.example/", "https://z.example/"),
            tabs.urls,
        )
        assertEquals(200L, tabs.state.value.selected?.viewId)
    }

    @Test
    fun `what a private page opens is private`() = runTest {
        val tabs = runningManager()
        tabs.open("https://a.example/", isPrivate = true)
        tabs.createRequestedViews()
        tabs.handle(EngineEvent.TabOpened(200, 100, activate = true, isPrivate = null, state = PageState()))
        assertTrue(tabs.state.value.findByView(200)!!.isPrivate)
    }

    @Test
    fun `the address asked for stays until the page of it is there`() = runTest {
        val tabs = runningManager()
        val id = tabs.open("https://a.example/")
        tabs.createRequestedViews()
        fun change(url: String, isLoading: Boolean) =
            tabs.handle(EngineEvent.TabChanged(100, PageState(url = url, displayedUrl = url, isLoading = isLoading)))
        change("https://a.example/", isLoading = false)
        assertNull(tabs.state.value.find(id)?.pendingUrl)
        tabs.load(id, "https://b.example/")
        change("https://a.example/", isLoading = true)
        assertEquals("https://b.example/", tabs.state.value.find(id)?.url)
        change("https://b.example/", isLoading = true)
        assertNull(tabs.state.value.find(id)?.pendingUrl)
    }

    @Test
    fun `a browser in the background shows nothing`() = runTest {
        val tabs = runningManager()
        tabs.open("https://a.example/")
        tabs.createRequestedViews()
        sent.clear()
        tabs.setInForeground(false)
        tabs.setInForeground(false)
        tabs.setInForeground(true)
        assertEquals(listOf("hideTab", "showTab"), sentNames)
    }

    @Test
    fun `every view has the size of the window`() = runTest {
        val tabs = runningManager()
        tabs.open("https://a.example/")
        tabs.open("https://b.example/")
        tabs.createRequestedViews()
        sent.clear()
        tabs.setViewport(viewport)
        assertEquals(emptyList<String>(), sentNames)
        tabs.setViewport(viewport.copy(width = 2000, height = 1080))
        assertEquals(listOf("setViewport", "setViewport"), sentNames)
    }

    @Test
    fun `tabs lose their views with the engine`() = runTest {
        val tabs = runningManager()
        tabs.open("https://a.example/")
        tabs.createRequestedViews()
        tabs.handle(EngineEvent.Stopped)
        assertNull(tabs.state.value.selected?.viewId)
        assertNotNull(tabs.state.value.selected)
    }

    @Test
    fun `a page that a tab was hidden for is shown in its place`() = runTest {
        val tabs = runningManager()
        val first = tabs.open("https://a.example/")
        tabs.createRequestedViews()
        tabs.open(url = null)
        assertTrue("hideTab" in sentNames)
        sent.clear()
        tabs.select(first)
        assertEquals(listOf("showTab"), sentNames)
    }

    private val JsonObject.name: String
        get() = getValue("command").jsonPrimitive.content

    /** Opens a tab and has the engine make its view, which gets a number of its own. */
    private fun TabManager.openPage(number: Int): Long {
        val id = open("https://example.com/$number")
        createRequestedViews(firstView = 1000L + number)
        return id
    }

    @Test
    fun `the tabs that were left the longest ago lose their pages`() = runTest {
        val tabs = runningManager()
        val ids = (1..5).map { tabs.openPage(it) }
        assertEquals(ids.takeLast(3), tabs.state.value.tabs.filter { it.viewId != null }.map(Tab::id))
        val asleep = sent.filter { it.name == "putTabToSleep" }.map { it.getValue("tab").jsonPrimitive.long }
        assertEquals(ids.take(2), asleep)
    }

    @Test
    fun `a tab that plays something keeps its page`() = runTest {
        val tabs = runningManager()
        val first = tabs.openPage(1)
        val state = PageState(url = "https://example.com/1", indicators = setOf(PageState.Indicator.PlayingAudio))
        tabs.handle(EngineEvent.TabChanged(1001, state))
        for (number in 2..6) tabs.openPage(number)
        assertEquals(1001L, tabs.state.value.find(first)?.viewId)
    }

    @Test
    fun `a tab that slept comes back with what it showed, unless the user goes elsewhere`() = runTest {
        val tabs = runningManager()
        val first = tabs.openPage(1)
        tabs.handle(EngineEvent.TabChanged(1001, PageState(url = "https://example.com/1", displayedUrl = "https://example.com/1")))
        for (number in 2..5) tabs.openPage(number)
        assertNull(tabs.state.value.find(first)?.viewId)
        sent.clear()
        tabs.select(first)
        assertEquals("false", sent.single { it.name == "openTab" }.getValue("isNewAddress").jsonPrimitive.content)
    }

    @Test
    fun `the engine forgets a tab that is closed in its sleep`() = runTest {
        val tabs = runningManager()
        val first = tabs.openPage(1)
        for (number in 2..5) tabs.openPage(number)
        sent.clear()
        tabs.close(first)
        assertEquals(first, sent.single { it.name == "forgetTab" }.getValue("tab").jsonPrimitive.long)
    }
}
