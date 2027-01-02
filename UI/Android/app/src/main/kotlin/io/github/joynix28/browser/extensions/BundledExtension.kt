// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.extensions

import io.github.joynix28.browser.engine.jsonObjectOf
import io.github.joynix28.browser.engine.objectAt
import io.github.joynix28.browser.engine.text
import io.github.joynix28.browser.readAtMost
import java.io.File
import java.io.IOException
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * The extensions that the browser comes with. They are the packages that their authors publish, signed by Mozilla, which
 * the engine checks as it does for any other.
 */
enum class BundledExtension(val title: String, val id: String, val asset: String, val license: String, val source: String) {
    Ghostery(
        "Ghostery",
        "firefox@ghostery.com",
        "extensions/ghostery.xpi",
        "GNU General Public License 3.0",
        "https://github.com/ghostery/ghostery-extension",
    ),
    UBlockOriginLite(
        "uBlock Origin Lite",
        "uBOLiteRedux@raymondhill.net",
        "extensions/ublock-origin-lite.xpi",
        "GNU General Public License 3.0",
        "https://github.com/uBlockOrigin/uBOL-home",
    ),
    ;

    companion object {
        fun of(id: String): BundledExtension? = entries.find { it.id == id }
    }
}

/** What a package says of the extension in it. */
data class ExtensionPackage(val id: String?, val version: String) {
    companion object {
        private const val MAXIMUM_MANIFEST_SIZE = 1024 * 1024

        fun read(file: File): ExtensionPackage? = try {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("manifest.json") ?: return null
                val text = zip.getInputStream(entry).use { it.readAtMost(MAXIMUM_MANIFEST_SIZE) }.decodeToString()
                parse(text)
            }
        } catch (_: ZipException) {
            null
        } catch (_: IOException) {
            null
        }

        fun parse(manifest: String): ExtensionPackage? {
            val json = jsonObjectOf(manifest) ?: return null
            val settings = json.objectAt("browser_specific_settings") ?: json.objectAt("applications")
            return ExtensionPackage(settings?.objectAt("gecko")?.text("id"), json.text("version") ?: return null)
        }
    }
}

/** Whether the version comes after the other one. Both are numbers with dots between them. */
fun isLaterVersion(version: String, other: String): Boolean {
    val numbers = version.split('.').map { it.toLongOrNull() ?: 0 }
    val otherNumbers = other.split('.').map { it.toLongOrNull() ?: 0 }
    for (index in 0 until maxOf(numbers.size, otherNumbers.size)) {
        val difference = (numbers.getOrNull(index) ?: 0).compareTo(otherNumbers.getOrNull(index) ?: 0)
        if (difference != 0) return difference > 0
    }
    return false
}
