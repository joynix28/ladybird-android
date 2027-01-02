// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.updates

import io.github.joynix28.browser.engine.boolean
import io.github.joynix28.browser.engine.long
import io.github.joynix28.browser.engine.objects
import io.github.joynix28.browser.engine.text
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.net.URI
import java.net.URISyntaxException

/** A version that the owner of the project published. */
data class Release(val title: String, val notes: String, val isBeta: Boolean, private val files: Map<String, String>) {
    /** Where the description of its files is. Versions from before there were updates have none. */
    val manifestUrl: String? get() = files[MANIFEST]

    fun urlOf(file: UpdateFile): String? = files[file.name]

    companion object {
        private const val MANIFEST = "update.json"

        /** Reads what GitHub tells of the releases of a project, with the latest first. */
        fun parseAll(text: String): List<Release> = (parseJson(text) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
            .filterNot { it.boolean("draft") }
            .map { release ->
                val files = release.objects("assets").mapNotNull { asset ->
                    val name = asset.text("name") ?: return@mapNotNull null
                    val url = asset.text("browser_download_url")?.takeIf(::isOfProject) ?: return@mapNotNull null
                    name to url
                }
                Release(
                    title = release.text("name").orEmpty().ifBlank { release.text("tag_name").orEmpty() },
                    notes = release.text("body").orEmpty().trim(),
                    isBeta = release.boolean("prerelease"),
                    files = files.toMap(),
                )
            }

        /** NB: The signature of the APK is what counts. This only keeps the browser from asking any other server. */
        private fun isOfProject(url: String): Boolean = try {
            val uri = URI(url)
            uri.scheme == "https" && uri.host == "github.com" && uri.path.startsWith("/$PROJECT/releases/download/")
        } catch (_: URISyntaxException) {
            false
        }
    }
}

/** An APK of a version. */
data class UpdateFile(val name: String, val abi: String, val size: Long, val sha256: String)

/** What a version consists of, as GitHub Actions wrote it down when it made the version. */
data class UpdateManifest(val versionCode: Long, val versionName: String, val files: List<UpdateFile>) {
    /** The smallest file that runs on a device, which names its ABIs with the best one first. */
    fun fileFor(abis: List<String>): UpdateFile? =
        abis.firstNotNullOfOrNull { abi -> files.find { it.abi == abi } } ?: files.find { it.abi == UNIVERSAL }

    companion object {
        const val UNIVERSAL = "universal"
        private const val MAXIMUM_SIZE = 1L shl 30
        private val sha256Pattern = Regex("[0-9a-f]{64}")
        private val namePattern = Regex("[A-Za-z0-9._-]{1,128}\\.apk")

        /** Returns null if anything is not as it has to be. */
        fun parse(text: String): UpdateManifest? {
            val manifest = parseJson(text) as? JsonObject ?: return null
            val files = manifest.objects("files").mapNotNull { file ->
                UpdateFile(
                    name = file.text("name")?.takeIf(namePattern::matches) ?: return@mapNotNull null,
                    abi = file.text("abi") ?: return@mapNotNull null,
                    size = file.long("size")?.takeIf { it in 1..MAXIMUM_SIZE } ?: return@mapNotNull null,
                    sha256 = file.text("sha256")?.takeIf(sha256Pattern::matches) ?: return@mapNotNull null,
                )
            }
            return UpdateManifest(
                versionCode = manifest.long("versionCode") ?: return null,
                versionName = manifest.text("versionName") ?: return null,
                files = files.ifEmpty { return null },
            )
        }
    }
}

const val PROJECT = "joynix28/ladybird-android"

private fun parseJson(text: String) = try {
    Json.parseToJsonElement(text)
} catch (_: SerializationException) {
    null
}
