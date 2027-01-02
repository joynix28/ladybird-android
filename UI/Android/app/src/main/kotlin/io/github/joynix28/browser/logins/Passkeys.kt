// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.jsonObjectOf
import io.github.joynix28.browser.engine.long
import io.github.joynix28.browser.engine.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/** A passkey of the user, as far as the browser knows without the user. What signs with it stays encrypted. */
data class Passkey(
    val id: String,
    /** The site that it is for, such as "example.com". */
    val site: String,
    val userName: String,
    /** The name of the user as people write it, which not every site gives. */
    val displayName: String,
    val createdAt: Long?,
    val lastUsed: Long?,
)

/** What became of passkeys that the user takes along. */
sealed interface PasskeyMove {
    /** The engine gave them, or did not open them. */
    data class Out(val passkeys: List<JsonObject>?) : PasskeyMove {
        /** NB: Passkeys stay out of logs. */
        override fun toString() = "Out(${passkeys?.size})"
    }

    /** How many of them the browser has now, or null if the engine did not open what it has. */
    data class In(val count: Int?) : PasskeyMove
}

/**
 * The passkeys, which the engine keeps in a file each.
 *
 * See `Libraries/LibWebView/PlatformAuthenticatorBackendAndroid.cpp` for the files.
 */
class Passkeys(private val directory: File, private val commands: EngineCommands) {
    private val mutableAll = MutableStateFlow<List<Passkey>>(emptyList())
    val all: StateFlow<List<Passkey>> = mutableAll.asStateFlow()

    private val moves = MutableSharedFlow<PasskeyMove>(extraBufferCapacity = 4)

    /** Whether there is no secret yet that opens them, as on a new device. */
    val isNew: Boolean get() = !File(directory, "vault").exists()

    /** Looks at the files again, which the engine changes as it likes. */
    suspend fun read() {
        mutableAll.value = withContext(Dispatchers.IO) {
            directory.listFiles().orEmpty().filter { it.extension == EXTENSION }.mapNotNull(::read).sortedBy(Passkey::site)
        }
    }

    suspend fun remove(passkey: Passkey) {
        withContext(Dispatchers.IO) { File(directory, "${passkey.id}.$EXTENSION").delete() }
        read()
    }

    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.PasskeysExported -> moves.tryEmit(PasskeyMove.Out(event.passkeys))
            is EngineEvent.PasskeysImported -> moves.tryEmit(PasskeyMove.In(event.count))
            else -> {}
        }
    }

    /** All passkeys with what signs with them, in the format of the FIDO Alliance. */
    suspend fun export(secret: String): List<JsonObject>? = ask<PasskeyMove.Out> { commands.exportPasskeys(secret) }?.passkeys

    /** Adds passkeys, and returns how many of them the browser has now. */
    suspend fun import(secret: String, passkeys: List<JsonObject>): Int? =
        ask<PasskeyMove.In> { commands.importPasskeys(secret, passkeys) }?.count.also { read() }

    private suspend inline fun <reified T : PasskeyMove> ask(crossinline command: () -> Unit): T? = withTimeoutOrNull(TIME_TO_ANSWER) {
        moves.onSubscription { command() }.filterIsInstance<T>().first()
    }

    private fun read(file: File): Passkey? = try {
        jsonObjectOf(file.readText())?.let { json ->
            Passkey(
                file.nameWithoutExtension,
                json.text("rpId") ?: return null,
                json.text("userName").orEmpty(),
                json.text("userDisplayName").orEmpty(),
                json.long("creationTime"),
                json.long("lastUsedTime"),
            )
        }
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val EXTENSION = "passkey"
        val TIME_TO_ANSWER = 30.seconds
    }
}
