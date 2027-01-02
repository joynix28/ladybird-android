// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.extensions

import java.io.File
import java.io.IOException

/** Which of the extensions that the browser comes with the user does not want, so that an update does not bring them back. */
class RemovedExtensions(private val file: File) {
    fun ids(): Set<String> = try {
        file.readLines().filter(String::isNotBlank).toSet()
    } catch (_: IOException) {
        emptySet()
    }

    fun add(id: String) = write(ids() + id)

    fun remove(id: String) = write(ids() - id)

    private fun write(ids: Set<String>) {
        try {
            file.writeText(ids.joinToString("\n"))
        } catch (_: IOException) {
            // The user can remove it once more.
        }
    }
}
