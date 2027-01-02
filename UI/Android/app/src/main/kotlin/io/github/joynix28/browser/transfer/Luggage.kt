// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.transfer

import androidx.compose.foundation.layout.size
import io.github.joynix28.browser.data.BookmarkFile
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.engine.jsonObjectOf
import io.github.joynix28.browser.engine.objectAt
import io.github.joynix28.browser.engine.text
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.logins.CredentialExchange
import io.github.joynix28.browser.logins.Credentials
import io.github.joynix28.browser.logins.LoginFile
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.readAtMost
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** The kinds of things that the user can take to another device. */
enum class Kind { Passwords, Passkeys, Bookmarks, History, Shortcuts, Settings }

/** What the user takes to another device, or brings from one. */
data class Luggage(
    val credentials: Credentials = Credentials(),
    val bookmarks: List<BookmarkFile.Entry> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val shortcuts: List<Shortcut> = emptyList(),
    /** See [io.github.joynix28.browser.settings.SettingsRepository.export]. */
    val settings: JsonObject? = null,
) {
    fun count(kind: Kind): Int = when (kind) {
        Kind.Passwords -> credentials.logins.size
        Kind.Passkeys -> credentials.passkeys.size
        Kind.Bookmarks -> countOf(bookmarks)
        Kind.History -> history.size
        Kind.Shortcuts -> shortcuts.size
        Kind.Settings -> if (settings == null) 0 else 1
    }

    val kinds: List<Kind> get() = Kind.entries.filter { count(it) > 0 }

    fun only(kinds: Set<Kind>) = Luggage(
        Credentials(
            credentials.logins.takeIf { Kind.Passwords in kinds }.orEmpty(),
            credentials.passkeys.takeIf { Kind.Passkeys in kinds }.orEmpty(),
        ),
        bookmarks.takeIf { Kind.Bookmarks in kinds }.orEmpty(),
        history.takeIf { Kind.History in kinds }.orEmpty(),
        shortcuts.takeIf { Kind.Shortcuts in kinds }.orEmpty(),
        settings.takeIf { Kind.Settings in kinds },
    )

    /** NB: Less has to go through the camera this way. */
    fun toBytes(): ByteArray = ByteArrayOutputStream().also { output -> GZIPOutputStream(output).use { it.write(toJson().encodeToByteArray()) } }.toByteArray()

    fun toJson(): String = buildJsonObject {
        put("credentials", CredentialExchange.write(credentials))
        put("bookmarks", BookmarkFile.write("Lagon", bookmarks))
        putJsonArray("history") {
            history.forEach { page ->
                addJsonArray {
                    add(page.url)
                    add(page.title)
                    add(page.lastVisit)
                    add(page.visitCount)
                }
            }
        }
        put("shortcuts", json.encodeToJsonElement(shortcuts))
        settings?.let { put("settings", it) }
    }.toString()

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        private const val MAXIMUM_SIZE = 64 * 1024 * 1024

        private fun pageOf(element: JsonElement): HistoryEntry? {
            val (url, title, lastVisit, visitCount) = (element as? JsonArray)?.takeIf { it.size >= 4 }?.map { it as? JsonPrimitive ?: return null } ?: return null
            if (!PageAddress(url.content).isOfWeb) return null
            return HistoryEntry(url.content, title.content, lastVisit.longOrNull ?: return null, visitCount.intOrNull?.coerceAtLeast(1) ?: 1)
        }

        private fun countOf(entries: List<BookmarkFile.Entry>): Int = entries.sumOf { entry ->
            when (entry) {
                is BookmarkFile.Page -> 1
                is BookmarkFile.Folder -> countOf(entry.entries)
            }
        }

        /** What [toBytes] wrote, or null if this is something else. Files of beta 15 are not compressed. */
        fun fromBytes(content: ByteArray): Luggage? = try {
            val isCompressed = content.size > 2 && content[0] == 0x1f.toByte() && content[1] == 0x8b.toByte()
            val text = if (isCompressed) GZIPInputStream(content.inputStream()).use { it.readAtMost(MAXIMUM_SIZE) } else content
            fromJson(text.decodeToString())
        } catch (_: IOException) {
            null
        }

        /** What [toJson] wrote, or null if this is something else. */
        fun fromJson(text: String): Luggage? {
            val content = jsonObjectOf(text) ?: return null
            val credentials = content.objectAt("credentials")?.let(CredentialExchange::parse) ?: return null
            return Luggage(
                credentials,
                BookmarkFile.parse(content.text("bookmarks").orEmpty()),
                (content["history"] as? JsonArray).orEmpty().mapNotNull(::pageOf),
                try {
                    content["shortcuts"]?.let { json.decodeFromJsonElement<List<Shortcut>>(it) }.orEmpty()
                } catch (_: SerializationException) {
                    emptyList()
                },
                content.objectAt("settings"),
            )
        }

        /**
         * What a file of another browser or of a manager of passwords has in it: a table of passwords, a file of Bitwarden or of
         * the FIDO Alliance, or bookmarks. Returns null if nothing in it is known.
         */
        fun ofOther(text: String): Luggage? {
            val start = text.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
            val luggage = when {
                start.startsWith('{') -> Luggage(jsonObjectOf(start)?.let(CredentialExchange::parse) ?: return null)
                start.startsWith('<') -> Luggage(bookmarks = BookmarkFile.parse(start))
                else -> Luggage(Credentials(LoginFile.parse(text)))
            }
            return luggage.takeIf { it.kinds.isNotEmpty() }
        }
    }
}
