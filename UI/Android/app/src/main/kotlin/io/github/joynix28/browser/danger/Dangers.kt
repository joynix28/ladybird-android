// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.danger

import android.util.Log
import androidx.compose.foundation.layout.size
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.web.openSecurely
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.io.Closeable
import java.io.File
import java.io.IOException
import javax.net.ssl.HttpsURLConnection
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/**
 * Warns of sites and files that are known to do harm.
 *
 * The device gets the lists and looks addresses up by itself, so nobody learns where the user goes.
 */
class Dangers(
    private val directory: File,
    private val scope: CoroutineScope,
    /** Whether the user pays for what goes over the network. */
    private val isMetered: () -> Boolean,
    private val isWanted: Flow<Boolean>,
    private val fetch: (url: String, mark: String?) -> Fetched? = ::fetchList,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** What a server has for a list, with the mark that it gave it. The lines can be read once. */
    class Fetched(val mark: String?, val lines: Sequence<String>, private val onDone: () -> Unit = {}) : Closeable {
        override fun close() = onDone()
    }

    data class State(
        val indexes: Map<DangerList, DangerIndex> = emptyMap(),
        /** What the engine reads, which has all lists in it, or null if there are none. */
        val file: File? = null,
        val updatedAt: Long? = null,
        /** The hosts that the user opened all the same, until the browser closes. */
        val opened: Set<String> = emptySet(),
    ) {
        /** The list that warns of an address, unless the user opened it all the same. */
        fun listFor(url: String): DangerList? {
            if (indexes.isEmpty() || PageAddress(url).host in opened) return null
            return indexes.entries.firstOrNull { (_, index) -> index.warnsOf(url) }?.key
        }

        /** What the engine has to know, in the lines that `Libraries/LibFetch/Rust/src/site_rules.rs` describes. */
        fun rules(): List<String> = if (file == null) emptyList() else listOf("dangers ${file.path}") + opened.map { "dangers on $it" }
    }

    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState.asStateFlow()

    fun start() {
        scope.launch(Dispatchers.Default) {
            isWanted.distinctUntilChanged().collectLatest { isWanted ->
                if (!isWanted) return@collectLatest mutableState.update { State(opened = it.opened) }
                load()
                while (true) {
                    if (isTimeToLook()) update()
                    delay(1.hours)
                }
            }
        }
    }

    /** The user goes to a host although a list warns of it. */
    fun open(host: String) = mutableState.update { it.copy(opened = it.opened + host) }

    private fun fileOf(list: DangerList) = File(directory, list.name)

    private fun markOf(list: DangerList) = File(directory, "${list.name}.mark")

    private fun isTimeToLook(): Boolean {
        val age = now() - (mutableState.value.updatedAt ?: return true)
        // A clock that was set back must not keep the browser from looking.
        return age !in 0 until (if (isMetered()) 7.days else 1.days).inWholeMilliseconds
    }

    private fun load() {
        val lists = DangerList.entries.filter { fileOf(it).exists() }
        publish(lists.associateWith { DangerIndex.read(fileOf(it)) }, lists.minOfOrNull { fileOf(it).lastModified() })
    }

    private suspend fun update() {
        var hasFailed = false
        for (list in DangerList.entries) {
            try {
                runInterruptible(Dispatchers.IO) { update(list) }
            } catch (error: IOException) {
                Log.i(TAG, "${list.title} could not be updated", error)
                hasFailed = true
            }
        }
        // NB: The next look is in an hour then, and not in a day.
        if (!hasFailed) load()
    }

    private fun update(list: DangerList) {
        directory.mkdirs()
        val file = fileOf(list)
        val mark = markOf(list)
        val fetched = fetch(list.url, mark.takeIf { file.exists() && it.exists() }?.readText())
        if (fetched == null) {
            file.setLastModified(now())
            return
        }
        val index = fetched.use { DangerIndex.of(DangerList.hostsIn(it.lines)) }
        // A server that fails can answer with a page of its own, or with half of a list.
        if (index.size < (DangerIndex.read(file).size / 2).coerceAtLeast(1)) throw IOException("The list is too short")
        index.write(file)
        if (fetched.mark != null) mark.writeText(fetched.mark) else mark.delete()
        Log.i(TAG, "${list.title} has ${index.size} addresses")
    }

    /** NB: The name of the file is another one each time, as the engine reads it again only once its rules are others. */
    private fun publish(indexes: Map<DangerList, DangerIndex>, updatedAt: Long?) {
        val old = directory.listFiles().orEmpty().filter { it.name.startsWith(MERGED) }
        val merged = if (indexes.isEmpty()) {
            null
        } else {
            try {
                File(directory, "$MERGED${now()}").also { indexes.values.reduce(DangerIndex::plus).write(it) }
            } catch (error: IOException) {
                Log.w(TAG, "The lists could not be written for the engine", error)
                null
            }
        }
        mutableState.update { State(indexes, merged, updatedAt, it.opened) }
        old.forEach(File::delete)
    }

    private companion object {
        const val TAG = "Dangers"
        const val MERGED = "all-"

        /** Gets a list, unless it is the one with this mark. */
        fun fetchList(url: String, mark: String?): Fetched? {
            val connection = openSecurely(url)
            try {
                if (mark != null) connection.setRequestProperty("If-None-Match", mark)
                when (connection.responseCode) {
                    HttpsURLConnection.HTTP_NOT_MODIFIED -> return null.also { connection.disconnect() }
                    HttpsURLConnection.HTTP_OK -> {}
                    else -> throw IOException("The server answered ${connection.responseCode}")
                }
                val lines = connection.inputStream.bufferedReader().lineSequence().take(MAXIMUM_LINES)
                return Fetched(connection.getHeaderField("ETag"), lines, connection::disconnect)
            } catch (error: IOException) {
                connection.disconnect()
                throw error
            }
        }

        const val MAXIMUM_LINES = 3_000_000
    }
}
