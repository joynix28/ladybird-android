// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.drm

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.engine.array
import io.github.joynix28.browser.engine.boolean
import io.github.joynix28.browser.engine.long
import io.github.joynix28.browser.engine.objects
import io.github.joynix28.browser.engine.text
import io.github.joynix28.browser.engine.texts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Base64

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class MediaKeysHostTest {
    private val keyId = ByteArray(16) { it.toByte() }

    /** Takes "license" for an answer of the server, and nothing else. */
    private class FakeKeys(private val keyId: ByteArray) : ContentKeys {
        var listener: (KeyEvent) -> Unit = {}
        val openSessions = mutableListOf<Byte>()
        var lastInitializationData: ByteArray? = null
        var isClosed = false
        private var lastSession: Byte = 0

        override fun listen(listener: (KeyEvent) -> Unit) {
            this.listener = listener
        }

        override suspend fun openSession(): ByteArray {
            lastSession++
            openSessions += lastSession
            return byteArrayOf(lastSession)
        }

        override fun requestKeys(session: ByteArray, initializationData: ByteArray?): KeyMessage {
            lastInitializationData = initializationData
            return KeyMessage("license-request", "request".encodeToByteArray())
        }

        override fun update(session: ByteArray, response: ByteArray) {
            if (response.decodeToString() != "license") throw KeySystemException("TypeError", "This is no license")
            listener(KeyEvent.KeysChanged(session, listOf(keyId to "usable")))
        }

        override fun removeKeys(session: ByteArray) {}

        override fun closeSession(session: ByteArray) {
            openSessions -= session.single()
        }

        override fun setCertificate(certificate: ByteArray) = true

        override fun isOutputProtected(hdcpVersion: String) = hdcpVersion == "1.0"

        override fun close() {
            isClosed = true
        }
    }

    private val keys = mutableListOf<FakeKeys>()
    private val answers = mutableMapOf<Long, JsonObject>()
    private var isAllowed = true
    private var lastQuestion = 0L

    private fun TestScope.host() = MediaKeysHost(
        scope = backgroundScope,
        dispatcher = StandardTestDispatcher(testScheduler),
        available = { listOf(KeySystem.ClearKey) },
        isAllowed = { isAllowed },
        open = { _, _ -> FakeKeys(keyId).also(keys::add) },
        answer = { question, reply -> answers[question.id] = reply },
    )

    /** Asks something for a page, and returns what it is called. */
    private fun MediaKeysHost.ask(
        operation: String,
        viewId: Long = 1,
        origin: String = "https://films.example",
        vararg members: Pair<String, Any>,
    ): Long {
        val request = buildJsonObject {
            put("op", operation)
            members.forEach { (name, value) -> if (value is Number) put(name, value) else put(name, value.toString()) }
        }
        handle(Question.MediaKeys(++lastQuestion, viewId, origin, request))
        return lastQuestion
    }

    private fun TestScope.answerTo(question: Long): JsonObject {
        runCurrent()
        return checkNotNull(answers[question]) { "There is no answer" }
    }

    private fun encode(text: String) = Base64.getEncoder().encodeToString(text.encodeToByteArray())

    private val keyIds = encode("""{"kids":["AAECAwQFBgcICQoLDA0ODw"]}""")

    private fun TestScope.create(host: MediaKeysHost): Long =
        answerTo(host.ask("create", members = arrayOf("keySystem" to "org.w3.clearkey"))).long("keys")!!

    private fun TestScope.generate(host: MediaKeysHost, number: Long): String =
        answerTo(host.ask("generate", members = arrayOf("keys" to number, "initDataType" to "keyids", "data" to keyIds)))
            .text("session")!!

    @Test
    fun `a page learns what a key system can do`() = runTest {
        val host = host()
        val answer = answerTo(host.ask("access", members = arrayOf("keySystem" to "org.w3.clearkey")))
        assertTrue(answer.boolean("ok"))
        assertEquals(listOf("cenc", "keyids"), answer.texts("initDataTypes"))
        assertEquals(16, Base64.getDecoder().decode(answer.text("uuid")).size)
    }

    @Test
    fun `a key system that the device lacks is refused`() = runTest {
        val answer = answerTo(host().ask("access", members = arrayOf("keySystem" to "com.widevine.alpha")))
        assertFalse(answer.boolean("ok"))
        assertEquals("NotSupportedError", answer.text("error"))
    }

    @Test
    fun `nothing is given if the user does not want it`() = runTest {
        isAllowed = false
        val host = host()
        for (operation in listOf("access", "create")) {
            val answer = answerTo(host.ask(operation, members = arrayOf("keySystem" to "org.w3.clearkey")))
            assertEquals("NotSupportedError", answer.text("error"))
        }
        assertTrue(keys.isEmpty())
    }

    @Test
    fun `a license makes keys usable`() = runTest {
        val host = host()
        val number = create(host)
        val answer = answerTo(
            host.ask("generate", members = arrayOf("keys" to number, "initDataType" to "keyids", "data" to keyIds)),
        )
        assertEquals("license-request", answer.text("messageType"))
        assertEquals(encode("request"), answer.text("message"))
        assertArrayEquals(byteArrayOf(1), Base64.getDecoder().decode(answer.text("platformSession")))
        assertArrayEquals(InitializationData.boxOfKeyIds(listOf(keyId)), keys.single().lastInitializationData)

        val session = answer.text("session")!!
        val waiting = host.ask("wait", members = arrayOf("keys" to number))
        runCurrent()
        assertNull("There is nothing to tell yet", answers[waiting])
        answerTo(host.ask("update", members = arrayOf("keys" to number, "session" to session, "data" to encode("license"))))
        val event = answerTo(waiting).objects("events").single()
        assertEquals(session, event.text("session"))
        assertEquals("keys", event.text("type"))
        val key = event.array("keys").single() as JsonArray
        assertEquals(Base64.getEncoder().encodeToString(keyId), (key[0] as JsonPrimitive).content)
        assertEquals("usable", (key[1] as JsonPrimitive).content)
    }

    @Test
    fun `a page is told why a license is refused`() = runTest {
        val host = host()
        val number = create(host)
        val session = generate(host, number)
        val answer =
            answerTo(host.ask("update", members = arrayOf("keys" to number, "session" to session, "data" to encode("?"))))
        assertFalse(answer.boolean("ok"))
        assertEquals("TypeError", answer.text("error"))
    }

    @Test
    fun `another site cannot use the keys`() = runTest {
        val host = host()
        val number = create(host)
        for (question in listOf(
            host.ask("wait", origin = "https://thief.example", members = arrayOf("keys" to number)),
            host.ask("wait", viewId = 2, members = arrayOf("keys" to number)),
            host.ask("wait", members = arrayOf("keys" to number + 1)),
        )) {
            assertEquals("InvalidStateError", answerTo(question).text("error"))
        }
    }

    @Test
    fun `data that makes no sense is refused`() = runTest {
        val host = host()
        val number = create(host)
        for ((type, data, error) in listOf(
            Triple("keyids", "not base64!", "TypeError"),
            Triple("keyids", "", "TypeError"),
            Triple("keyids", encode("{}"), "NotSupportedError"),
            Triple("webm", encode("abc"), "NotSupportedError"),
            Triple("cenc", encode("a".repeat(100_000)), "TypeError"),
        )) {
            val question = host.ask("generate", members = arrayOf("keys" to number, "initDataType" to type, "data" to data))
            assertEquals(error, answerTo(question).text("error"))
        }
        assertTrue(keys.single().openSessions.isEmpty())
    }

    @Test
    fun `a closed session is gone`() = runTest {
        val host = host()
        val number = create(host)
        val session = generate(host, number)
        answerTo(host.ask("close", members = arrayOf("keys" to number, "session" to session)))
        assertTrue(keys.single().openSessions.isEmpty())
        val answer = answerTo(host.ask("remove", members = arrayOf("keys" to number, "session" to session)))
        assertEquals("InvalidStateError", answer.text("error"))
    }

    @Test
    fun `a session that the device takes back is closed`() = runTest {
        val host = host()
        val number = create(host)
        val session = generate(host, number)
        keys.single().listener(KeyEvent.Lost(byteArrayOf(1)))
        val event = answerTo(host.ask("wait", members = arrayOf("keys" to number))).objects("events").single()
        assertEquals(session, event.text("session"))
        assertEquals("closed", event.text("type"))
    }

    @Test
    fun `waiting ends after a while, and goes on if the page is still there`() = runTest {
        val host = host()
        val number = create(host)
        repeat(3) {
            val waiting = host.ask("wait", members = arrayOf("keys" to number))
            runCurrent()
            assertNull(answers[waiting])
            advanceTimeBy(21_000)
            assertEquals(emptyList<JsonObject>(), answerTo(waiting).objects("events"))
        }
        assertFalse(keys.single().isClosed)
    }

    @Test
    fun `the keys of a page that is gone are closed`() = runTest {
        val host = host()
        val number = create(host)
        generate(host, number)
        advanceTimeBy(31_000)
        assertTrue(keys.single().isClosed)
        assertTrue(keys.single().openSessions.isEmpty())
    }

    @Test
    fun `the keys of a tab are closed with it`() = runTest {
        val host = host()
        create(host)
        answerTo(host.ask("create", viewId = 2, members = arrayOf("keySystem" to "org.w3.clearkey")))
        host.handle(EngineEvent.TabClosed(1))
        runCurrent()
        assertEquals(listOf(true, false), keys.map { it.isClosed })
        host.handle(EngineEvent.Stopped)
        runCurrent()
        assertTrue(keys.all { it.isClosed })
    }

    @Test
    fun `a question that was withdrawn goes without an answer`() = runTest {
        val host = host()
        val number = create(host)
        val waiting = host.ask("wait", members = arrayOf("keys" to number))
        runCurrent()
        host.handle(EngineEvent.QuestionWithdrawn(waiting))
        advanceTimeBy(21_000)
        runCurrent()
        assertNull(answers[waiting])
    }

    @Test
    fun `a page cannot have keys without end`() = runTest {
        val host = host()
        repeat(16) { create(host) }
        val answer = answerTo(host.ask("create", members = arrayOf("keySystem" to "org.w3.clearkey")))
        assertEquals("QuotaExceededError", answer.text("error"))
        val number = create(host.also { it.handle(EngineEvent.TabClosed(1)) })
        repeat(32) { generate(host, number) }
        val question = host.ask("generate", members = arrayOf("keys" to number, "initDataType" to "keyids", "data" to keyIds))
        assertEquals("QuotaExceededError", answerTo(question).text("error"))
    }

    @Test
    fun `the screen decides on what it may be sent`() = runTest {
        val host = host()
        val number = create(host)
        assertTrue(answerTo(host.ask("policy", members = arrayOf("keys" to number, "hdcp" to "1.0"))).boolean("usable"))
        assertFalse(answerTo(host.ask("policy", members = arrayOf("keys" to number, "hdcp" to "2.3"))).boolean("usable"))
        val certificate = host.ask("certificate", members = arrayOf("keys" to number, "data" to encode("certificate")))
        assertTrue(answerTo(certificate).boolean("result"))
    }

    @Test
    fun `an operation that there is not is refused`() = runTest {
        assertEquals("NotSupportedError", answerTo(host().ask("escape")).text("error"))
    }
}
