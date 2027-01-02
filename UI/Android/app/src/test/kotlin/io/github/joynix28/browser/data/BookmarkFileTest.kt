// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.data

import io.github.joynix28.browser.data.BookmarkFile.Folder
import io.github.joynix28.browser.data.BookmarkFile.Page
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkFileTest {
    private val example = """
        <!DOCTYPE NETSCAPE-Bookmark-file-1>
        <!-- This is an automatically generated file. -->
        <META HTTP-EQUIV="Content-Type" CONTENT="text/html; charset=UTF-8">
        <TITLE>Bookmarks</TITLE>
        <H1>Bookmarks Menu</H1>
        <DL><p>
            <DT><A HREF="https://a.example/?x=1&amp;y=2" ADD_DATE="1700000000" ICON="data:image/png;base64,AAAA">A &amp; B</A>
            <DT><H3 ADD_DATE="1700000000" PERSONAL_TOOLBAR_FOLDER="true">News</H3>
            <DL><p>
                <DT><A HREF="https://news.example/">Caf&#233; &#x1F642;</A>
                <DT><H3>Sport</H3>
                <DL><p>
                    <DT><A HREF='http://sport.example/'>Sport</A>
                </DL><p>
            </DL><p>
            <DT><A HREF="https://last.example/">Last</A>
        </DL><p>
    """

    @Test
    fun `folders and pages are where they were`() {
        val expected = listOf(
            Page("https://a.example/?x=1&y=2", "A & B", 1_700_000_000_000),
            Folder(
                "News",
                listOf(Page("https://news.example/", "Café 🙂"), Folder("Sport", listOf(Page("http://sport.example/", "Sport")))),
            ),
            Page("https://last.example/", "Last"),
        )
        assertEquals(expected, BookmarkFile.parse(example))
    }

    @Test
    fun `what was written can be read again`() {
        val entries = listOf(
            Page("https://a.example/?q=\"<b>\"&z", "\"Quotes\" & <tags>", 5_000),
            Folder("Empty & odd", listOf(Folder("Inside", listOf(Page("https://b.example/", "é"))))),
        )
        assertEquals(entries, BookmarkFile.parse(BookmarkFile.write("Mine", entries)))
    }

    @Test
    fun `only pages of the web are taken`() {
        val urls = listOf("javascript:alert(1)", "place:sort=8", "chrome://settings", "file:///etc/hosts", "about:config", "data:text/html,a", "")
        val text = urls.joinToString("") { "<DT><A HREF=\"$it\">x</A>" }
        assertTrue(BookmarkFile.parse("<DL>$text</DL>").isEmpty())
    }

    @Test
    fun `a file that is broken gives what it can`() {
        assertEquals(listOf(Page("https://a.example/", "A")), BookmarkFile.parse("<DL><DT><A HREF=\"https://a.example/\">A</A>"))
        assertEquals(listOf(Page("https://a.example/", "https://a.example/")), BookmarkFile.parse("<A HREF=https://a.example/></A></DL></DL>"))
        for (text in listOf("", "<", "</DL>", "<DL>".repeat(1000), "<A HREF=", "nothing at all")) BookmarkFile.parse(text)
    }

    @Test
    fun `a folder with itself in it does not go on forever`() {
        val folders = listOf(BookmarkFolder(1, "A", parent = null, createdAt = 0), BookmarkFolder(1, "A", parent = 1, createdAt = 0))
        BookmarkFile.entriesOf(emptyList(), folders)
    }
}
