// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import io.github.joynix28.browser.readAtMost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.util.Base64
import javax.net.ssl.HttpsURLConnection

/** Asks a server for the address of a site, as the engine does, to see whether it answers. */
object DnsCheck {
    /** How many milliseconds the server took, or null if it did not answer as it should. */
    suspend fun measure(server: DnsServer): Long? = withContext(Dispatchers.IO) {
        try {
            val query = Base64.getUrlEncoder().withoutPadding().encodeToString(question(HOST))
            val start = System.nanoTime()
            val connection = URL("${server.url}?dns=$query").openConnection() as HttpsURLConnection
            connection.connectTimeout = TIMEOUT_IN_MILLISECONDS
            connection.readTimeout = TIMEOUT_IN_MILLISECONDS
            connection.setRequestProperty("Accept", MEDIA_TYPE)
            try {
                val answer = if (connection.responseCode == 200) {
                    connection.inputStream.use { it.readAtMost(MAXIMUM_ANSWER_SIZE) }
                } else {
                    return@withContext null
                }
                if (hasAnswer(answer)) (System.nanoTime() - start) / 1_000_000 else null
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            null
        }
    }

    /** RFC 1035, section 4.1: a header with one question, for the IPv4 address of a host. */
    fun question(host: String): ByteArray = ByteArrayOutputStream().apply {
        write(byteArrayOf(0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        host.split('.').forEach { label ->
            write(label.length)
            write(label.toByteArray(Charsets.US_ASCII))
        }
        write(byteArrayOf(0, 0, 1, 0, 1))
    }.toByteArray()

    /** Whether an answer says that all went well, and has at least one record. */
    fun hasAnswer(message: ByteArray): Boolean {
        if (message.size < HEADER_SIZE) return false
        val isResponse = message[2].toInt() and 0x80 != 0
        val hasFailed = message[3].toInt() and 0x0f != 0
        val count = (message[6].toInt() and 0xff shl 8) or (message[7].toInt() and 0xff)
        return isResponse && !hasFailed && count > 0
    }

    private const val HOST = "example.com"
    private const val MEDIA_TYPE = "application/dns-message"
    private const val HEADER_SIZE = 12
    private const val MAXIMUM_ANSWER_SIZE = 64 * 1024
    private const val TIMEOUT_IN_MILLISECONDS = 6_000
}
