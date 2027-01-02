// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        BrowserDatabase::class.java,
    ).allowMainThreadQueries().build()

    private val history = database.history()
    private val bookmarks = database.bookmarks()

    @After
    fun close() = database.close()

    private fun bookmark(url: String, title: String, createdAt: Long = 0) = Bookmark(url = url, title = title, createdAt = createdAt)

    @Test
    fun `visits of a page are counted`() = runBlocking {
        history.record("https://a.example/", "A", 1)
        history.record("https://a.example/", "A, later", 5)
        assertEquals(listOf(HistoryEntry("https://a.example/", "A, later", 5, 2)), history.latest(10).first())
    }

    @Test
    fun `a visit without a title keeps the one that is known`() = runBlocking {
        history.record("https://a.example/", "A", 1)
        history.record("https://a.example/", "", 2)
        assertEquals("A", history.latest(1).first().single().title)
    }

    @Test
    fun `the last visit comes first`() = runBlocking {
        history.record("https://a.example/", "A", 1)
        history.record("https://b.example/", "B", 2)
        history.record("https://a.example/", "A", 3)
        assertEquals(listOf("A", "B"), history.latest(10).first().map(HistoryEntry::title))
    }

    @Test
    fun `the history is cleared from a time on`() = runBlocking {
        history.record("https://a.example/", "A", 10)
        history.record("https://b.example/", "B", 20)
        history.removeSince(15)
        assertEquals(listOf("A"), history.latest(10).first().map(HistoryEntry::title))
        history.removeSince(0)
        assertEquals(emptyList<HistoryEntry>(), history.latest(10).first())
    }

    @Test
    fun `pages are found by parts of their address and of their title`() = runBlocking {
        history.record("https://news.example/", "Headlines", 1)
        assertEquals(1, history.search(escapeForLike("NEWS"), 10).size)
        assertEquals(1, history.search(escapeForLike("headl"), 10).size)
        assertEquals(0, history.search(escapeForLike("weather"), 10).size)
    }

    @Test
    fun `characters with a meaning to the database are only characters`() = runBlocking {
        history.record("https://a.example/100%25", "100% sure", 1)
        history.record("https://a.example/other", "snake_case", 2)
        history.record("https://a.example/back", "back\\slash", 3)
        assertEquals(listOf("100% sure"), history.search(escapeForLike("100%"), 10).map(HistoryEntry::title))
        assertEquals(listOf("snake_case"), history.search(escapeForLike("_"), 10).map(HistoryEntry::title))
        assertEquals(listOf("back\\slash"), history.search(escapeForLike("\\"), 10).map(HistoryEntry::title))
        assertEquals(0, history.search(escapeForLike("' OR 1=1 --"), 10).size)
    }

    @Test
    fun `a page is bookmarked once`() = runBlocking {
        bookmarks.add(bookmark("https://a.example/", "A"))
        bookmarks.add(bookmark("https://a.example/", "A again"))
        assertEquals(listOf("A again"), bookmarks.all().first().map(Bookmark::title))
    }

    @Test
    fun `bookmarks are added, changed and removed`() = runBlocking {
        bookmarks.add(bookmark("https://a.example/", "A", 1))
        bookmarks.add(bookmark("https://b.example/", "B", 2))
        assertTrue(bookmarks.contains("https://a.example/").first())
        bookmarks.update(bookmarks.all().first().first().copy(title = "Renamed"))
        assertEquals(listOf("Renamed", "B"), bookmarks.all().first().map(Bookmark::title))
        bookmarks.remove("https://a.example/")
        assertFalse(bookmarks.contains("https://a.example/").first())
    }

    @Test
    fun `a site has one icon`() = runBlocking {
        val icons = database.icons()
        icons.put(SiteIcon("a.example", byteArrayOf(1)))
        icons.put(SiteIcon("a.example", byteArrayOf(2)))
        assertEquals(listOf(SiteIcon("a.example", byteArrayOf(2))), icons.all().first())
        icons.removeAll()
        assertEquals(emptyList<SiteIcon>(), icons.all().first())
    }

    @Test
    fun `finished downloads are listed until they are removed`() = runBlocking {
        val downloads = database.downloads()
        val file = FinishedDownload(0, "a.pdf", "https://a.example/a.pdf", 10, "application/pdf", "content://a", 1)
        val first = downloads.add(file)
        downloads.add(file.copy(fileName = "b.pdf", finishedAt = 2))
        assertEquals(listOf("b.pdf", "a.pdf"), downloads.all().first().map(FinishedDownload::fileName))
        downloads.remove(first)
        assertEquals(listOf("b.pdf"), downloads.all().first().map(FinishedDownload::fileName))
        downloads.removeAll()
        assertEquals(emptyList<FinishedDownload>(), downloads.all().first())
    }

    @Test
    fun `bookmarks of another browser are added once, with their folders`() = runBlocking {
        bookmarks.add(bookmark("https://a.example/", "Mine"))
        val entries = listOf(
            BookmarkFile.Page("https://a.example/", "Theirs"),
            BookmarkFile.Folder("News", listOf(BookmarkFile.Page("https://b.example/", "B"), BookmarkFile.Page("https://b.example/", "B"))),
        )
        assertEquals(1, bookmarks.addAll(entries, now = 100))
        assertEquals(listOf("Mine", "B"), bookmarks.all().first().map(Bookmark::title))
        val folder = bookmarks.folders().first().single()
        assertEquals("News", folder.name)
        assertEquals(folder.id, bookmarks.all().first().last().folder)
    }

    @Test
    fun `what was in a folder stays once the folder goes`() = runBlocking {
        val outer = bookmarks.addFolder(BookmarkFolder(name = "Outer", createdAt = 0))
        val inner = bookmarks.addFolder(BookmarkFolder(name = "Inner", parent = outer, createdAt = 0))
        bookmarks.add(bookmark("https://a.example/", "A").copy(folder = inner))
        bookmarks.removeFolder(bookmarks.folders().first().first { it.id == inner })
        assertEquals(outer, bookmarks.all().first().single().folder)
        bookmarks.removeFolder(bookmarks.folders().first().single())
        assertEquals(null, bookmarks.all().first().single().folder)
    }

    @Test
    fun `the bookmarks of the first betas are still there`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.openOrCreateDatabase("old.db", Context.MODE_PRIVATE, null).use { old ->
            for (statement in firstSchema) old.execSQL(statement)
            old.execSQL("INSERT INTO bookmarks (url, title, createdAt, position) VALUES ('https://a.example/', 'A', 1, 1)")
            old.version = 1
        }
        val opened = Room.databaseBuilder(context, BrowserDatabase::class.java, "old.db")
            .addMigrations(BrowserDatabase.FoldersForBookmarks, BrowserDatabase.Logins).allowMainThreadQueries().build()
        assertEquals(listOf(Bookmark(1, "https://a.example/", "A", 1, 1)), opened.bookmarks().all().first())
        opened.close()
    }

    private companion object {
        /** What Room made for the version 1. */
        val firstSchema = listOf(
            "CREATE TABLE `history` (`url` TEXT NOT NULL, `title` TEXT NOT NULL, `lastVisit` INTEGER NOT NULL, " +
                "`visitCount` INTEGER NOT NULL, PRIMARY KEY(`url`))",
            "CREATE INDEX `index_history_lastVisit` ON `history` (`lastVisit`)",
            "CREATE TABLE `bookmarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `url` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `position` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX `index_bookmarks_url` ON `bookmarks` (`url`)",
            "CREATE TABLE `icons` (`host` TEXT NOT NULL, `png` BLOB NOT NULL, PRIMARY KEY(`host`))",
            "CREATE TABLE `downloads` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fileName` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                "`size` INTEGER NOT NULL, `mimeType` TEXT NOT NULL, `contentUri` TEXT NOT NULL, `finishedAt` INTEGER NOT NULL)",
        )
    }
}
