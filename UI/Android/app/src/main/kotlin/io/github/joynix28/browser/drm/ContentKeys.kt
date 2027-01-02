// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.drm

/** What a key system has to tell the server that it gets its keys from. The type is one of the web's. */
internal class KeyMessage(val type: String, val data: ByteArray)

/** What happens to a session without the page having asked for it. */
internal sealed interface KeyEvent {
    val session: ByteArray

    class Message(override val session: ByteArray, val message: KeyMessage) : KeyEvent

    /** The statuses are those of the web, by the names of the keys. */
    class KeysChanged(override val session: ByteArray, val statuses: List<Pair<ByteArray, String>>) : KeyEvent

    /** @param time in milliseconds, or null for keys that never expire. */
    class ExpirationChanged(override val session: ByteArray, val time: Long?) : KeyEvent

    class Lost(override val session: ByteArray) : KeyEvent
}

/** Why a key system did not do what a page asked for, as the name of an exception of the web. */
internal class KeySystemException(val name: String, message: String, cause: Throwable? = null) : Exception(message, cause)

/** A key system at work for one page, which may have several sessions, each with keys of its own. */
internal interface ContentKeys {
    /** Called on any thread. */
    fun listen(listener: (KeyEvent) -> Unit)

    suspend fun openSession(): ByteArray

    /** @param initializationData null to ask again for the keys that the session has. */
    fun requestKeys(session: ByteArray, initializationData: ByteArray?): KeyMessage

    /** Gives the session what the server answered. */
    fun update(session: ByteArray, response: ByteArray)

    fun removeKeys(session: ByteArray)

    fun closeSession(session: ByteArray)

    /** @return whether the key system has a use for the certificate of the server. */
    fun setCertificate(certificate: ByteArray): Boolean

    /** Whether a screen that is connected to the device protects what it is sent at least as well as the version does. */
    fun isOutputProtected(hdcpVersion: String): Boolean

    fun close()
}
