// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.home

import android.util.Log
import io.github.joynix28.browser.settings.Tone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** A page that the user wants on every new tab. */
@Serializable
data class Shortcut(
    val title: String,
    val url: String,
    /** What to show in the place of the icon of the site, such as a letter or an emoji, or nothing. */
    val sign: String = "",
    /** The color of the stone that the sign is on. */
    val tone: Tone = Tone.Lagoon,
)

/** Keeps the shortcuts of the user in a file. */
class ShortcutStore(private val file: File, private val scope: CoroutineScope) {
    private val _all = MutableStateFlow<List<Shortcut>>(emptyList())
    val all: StateFlow<List<Shortcut>> = _all.asStateFlow()
    private val lock = Mutex()
    private var loading: Job? = null

    fun start() {
        if (loading != null) return
        loading = scope.launch(Dispatchers.IO) {
            val kept = try {
                if (file.exists()) json.decodeFromString<List<Shortcut>>(file.readText()) else emptyList()
            } catch (error: IOException) {
                Log.w(TAG, "The shortcuts could not be read", error)
                emptyList()
            } catch (error: SerializationException) {
                Log.w(TAG, "The shortcuts are damaged", error)
                emptyList()
            }
            _all.update { added -> (kept + added).distinctBy(Shortcut::url) }
        }
    }

    /** The shortcuts, once they are read from the file. */
    suspend fun load(): List<Shortcut> {
        start()
        loading?.join()
        return _all.value
    }

    fun add(shortcut: Shortcut) = change { shortcuts -> shortcuts.filter { it.url != shortcut.url } + shortcut }

    fun remove(shortcut: Shortcut) = change { shortcuts -> shortcuts.filter { it.url != shortcut.url } }

    /** Changes a shortcut, which can have another address then. */
    fun replace(shortcut: Shortcut, by: Shortcut) = change { shortcuts ->
        shortcuts.filter { it.url == shortcut.url || it.url != by.url }.map { if (it.url == shortcut.url) by else it }
    }

    /** Puts a shortcut one place closer to the first or to the last. */
    fun move(shortcut: Shortcut, offset: Int) = change { shortcuts ->
        val index = shortcuts.indexOfFirst { it.url == shortcut.url }
        val target = index + offset
        if (index < 0 || target !in shortcuts.indices) return@change shortcuts
        shortcuts.toMutableList().apply { add(target, removeAt(index)) }
    }

    private fun change(change: (List<Shortcut>) -> List<Shortcut>) {
        _all.update { change(it).take(MAXIMUM_COUNT) }
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                try {
                    file.writeText(json.encodeToString(_all.value))
                } catch (error: IOException) {
                    Log.w(TAG, "The shortcuts could not be written", error)
                }
            }
        }
    }

    private companion object {
        const val TAG = "ShortcutStore"
        const val MAXIMUM_COUNT = 24
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    }
}
