// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.home

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ShortcutStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "shortcuts.json") }
    private val news = Shortcut("News", "https://news.example.org/")
    private val mail = Shortcut("Mail", "https://mail.example.org/")

    private fun store() = ShortcutStore(file, CoroutineScope(Dispatchers.Unconfined))

    private fun waitForFile(text: String) {
        repeat(100) { if (file.exists() && text in file.readText()) return else Thread.sleep(20) }
        error("The file never had $text")
    }

    @Test
    fun `shortcuts are there again the next time`() {
        store().run {
            add(news)
            add(mail)
        }
        waitForFile("Mail")
        assertEquals(listOf(news, mail), runBlocking { store().load() })
    }

    @Test
    fun `a page is there once`() {
        val store = store()
        store.add(news)
        store.add(news.copy(title = "Newspaper"))
        assertEquals(listOf("Newspaper"), store.all.value.map(Shortcut::title))
    }

    @Test
    fun `a shortcut keeps its place when it gets another name`() {
        val store = store()
        store.add(news)
        store.add(mail)
        store.replace(news, news.copy(title = "Paper"))
        assertEquals(listOf("Paper", "Mail"), store.all.value.map(Shortcut::title))
        store.remove(mail)
        assertEquals(listOf("Paper"), store.all.value.map(Shortcut::title))
    }

    @Test
    fun `a damaged file leaves no shortcuts`() {
        file.writeText("[{\"title\":")
        assertEquals(emptyList<Shortcut>(), runBlocking { store().load() })
    }
}
