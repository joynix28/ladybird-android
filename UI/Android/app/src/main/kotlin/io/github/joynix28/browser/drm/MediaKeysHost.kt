// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.drm

import android.util.Log
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.engine.long
import io.github.joynix28.browser.engine.text
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.nio.ByteBuffer
import java.util.Base64
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

/**
 * Does for the pages what Encrypted Media Extensions let them ask of a key system. The engine only hands on what a page
 * asked and what came of it.
 *
 * All of it is done on one thread at a time, which the key systems may block.
 *
 * @param open starts a key system for a site, of which it gets the name that the key system knows it by.
 */
internal class MediaKeysHost(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val available: () -> List<KeySystem>,
    private val isAllowed: () -> Boolean,
    private val open: (KeySystem, Question.MediaKeys) -> ContentKeys,
    private val answer: (Question.MediaKeys, JsonObject) -> Unit,
) {
    private class Keys(
        val number: Long,
        val viewId: Long?,
        val origin: String,
        val keySystem: KeySystem,
        val system: ContentKeys,
    ) {
        /** The sessions by the names that the page knows them by. */
        val sessions = mutableMapOf<String, ByteArray>()
        val events = Channel<JsonObject>(MAXIMUM_EVENT_COUNT, BufferOverflow.DROP_OLDEST)
        var timeout: Job? = null

        fun nameOf(session: ByteArray): String? = sessions.entries.find { it.value.contentEquals(session) }?.key
    }

    private val keys = mutableMapOf<Long, Keys>()
    private val running = mutableMapOf<Long, Job>()
    private var lastNumber = 0L

    fun handle(question: Question.MediaKeys) {
        scope.launch(dispatcher) {
            running[question.id] = launch {
                val reply = try {
                    buildJsonObject {
                        put("ok", true)
                        reply(question, question.request)
                    }
                } catch (exception: KeySystemException) {
                    Log.i(TAG, "${question.request.text("op")} was refused: ${exception.message}")
                    buildJsonObject {
                        put("ok", false)
                        put("error", exception.name)
                        put("message", exception.message.orEmpty())
                    }
                } finally {
                    running -= question.id
                }
                answer(question, reply)
            }
        }
    }

    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.QuestionWithdrawn -> scope.launch(dispatcher) { running.remove(event.id)?.cancel() }
            is EngineEvent.TabClosed -> closeAll { it.viewId == event.viewId }
            EngineEvent.Stopped -> closeAll { true }
            else -> {}
        }
    }

    private fun closeAll(condition: (Keys) -> Boolean) {
        scope.launch(dispatcher) { keys.values.filter(condition).forEach(::close) }
    }

    private suspend fun JsonObjectBuilder.reply(question: Question.MediaKeys, request: JsonObject) {
        when (val operation = request.text("op")) {
            "access" -> describe(keySystemOf(request))
            "create" -> put("keys", create(question, keySystemOf(request)).number)
            "certificate" -> put("result", keysOf(question).system.setCertificate(dataOf(request, MAXIMUM_LICENSE_SIZE)))
            "policy" ->
                put("usable", keysOf(question).system.isOutputProtected(request.text("hdcp").orEmpty()))
            "generate" -> generate(keysOf(question), request)
            "update" -> {
                val keys = keysOf(question)
                keys.system.update(sessionOf(keys, request), dataOf(request, MAXIMUM_LICENSE_SIZE))
                put("events", eventsOf(keys))
            }
            "close" -> {
                val keys = keysOf(question)
                val session = sessionOf(keys, request)
                keys.sessions -= request.text("session").orEmpty()
                keys.system.closeSession(session)
            }
            "remove" -> {
                val keys = keysOf(question)
                keys.system.removeKeys(sessionOf(keys, request))
            }
            "wait" -> put("events", waitForEvents(keysOf(question)))
            else -> throw KeySystemException("NotSupportedError", "There is no operation $operation")
        }
    }

    private fun keySystemOf(request: JsonObject): KeySystem {
        val name = request.text("keySystem")
        return available().takeIf { isAllowed() }?.find { it.engineName == name }
            ?: throw KeySystemException("NotSupportedError", "The key system is not available")
    }

    private fun JsonObjectBuilder.describe(keySystem: KeySystem) {
        put("uuid", encode(bytesOf(keySystem.uuid)))
        put("initDataTypes", JsonArray(keySystem.initializationDataTypes.map(::JsonPrimitive)))
        put("encryptionSchemes", JsonArray(keySystem.encryptionSchemes.map(::JsonPrimitive)))
        put("robustness", JsonArray(keySystem.robustness.map(::JsonPrimitive)))
    }

    private fun create(question: Question.MediaKeys, keySystem: KeySystem): Keys {
        if (keys.values.count { it.viewId == question.viewId } >= MAXIMUM_KEYS_OF_VIEW) {
            throw KeySystemException("QuotaExceededError", "The page has too many media keys")
        }
        lastNumber += 1
        val created = Keys(lastNumber, question.viewId, question.origin, keySystem, open(keySystem, question))
        keys[created.number] = created
        created.system.listen { event -> scope.launch(dispatcher) { onEvent(created, event) } }
        closeUnlessAskedForEvents(created)
        return created
    }

    /** The media keys that the request is for, which only the site that made them can ask for, in the same tab. */
    private fun keysOf(question: Question.MediaKeys): Keys =
        keys[question.request.long("keys")]?.takeIf { it.viewId == question.viewId && it.origin == question.origin }
            ?: throw KeySystemException("InvalidStateError", "The media keys are gone")

    private fun sessionOf(keys: Keys, request: JsonObject): ByteArray = keys.sessions[request.text("session")]
        ?: throw KeySystemException("InvalidStateError", "The session is gone")

    private fun dataOf(request: JsonObject, maximumSize: Int): ByteArray = decode(request.text("data"))
        ?.takeIf { it.isNotEmpty() && it.size <= maximumSize }
        ?: throw KeySystemException("TypeError", "The data is empty, or too long")

    private suspend fun JsonObjectBuilder.generate(keys: Keys, request: JsonObject) {
        if (keys.sessions.size >= MAXIMUM_SESSION_COUNT) {
            throw KeySystemException("QuotaExceededError", "The page has too many sessions")
        }
        val data = dataOf(request, MAXIMUM_INITIALIZATION_DATA_SIZE)
        val initializationData =
            InitializationData.forKeySystem(keys.keySystem, request.text("initDataType").orEmpty(), data)
                ?: throw KeySystemException("NotSupportedError", "The initialization data has nothing for ${keys.keySystem.title}")
        val session = keys.system.openSession()
        val message = try {
            keys.system.requestKeys(session, initializationData)
        } catch (exception: KeySystemException) {
            keys.system.closeSession(session)
            throw exception
        }
        val name = UUID.randomUUID().toString()
        keys.sessions[name] = session
        put("session", name)
        put("platformSession", encode(session))
        put("messageType", message.type)
        put("message", encode(message.data))
    }

    private suspend fun waitForEvents(keys: Keys): JsonArray {
        keys.timeout?.cancel()
        try {
            val first = withTimeoutOrNull(TIME_UNTIL_ANSWER) { keys.events.receive() }
            return JsonArray(listOfNotNull(first) + eventsOf(keys))
        } finally {
            closeUnlessAskedForEvents(keys)
        }
    }

    private fun eventsOf(keys: Keys) = JsonArray(generateSequence { keys.events.tryReceive().getOrNull() }.toList())

    /** A page that is still there asks for the next events as soon as it got the last ones. */
    private fun closeUnlessAskedForEvents(keys: Keys) {
        keys.timeout?.cancel()
        keys.timeout = scope.launch(dispatcher) {
            delay(TIME_UNTIL_PAGE_IS_GONE)
            close(keys)
        }
    }

    private fun onEvent(keys: Keys, event: KeyEvent) {
        val name = keys.nameOf(event.session) ?: return
        keys.events.trySend(
            buildJsonObject {
                put("session", name)
                when (event) {
                    is KeyEvent.Message -> {
                        put("type", "message")
                        put("messageType", event.message.type)
                        put("message", encode(event.message.data))
                    }
                    is KeyEvent.KeysChanged -> {
                        put("type", "keys")
                        val statuses = event.statuses.map { (id, status) ->
                            JsonArray(listOf(JsonPrimitive(encode(id)), JsonPrimitive(status)))
                        }
                        put("keys", JsonArray(statuses))
                    }
                    is KeyEvent.ExpirationChanged -> {
                        put("type", "expiration")
                        put("time", event.time)
                    }
                    is KeyEvent.Lost -> {
                        put("type", "closed")
                        put("reason", "resource-evicted")
                    }
                }
            },
        )
        if (event is KeyEvent.Lost) keys.sessions -= name
    }

    private fun close(closed: Keys) {
        if (keys.remove(closed.number) == null) return
        closed.timeout?.cancel()
        closed.sessions.values.forEach { session ->
            try {
                closed.system.closeSession(session)
            } catch (exception: KeySystemException) {
                Log.w(TAG, "A session could not be closed", exception)
            }
        }
        closed.system.close()
    }

    private companion object {
        const val TAG = "Keys"
        const val MAXIMUM_KEYS_OF_VIEW = 16
        const val MAXIMUM_SESSION_COUNT = 32
        const val MAXIMUM_EVENT_COUNT = 256
        const val MAXIMUM_INITIALIZATION_DATA_SIZE = 64 * 1024
        const val MAXIMUM_LICENSE_SIZE = 1024 * 1024

        val TIME_UNTIL_ANSWER = 20.seconds
        val TIME_UNTIL_PAGE_IS_GONE = 30.seconds

        fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

        fun decode(text: String?): ByteArray? = try {
            text?.let(Base64.getDecoder()::decode)
        } catch (_: IllegalArgumentException) {
            null
        }

        fun bytesOf(uuid: UUID): ByteArray =
            ByteBuffer.allocate(16).putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits).array()
    }
}
