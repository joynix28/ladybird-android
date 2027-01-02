// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.extensions

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class CatalogueTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val answer = """
        {"next": "https://addons.mozilla.org/api/v5/addons/search/?page=2", "results": [
            {
                "guid": "dark@example.org", "name": "Dark pages", "summary": "Makes <b>pages</b> dark.",
                "icon_url": "https://addons.mozilla.org/user-media/addon_icons/1/1-64.png",
                "average_daily_users": 120034, "ratings": {"average": 4.53}, "promoted": [{"category": "recommended"}],
                "current_version": {"version": "1.2", "file": {
                    "url": "https://addons.mozilla.org/firefox/downloads/file/1/dark-1.2.xpi", "hash": "sha256:$SHA256"
                }}
            },
            {
                "guid": "other@example.org", "name": {"fr": "Autre"}, "summary": null, "icon_url": "https://example.org/icon.png",
                "current_version": {"version": "3", "file": {"url": "https://addons.mozilla.org/firefox/downloads/file/2/other-3.xpi"}}
            },
            {
                "guid": "elsewhere@example.org", "name": "Elsewhere",
                "current_version": {"version": "3", "file": {"url": "https://example.org/elsewhere.xpi"}}
            }
        ]}
    """.trimIndent()

    @Test
    fun `extensions are read from the answer of Mozilla`() {
        val page = Catalogue.parse(answer, page = 1)
        assertEquals(2, page.next)
        assertEquals(listOf("dark@example.org", "other@example.org"), page.entries.map(CatalogueEntry::id))
        val (first, second) = page.entries
        assertEquals("Makes pages dark.", first.summary)
        assertEquals(120_034L, first.userCount)
        assertEquals(4.53, first.rating, 0.001)
        assertTrue(first.isRecommended)
        assertEquals("Autre", second.name)
        // A picture from another place would tell that place what the user looks for.
        assertNull(second.iconUrl)
    }

    @Test
    fun `the last page has no next one`() {
        assertNull(Catalogue.parse("""{"next": null, "results": []}""", page = 4).next)
    }

    @Test
    fun `an answer that is none is an error`() {
        assertThrows(IOException::class.java) { Catalogue.parse("<html>", page = 1) }
        assertThrows(IOException::class.java) { Catalogue.parse("[]", page = 1) }
    }

    @Test
    fun `what the user looks for is a part of the address`() = runTest {
        val addresses = mutableListOf<String>()
        val catalogue = Catalogue(folder.root) { url, _ ->
            addresses += url
            answer.encodeToByteArray()
        }
        catalogue.search(" dark & light ", 1, "fr")
        catalogue.search("", 2, "fr")
        assertTrue(addresses[0], addresses[0].startsWith("https://addons.mozilla.org/api/v5/addons/search/?app=android&type=extension&lang=fr&page=1"))
        assertTrue(addresses[0], addresses[0].endsWith("&q=dark%20%26%20light"))
        assertTrue(addresses[1], addresses[1].endsWith("page=2&page_size=25&sort=recommended%2Cusers"))
    }

    @Test
    fun `a package that is not what the catalogue said is refused`() = runTest {
        val entry = Catalogue.parse(answer, page = 1).entries.first()
        assertEquals("hello", Catalogue(folder.root) { _, _ -> "hello".encodeToByteArray() }.download(entry).readText())
        val error = runCatching { Catalogue(folder.root) { _, _ -> "other".encodeToByteArray() }.download(entry) }.exceptionOrNull()
        assertTrue(error.toString(), error is IOException)
    }

    private companion object {
        const val SHA256 = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"
    }
}
