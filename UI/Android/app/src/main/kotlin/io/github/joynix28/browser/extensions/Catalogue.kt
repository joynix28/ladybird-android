// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.extensions

import androidx.core.net.toUri
import io.github.joynix28.browser.engine.long
import io.github.joynix28.browser.engine.objectAt
import io.github.joynix28.browser.engine.objects
import io.github.joynix28.browser.engine.text
import io.github.joynix28.browser.web.readSecurely
import io.github.joynix28.browser.web.sha256Of
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.io.File
import java.io.IOException

/** An extension that others made, as the catalogue of Mozilla describes it. */
data class CatalogueEntry(
    val id: String,
    val name: String,
    val summary: String,
    val iconUrl: String?,
    val userCount: Long,
    /** From 0 to 5, or 0 if nobody rated it. */
    val rating: Double,
    val isRecommended: Boolean,
    val release: ExtensionRelease,
)

/** What there is of the catalogue for a search, which has more pages if there is a next one. */
data class CataloguePage(val entries: List<CatalogueEntry>, val next: Int?)

/**
 * The catalogue of extensions for Firefox on Android, at addons.mozilla.org. It is a service of Mozilla that anyone may ask, and
 * nothing of it is a part of the browser.
 *
 * https://mozilla.github.io/addons-server/topics/api/addons.html#search
 */
class Catalogue(private val directory: File, private val read: (url: String, maximumSize: Int) -> ByteArray = ::readSecurely) {
    /** @throws IOException if the catalogue does not answer. */
    suspend fun search(query: String, page: Int, language: String): CataloguePage = withContext(Dispatchers.IO) {
        val address = "https://$HOST/api/v5/addons/search/".toUri().buildUpon()
            .appendQueryParameter("app", "android").appendQueryParameter("type", "extension")
            .appendQueryParameter("lang", language).appendQueryParameter("page", page.toString()).appendQueryParameter("page_size", "25")
            .apply { if (query.isBlank()) appendQueryParameter("sort", "recommended,users") else appendQueryParameter("q", query.trim()) }
        parse(read(address.build().toString(), MAXIMUM_ANSWER_SIZE).decodeToString(), page)
    }

    /** The picture of an extension, or null if there is none to have. */
    suspend fun icon(entry: CatalogueEntry): ByteArray? = withContext(Dispatchers.IO) {
        try {
            entry.iconUrl?.let { read(it, MAXIMUM_ICON_SIZE) }
        } catch (_: IOException) {
            null
        }
    }

    /**
     * Gets the package of an extension. The engine takes it only if Mozilla signed it, and asks the user before that.
     *
     * @throws IOException if it is not there, or not what the catalogue said.
     */
    suspend fun download(entry: CatalogueEntry): File = withContext(Dispatchers.IO) {
        val bytes = read(entry.release.url, MAXIMUM_PACKAGE_SIZE)
        if (entry.release.sha256 != null && entry.release.sha256 != sha256Of(bytes)) throw IOException("The package was damaged on the way")
        directory.mkdirs()
        File(directory, "catalogue.xpi").also { it.writeBytes(bytes) }
    }

    companion object {
        private const val HOST = "addons.mozilla.org"
        private const val MAXIMUM_ANSWER_SIZE = 4 * 1024 * 1024
        private const val MAXIMUM_ICON_SIZE = 512 * 1024
        private const val MAXIMUM_PACKAGE_SIZE = 64 * 1024 * 1024

        /** @throws IOException if this is not an answer of the catalogue. */
        internal fun parse(text: String, page: Int): CataloguePage {
            val answer = try {
                Json.parseToJsonElement(text) as? JsonObject
            } catch (error: SerializationException) {
                throw IOException("The catalogue answered something else", error)
            } ?: throw IOException("The catalogue answered something else")
            return CataloguePage(answer.objects("results").mapNotNull(::entryOf), next = (page + 1).takeIf { answer.text("next") != null })
        }

        private fun entryOf(json: JsonObject): CatalogueEntry? {
            val version = json.objectAt("current_version") ?: return null
            val file = version.objectAt("file") ?: return null
            return CatalogueEntry(
                id = json.text("guid") ?: return null,
                name = json.textInOneLanguage("name") ?: return null,
                summary = json.textInOneLanguage("summary").orEmpty().replace(tags, "").trim(),
                iconUrl = json.text("icon_url")?.takeIf { it.startsWith("https://$HOST/") },
                userCount = json.long("average_daily_users") ?: 0,
                rating = (json.objectAt("ratings")?.get("average") as? JsonPrimitive)?.doubleOrNull ?: 0.0,
                isRecommended = "recommended" in json["promoted"]?.toString().orEmpty(),
                release = ExtensionRelease(
                    version.text("version") ?: return null,
                    file.text("url")?.takeIf { it.startsWith("https://$HOST/") } ?: return null,
                    file.text("hash")?.substringAfter("sha256:"),
                ),
            )
        }

        /** NB: With a language in the question this is a text, and without one an object with all of them. */
        private fun JsonObject.textInOneLanguage(key: String): String? =
            text(key) ?: objectAt(key)?.values?.firstNotNullOfOrNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content }

        private val tags = Regex("<[^>]{1,200}>")
    }
}
