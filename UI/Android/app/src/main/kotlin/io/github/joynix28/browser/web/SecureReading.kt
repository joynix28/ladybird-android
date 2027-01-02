// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.web

import io.github.joynix28.browser.readAtMost
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val TIMEOUT_IN_MILLISECONDS = 20_000

/** A connection of the browser itself, which says nothing of the device or of the user. */
internal fun openSecurely(url: String): HttpsURLConnection {
    val connection = URL(url).openConnection() as? HttpsURLConnection ?: throw IOException("The address is not secure")
    connection.connectTimeout = TIMEOUT_IN_MILLISECONDS
    connection.readTimeout = TIMEOUT_IN_MILLISECONDS
    // The system would name the model of the device here.
    connection.setRequestProperty("User-Agent", "Lagon")
    return connection
}

/** What is at an address, up to a size. */
internal fun readSecurely(url: String, maximumSize: Int, headers: Map<String, String> = emptyMap()): ByteArray {
    val connection = openSecurely(url)
    try {
        headers.forEach(connection::setRequestProperty)
        if (connection.responseCode != HttpsURLConnection.HTTP_OK) throw IOException("The server answered ${connection.responseCode}")
        return connection.inputStream.use { it.readAtMost(maximumSize) }
    } finally {
        connection.disconnect()
    }
}

internal fun sha256Of(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
