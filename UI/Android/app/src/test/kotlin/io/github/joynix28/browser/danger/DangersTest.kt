// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.danger

import androidx.compose.foundation.layout.size
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class DangersTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val index = DangerIndex.of(sequenceOf("bad.example", "files.example/a/b.apk", "files.example/get?id=7", "203.0.113.7"))

    /** What `Libraries/LibFetch/Rust/src/site_rules.rs` says to the same addresses. */
    @Test
    fun `addresses on a list are known`() {
        for (
            url in listOf(
                "https://bad.example/", "https://login.BAD.example/sign-in", "https://files.example/a/b.apk", "https://files.example/a/b.apk?from=mail",
                "https://files.example/get?id=7", "https://files.example/get?id=7#top", "http://203.0.113.7/x", "https://bad.example",
            )
        ) {
            assertTrue(url, index.warnsOf(url))
        }
        for (
            url in listOf(
                "https://notbad.example/", "https://bad.example.org/", "https://files.example/", "https://files.example/get?id=8", "http://1.203.0.113/",
                "about:blank", "",
            )
        ) {
            assertFalse(url, index.warnsOf(url))
        }
    }

    /** NB: The engine sorts numbers without a sign, and an entry is the start of a SHA-256. */
    @Test
    fun `the file is what the engine reads`() {
        val file = File(folder.root, "index")
        DangerIndex.of(sequenceOf("a.example", "b.example", "c.example", "d.example", "e.example", "f.example")).write(file)
        val entries = file.readBytes().toList().chunked(8) { bytes -> bytes.joinToString("") { "%02x".format(it) } }
        assertEquals(6, entries.size)
        assertEquals(entries.sorted(), entries)
        // printf a.example | sha256sum
        val expected = MessageDigest.getInstance("SHA-256").digest("a.example".encodeToByteArray()).take(8).joinToString("") { "%02x".format(it) }
        assertTrue(expected in entries)
        assertTrue(DangerIndex.read(file).warnsOf("https://f.example/"))
    }

    @Test
    fun `only hosts are taken from a list`() {
        val lines = sequenceOf("# Title: hosts", "", " Bad.Example ", "<html>", "sites.google.com", "localhost", "other.example", "a b.example")
        assertEquals(listOf("bad.example", "other.example"), DangerList.hostsIn(lines).toList())
    }

    private var time = 1_000_000_000_000L
    private val asked = mutableListOf<Pair<String, String?>>()

    private fun TestScope.dangers(isMetered: Boolean = false, answer: (String, String?) -> Dangers.Fetched?) =
        Dangers(folder.root, backgroundScope, { isMetered }, flowOf(true), { url, mark ->
            asked += url to mark
            answer(url, mark)
        }, { time })

    @Test
    fun `lists are there again after a restart, and asked for with their mark`() = runTest {
        val first = dangers { url, _ -> Dangers.Fetched("\"1\"", sequenceOf(if ("phish" in url) "bad.example" else "virus.example")) }
        first.start()
        val state = first.state.first { it.indexes.size == 2 }
        assertEquals(DangerList.Phishing, state.listFor("https://bad.example/"))
        assertEquals(DangerList.Malware, state.listFor("https://virus.example/file.apk"))
        assertNull(state.listFor("https://example.com/"))
        assertTrue(checkNotNull(state.file).exists())
        assertEquals(listOf("dangers ${state.file?.path}"), state.rules())

        asked.clear()
        time += 25 * 60 * 60 * 1000L
        val second = dangers { _, _ -> null }
        second.start()
        assertEquals(DangerList.Phishing, second.state.first { it.indexes.size == 2 }.listFor("https://bad.example/"))
        withContext(Dispatchers.Default) { withTimeout(10_000) { while (asked.size < 2) delay(10) } }
        assertEquals(listOf("\"1\"", "\"1\""), asked.map { it.second })
    }

    @Test
    fun `a broken list does not take the place of a good one`() = runTest {
        File(folder.root, DangerList.Phishing.name).also { DangerIndex.of(sequenceOf("a.example", "b.example", "c.example", "d.example")).write(it) }
        val dangers = dangers { _, _ -> Dangers.Fetched(null, sequenceOf("<html>", "a.example")) }
        dangers.start()
        withContext(Dispatchers.Default) { withTimeout(10_000) { while (asked.size < 2) delay(10) } }
        assertTrue(DangerIndex.read(File(folder.root, DangerList.Phishing.name)).warnsOf("https://d.example/"))
    }

    @Test
    fun `the user can open a site all the same`() = runTest {
        val dangers = dangers { _, _ -> Dangers.Fetched(null, sequenceOf("bad.example")) }
        dangers.start()
        dangers.state.first { it.indexes.isNotEmpty() }
        dangers.open("www.bad.example")
        val state = dangers.state.value
        assertNull(state.listFor("https://www.bad.example/"))
        assertEquals(DangerList.Phishing, state.listFor("https://login.bad.example/"))
        assertEquals("dangers on www.bad.example", state.rules().last())
    }
}
