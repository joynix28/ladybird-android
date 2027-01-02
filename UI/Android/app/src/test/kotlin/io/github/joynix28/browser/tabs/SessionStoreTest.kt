// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.tabs

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.engine.PageState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SessionStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file: File
        get() = File(folder.root, "session.json")

    private fun tab(id: Long, url: String, isPrivate: Boolean = false) =
        Tab(id, isPrivate, page = PageState(url = url, title = "Title of $id"), lastUsed = id)

    @Test
    fun `tabs are read as they were written`() = runTest {
        val tabs = listOf(tab(1, "https://a.example/?q=\"é\""), tab(5, "https://b.example/"))
        SessionStore(file).save(TabsState(tabs, selectedId = 5))
        val restored = SessionStore(file).load()
        assertEquals(tabs.map { Triple(it.id, it.url, it.title) }, restored.tabs.map { Triple(it.id, it.url, it.title) })
        assertEquals(5L, restored.selectedId)
        assertTrue(restored.isRestored)
    }

    @Test
    fun `a selected tab that is not kept is not selected later`() = runTest {
        SessionStore(file).save(TabsState(listOf(tab(1, "https://a.example/"), tab(2, "https://b.example/", true)), 2))
        assertNull(SessionStore(file).load().selectedId)
    }

    @Test
    fun `there is a session without a file`() = runTest { assertTrue(SessionStore(file).load().tabs.isEmpty()) }

    @Test
    fun `files that are not readable do no harm`() = runTest {
        val contents = listOf(
            "", "{", "null", "[]", "42", "{}", """{"tabs":null}""", """{"tabs":[{}]}""", """{"tabs":[{"id":"x"}]}""",
            """{"tabs":[{"id":1,"url":5,"title":""}]}""", "\u0000\u0001",
        )
        for (content in contents) {
            file.writeText(content)
            SessionStore(file).load()
        }
    }

    @Test
    fun `members from a later version are left alone`() = runTest {
        file.writeText("""{"tabs":[{"id":1,"url":"https://a.example/","title":"A","new":true}],"selectedId":1,"new":{}}""")
        assertEquals("https://a.example/", SessionStore(file).load().selected?.url)
    }

    @Test
    fun `no number is used twice`() = runTest {
        file.writeText("""{"tabs":[{"id":1,"url":"https://a.example/","title":""},{"id":1,"url":"https://b.example/","title":""}]}""")
        assertEquals(1, SessionStore(file).load().tabs.size)
    }
}
