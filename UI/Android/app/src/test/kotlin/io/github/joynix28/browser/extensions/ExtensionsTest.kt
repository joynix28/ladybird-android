// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.extensions

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.engine.jsonObjectOf
import io.github.joynix28.browser.engine.text
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.tabs.TabsState
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ExtensionsTest {
    @get:Rule
    val files = TemporaryFolder()

    private val sent = mutableListOf<String>()
    private val commands = EngineCommands { sent += it }

    private fun event(json: String): EngineEvent? = EngineEvent.parse(checkNotNull(jsonObjectOf(json)))

    // --- Packages

    @Test
    fun `a package says who it is and which version`() {
        val manifest = """{"manifest_version":3,"version":"10.6.19","browser_specific_settings":{"gecko":{"id":"firefox@ghostery.com"}}}"""
        assertEquals(ExtensionPackage("firefox@ghostery.com", "10.6.19"), ExtensionPackage.parse(manifest))
        assertEquals(ExtensionPackage("a@b", "1"), ExtensionPackage.parse("""{"version":"1","applications":{"gecko":{"id":"a@b"}}}"""))
        assertNull(ExtensionPackage.parse("""{"name":"no version"}"""))
        assertNull(ExtensionPackage.parse("not json"))
    }

    @Test
    fun `a file that is no package is not read as one`() {
        assertNull(ExtensionPackage.read(files.newFile("empty.xpi")))
        assertNull(ExtensionPackage.read(File(files.root, "missing.xpi")))
    }

    @Test
    fun `versions are compared number by number`() {
        assertTrue(isLaterVersion("10.6.19", "10.6.9"))
        assertTrue(isLaterVersion("10.6.1", "10.6"))
        assertTrue(isLaterVersion("2026.1103.1743", "2026.930.1"))
        assertFalse(isLaterVersion("10.6", "10.6.0"))
        assertFalse(isLaterVersion("9.99", "10.0"))
    }

    // --- Updates

    @Test
    fun `the latest version of an extension is read from the catalog of Mozilla`() {
        val answer = """{"current_version":{"version":"10.7.0","file":{"url":"https://addons.mozilla.org/firefox/downloads/file/1/a.xpi","hash":"sha256:abc"}}}"""
        assertEquals(
            ExtensionRelease("10.7.0", "https://addons.mozilla.org/firefox/downloads/file/1/a.xpi", "abc"),
            ExtensionUpdates.releaseOfMozilla(answer.encodeToByteArray()),
        )
        val elsewhere = answer.replace("https://addons.mozilla.org/", "https://example.com/")
        assertNull(ExtensionUpdates.releaseOfMozilla(elsewhere.encodeToByteArray()))
        assertNull(ExtensionUpdates.releaseOfMozilla("{}".encodeToByteArray()))
    }

    @Test
    fun `the latest version of an extension is read from the address of its release`() {
        val address = "https://github.com/uBlockOrigin/uBOL-home/releases/tag/2026.1103.1743"
        val release = ExtensionUpdates.releaseOfGitHub(address)
        assertEquals("2026.1103.1743", release?.version)
        assertEquals(
            "https://github.com/uBlockOrigin/uBOL-home/releases/download/2026.1103.1743/uBOLite_2026.1103.1743.firefox.signed.xpi",
            release?.url,
        )
        assertNull(ExtensionUpdates.releaseOfGitHub(null))
        assertNull(ExtensionUpdates.releaseOfGitHub("https://github.com/uBlockOrigin/uBOL-home/releases"))
        assertNull(ExtensionUpdates.releaseOfGitHub("https://github.com/uBlockOrigin/uBOL-home/releases/tag/../../evil"))
    }

    @Test
    fun `an extension that the user removed stays away`() {
        val removed = RemovedExtensions(File(files.root, "removed"))
        assertEquals(emptySet<String>(), removed.ids())
        removed.add("a@b")
        removed.add("c@d")
        assertEquals(setOf("a@b", "c@d"), RemovedExtensions(File(files.root, "removed")).ids())
        removed.remove("a@b")
        assertEquals(setOf("c@d"), removed.ids())
    }

    // --- What the engine tells

    @Test
    fun `installed extensions come with what they may do`() {
        val event = event(
            """{"event":"installedExtensions","extensions":[
                {"id":"a@b","name":"A","version":"1.0","enabled":true,"loaded":true,"privateBrowsingAllowed":true,"hasOptions":true,
                 "permissions":[{"heading":"Websites","lines":["Read and change every website you visit, including what you type"]}]},
                {"id":"c@d","name":"C","version":"2.0","enabled":true,"loaded":false,"loadError":"It is broken"},
                {"id":"e@f","name":"E","version":"3.0","removed":true},
                {"name":"without an id"}]}""",
        ) as EngineEvent.ExtensionsInstalled
        assertEquals(listOf("a@b", "c@d"), event.extensions.map { it.id })
        assertEquals("Websites", event.extensions[0].rights.single().heading)
        assertEquals("It is broken", event.extensions[1].error)
        assertFalse(event.extensions[1].isRunning)
    }

    @Test
    fun `a button shows what belongs to the page`() {
        val event = event(
            """{"event":"extensionButtons","buttons":[{"id":"a@b","name":"A","kind":1,"runsInPrivateTabs":true,
                "state":{"title":"A","badge":"","isEnabled":true},
                "tabs":[{"view":7,"state":{"title":"A","badge":"12","isEnabled":true,"icon":"AQID"}}]}]}""",
        ) as EngineEvent.ExtensionButtonsChanged
        val button = event.buttons.single()
        assertEquals("12", button.stateIn(7).badge)
        assertEquals("", button.stateIn(8).badge)
        assertEquals("", button.stateIn(null).badge)
        assertEquals(3, button.stateIn(7).icon(isDark = true)?.bytes?.size)
    }

    @Test
    fun `the question of an extension says who checked it`() {
        val question = event(
            """{"event":"question","id":4,"question":"extensionInstall","title":"A","version":"1","isSigned":true,
                "groups":[{"heading":"Other","lines":["Save its own data"]}]}""",
        )
        val install = (question as EngineEvent.QuestionAsked).question as Question.InstallExtension
        assertTrue(install.isSigned)
        assertFalse(install.isUpdate)
        assertEquals(listOf("Save its own data"), install.rights.single().lines)
        commands.answer(install, accepted = true)
        assertEquals("""{"command":"answer","id":4,"accepted":true}""", sent.single())
    }

    // --- The tabs

    private fun tab(id: Long, viewId: Long? = null, isPrivate: Boolean = false) = Tab(id, isPrivate, viewId)

    private fun lastReport() = checkNotNull(jsonObjectOf(sent.last())).jsonObject

    @Test
    fun `extensions hear of the tabs once for each change`() {
        val reports = TabReports(commands)
        val state = TabsState(listOf(tab(1, 10), tab(2), tab(3, 30)), selectedId = 3)
        reports.report(state)
        assertEquals("[10,null,30]", lastReport()["views"].toString())
        assertEquals("2", lastReport()["current"].toString())
        assertEquals("true", lastReport()["isFocused"].toString())
        reports.report(state)
        assertEquals(1, sent.size)
    }

    @Test
    fun `private tabs are a window of their own, which closes with the last of them`() {
        val reports = TabReports(commands)
        val regular = TabsState(listOf(tab(1, 10), tab(2, 20)), selectedId = 2)
        reports.report(regular)
        sent.clear()
        reports.report(regular.copy(tabs = regular.tabs + tab(3, 30, isPrivate = true), selectedId = 3))
        val (ofRegular, ofPrivate) = sent.map { checkNotNull(jsonObjectOf(it)) }
        // The regular window keeps the tab that the user was in.
        assertEquals("1", ofRegular["current"].toString())
        assertEquals("false", ofRegular["isFocused"].toString())
        assertEquals("[30]", ofPrivate["views"].toString())
        reports.report(regular)
        assertEquals("true", lastReport()["isClosing"].toString())
        assertEquals("reportTabs", lastReport().text("command"))
    }
}
