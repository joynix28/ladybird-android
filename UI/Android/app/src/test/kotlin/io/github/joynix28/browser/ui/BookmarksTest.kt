// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.data.BookmarkFolder
import org.junit.Assert.assertEquals
import org.junit.Test

class BookmarksTest {
    private val folders = listOf(
        BookmarkFolder(1, "News", createdAt = 0),
        BookmarkFolder(2, "Sport news", parent = 1, createdAt = 0),
        BookmarkFolder(3, "Lost", parent = 9, createdAt = 0),
    )
    private val bookmarks = listOf(
        Bookmark(1, "https://a.example/", "First", 0),
        Bookmark(2, "https://b.example/", "Second", 0, folder = 1),
        Bookmark(3, "https://c.example/", "Third", 0, folder = 9),
    )

    private fun shown(folder: Long? = null, query: String = "") = shownIn(bookmarks, folders, folder, query)

    @Test
    fun `a folder shows what is in it`() {
        assertEquals(listOf(2L), shown(folder = 1).folders.map(BookmarkFolder::id))
        assertEquals(listOf(2L), shown(folder = 1).pages.map(Bookmark::id))
    }

    @Test
    fun `what belongs to no folder that is there is not lost`() {
        assertEquals(listOf(1L, 3L), shown().folders.map(BookmarkFolder::id))
        assertEquals(listOf(1L, 3L), shown().pages.map(Bookmark::id))
    }

    @Test
    fun `a search looks everywhere, for all the words`() {
        assertEquals(listOf(2L), shown(query = "sec b.EX").pages.map(Bookmark::id))
        assertEquals(listOf(2L), shown(query = " news  sport ").folders.map(BookmarkFolder::id))
        assertEquals(0, shown(query = "nothing").pages.size)
    }

    @Test
    fun `a period starts that long ago`() {
        assertEquals(0L, Period.All.since(1_000_000_000_000))
        assertEquals(1_000_000_000_000 - 3_600_000, Period.Hour.since(1_000_000_000_000))
    }
}
