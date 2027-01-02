// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.tabs

import android.util.AtomicFile
import android.util.Log
import io.github.joynix28.browser.engine.PageState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** Keeps the open tabs from one start of the browser to the next. Private tabs are never written down. */
class SessionStore(file: File, private val dispatcher: CoroutineDispatcher = Dispatchers.IO) {
    private val file = AtomicFile(file)
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class SavedTab(
        val id: Long,
        val url: String,
        val title: String,
        val lastUsed: Long = 0,
        val isDesktop: Boolean = false,
        val group: Long? = null,
    )

    @Serializable
    private data class SavedSession(val tabs: List<SavedTab>, val selectedId: Long? = null, val groups: List<TabGroup> = emptyList())

    suspend fun save(state: TabsState) = withContext(dispatcher) {
        val tabs = state.regular.filterNot(Tab::isNewTab)
            .map { SavedTab(it.id, it.url, it.title, it.lastUsed, it.isDesktop, it.group) }
        val session = SavedSession(tabs, state.selectedId?.takeIf { id -> tabs.any { it.id == id } }, state.groups)
        val stream = try {
            file.startWrite()
        } catch (error: IOException) {
            Log.w(TAG, "The open tabs could not be saved", error)
            return@withContext
        }
        try {
            stream.write(json.encodeToString(session).encodeToByteArray())
            file.finishWrite(stream)
        } catch (error: IOException) {
            file.failWrite(stream)
            Log.w(TAG, "The open tabs could not be saved", error)
        }
    }

    suspend fun load(): TabsState = withContext(dispatcher) {
        val session = try {
            json.decodeFromString<SavedSession>(file.readFully().decodeToString())
        } catch (_: IOException) {
            SavedSession(emptyList())
        } catch (error: SerializationException) {
            Log.w(TAG, "The tabs of the last session are not readable", error)
            SavedSession(emptyList())
        }
        TabsState(
            tabs = session.tabs.distinctBy(SavedTab::id).map { saved ->
                Tab(
                    id = saved.id,
                    isPrivate = false,
                    page = PageState(url = saved.url, displayedUrl = saved.url, title = saved.title),
                    lastUsed = saved.lastUsed,
                    isDesktop = saved.isDesktop,
                    group = saved.group?.takeIf { id -> session.groups.any { it.id == id } },
                )
            },
            selectedId = session.selectedId,
            isRestored = true,
            groups = session.groups.distinctBy(TabGroup::id),
        )
    }

    suspend fun clear() = withContext(dispatcher) { file.delete() }

    private companion object {
        const val TAG = "SessionStore"
    }
}
