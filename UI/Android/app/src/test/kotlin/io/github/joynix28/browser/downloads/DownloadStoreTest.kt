// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.downloads

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** The names of files come from sites, which may want them to end up elsewhere, or to look like what they are not. */
@RunWith(Parameterized::class)
class SafeFileNameTest(private val suggested: String, private val expected: String) {
    @Test
    fun `the name is safe`() = assertEquals(expected, DownloadStore.safeFileName(suggested))

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{index}: {1}")
        fun cases(): List<Array<String>> = listOf(
            arrayOf("report.pdf", "report.pdf"),
            arrayOf("été à la mer.jpg", "été à la mer.jpg"),
            arrayOf("日本語.txt", "日本語.txt"),
            arrayOf("archive.tar.gz", "archive.tar.gz"),
            arrayOf("no extension", "no extension"),
            arrayOf("a'b&c(1)[2]{3}.txt", "a'b&c(1)[2]{3}.txt"),
            // Out of the directory
            arrayOf("../../data/secret.txt", "secret.txt"),
            arrayOf("/etc/passwd", "passwd"),
            arrayOf("..\\..\\windows\\file.txt", "file.txt"),
            arrayOf("C:\\file.txt", "file.txt"),
            arrayOf("directory/", "download"),
            arrayOf("..", "download"),
            arrayOf("../", "download"),
            arrayOf(".", "download"),
            // Hidden files
            arrayOf(".hidden", "hidden"),
            arrayOf("...name.txt", "name.txt"),
            // What other systems do not take
            arrayOf("what?.txt", "what.txt"),
            arrayOf("a:b*c|d<e>f\"g.txt", "abcdefg.txt"),
            arrayOf("name.", "name"),
            arrayOf("name ", "name"),
            arrayOf("  name.txt  ", "name.txt"),
            // Characters that nobody sees
            arrayOf("photo\u202Egnp.apk", "photognp.apk"),
            arrayOf("a\u200Bb.txt", "ab.txt"),
            arrayOf("a\u2066b\u2069.txt", "ab.txt"),
            arrayOf("\uFEFFname.txt", "name.txt"),
            arrayOf("line\nbreak.txt", "linebreak.txt"),
            arrayOf("null\u0000byte.txt", "nullbyte.txt"),
            arrayOf("tab\there.txt", "tabhere.txt"),
            // Nothing that is left
            arrayOf("", "download"),
            arrayOf("   ", "download"),
            arrayOf("???", "download"),
            arrayOf("\u0000", "download"),
            // Too long
            arrayOf("a".repeat(300) + ".pdf", "a".repeat(116) + ".pdf"),
            arrayOf("a".repeat(300), "a".repeat(119)),
        )
    }
}

class UnusedFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun name(name: String) = DownloadStore.unusedFile(folder.root, name).name

    @Test
    fun `a name that is free is taken as it is`() = assertEquals("file.txt", name("file.txt"))

    @Test
    fun `a name that is taken gets a number`() {
        folder.newFile("file.txt")
        assertEquals("file (1).txt", name("file.txt"))
        folder.newFile("file (1).txt")
        assertEquals("file (2).txt", name("file.txt"))
    }

    @Test
    fun `a name without an extension gets a number too`() {
        folder.newFile("file")
        assertEquals("file (1)", name("file"))
    }
}

@RunWith(AndroidJUnit4::class)
class MimeTypeTest {
    @Test
    fun `files that the system does not know have a type too`() {
        assertEquals("application/octet-stream", DownloadStore.mimeTypeOf("file.unknownextension"))
        assertEquals("application/octet-stream", DownloadStore.mimeTypeOf("file"))
        assertTrue(DownloadStore.mimeTypeOf("").isNotEmpty())
    }
}
