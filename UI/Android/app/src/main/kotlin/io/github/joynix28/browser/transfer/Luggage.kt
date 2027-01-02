// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.transfer

import io.github.joynix28.browser.data.BookmarkFile
import io.github.joynix28.browser.engine.jsonObjectOf
import io.github.joynix28.browser.engine.objectAt
import io.github.joynix28.browser.engine.text
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.logins.CredentialExchange
import io.github.joynix28.browser.logins.Credentials
import io.github.joynix28.browser.logins.LoginFile
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

/** The kinds of things that the user can take to another device. */
enum class Kind { Passwords, Passkeys, Bookmarks, Shortcuts, Settings }

/** What the user takes to another device, or brings from one. */
data class Luggage(
    val credentials: Credentials = Credentials(),
    val bookmarks: List<BookmarkFile.Entry> = emptyList(),
    val shortcuts: List<Shortcut> = emptyList(),
    /** See [io.github.joynix28.browser.settings.SettingsRepository.export]. */
    val settings: JsonObject? = null,
) {
    fun count(kind: Kind): Int = when (kind) {
        Kind.Passwords -> credentials.logins.size
        Kind.Passkeys -> credentials.passkeys.size
        Kind.Bookmarks -> countOf(bookmarks)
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
        shortcuts.takeIf { Kind.Shortcuts in kinds }.orEmpty(),
        settings.takeIf { Kind.Settings in kinds },
    )

    fun toJson(): String = buildJsonObject {
        put("credentials", CredentialExchange.write(credentials))
        put("bookmarks", BookmarkFile.write("Lagon", bookmarks))
        put("shortcuts", json.encodeToJsonElement(shortcuts))
        settings?.let { put("settings", it) }
    }.toString()

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        private fun countOf(entries: List<BookmarkFile.Entry>): Int = entries.sumOf { entry ->
            when (entry) {
                is BookmarkFile.Page -> 1
                is BookmarkFile.Folder -> countOf(entry.entries)
            }
        }

        /** What [toJson] wrote, or null if this is something else. */
        fun fromJson(text: String): Luggage? {
            val content = jsonObjectOf(text) ?: return null
            val credentials = content.objectAt("credentials")?.let(CredentialExchange::parse) ?: return null
            return Luggage(
                credentials,
                BookmarkFile.parse(content.text("bookmarks").orEmpty()),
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
