package io.github.joynix28.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EngineFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val destination: File
        get() = File(folder.root, "resources")

    private fun archive(vararg entries: Pair<String, String>) = ByteArrayInputStream(
        ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                for ((name, content) in entries) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.encodeToByteArray())
                    zip.closeEntry()
                }
            }
        }.toByteArray(),
    )

    @Test
    fun `files are unpacked into their directories`() {
        EngineFiles.unpack(archive("themes/Default.ini" to "a", "fonts/" to "", "fonts/Font.ttf" to "b", "top" to "c"), destination)
        assertEquals("a", File(destination, "themes/Default.ini").readText())
        assertEquals("b", File(destination, "fonts/Font.ttf").readText())
        assertEquals("c", File(destination, "top").readText())
    }

    @Test
    fun `no file ends up outside of the directory`() {
        val names = listOf("../outside", "themes/../../outside", "/../outside", "a/b/../../../outside")
        for (name in names) {
            assertThrows(name, IOException::class.java) { EngineFiles.unpack(archive(name to "x"), destination) }
            assertFalse(name, File(folder.root, "outside").exists())
        }
    }

    @Test
    fun `a directory whose name begins like the right one is another`() {
        assertThrows(IOException::class.java) { EngineFiles.unpack(archive("../resources-other/file" to "x"), destination) }
        assertFalse(File(folder.root, "resources-other").exists())
    }

    @Test
    fun `an archive without files makes none`() {
        EngineFiles.unpack(archive(), destination)
        assertTrue(destination.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `pages show selected text in the color of the browser`() {
        val theme = "[Colors]\nAccent=#ab6e4a\nBase=white\nSelection=#84351a\nDarkSelection=#3daee980\n\n[Flags]\nIsDark=false\n"
        assertEquals(
            "[Colors]\nAccent=#00663a\nBase=white\nSelection=#00663a59\nDarkSelection=#00663a59\n\n[Flags]\nIsDark=false\n",
            EngineFiles.withAccent(theme, 0xff00663a.toInt()),
        )
    }
}
