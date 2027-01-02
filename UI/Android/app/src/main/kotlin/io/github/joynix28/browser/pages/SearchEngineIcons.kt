// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import android.util.Log
import io.github.joynix28.browser.readAtMost
import io.github.joynix28.browser.settings.SearchEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * The icons of the search engines, as their own sites have them.
 *
 * A site only hears of it once the user looks at the list of search engines. It gets no cookie, and nothing of the device
 * or of the user.
 */
class SearchEngineIcons(private val directory: File, private val dispatcher: CoroutineDispatcher = Dispatchers.IO) {
    suspend fun load(engine: SearchEngine): ByteArray? = withContext(dispatcher) {
        val host = engine.host ?: return@withContext null
        val file = File(directory, engine.name)
        if (file.isFile) return@withContext file.readBytes().takeIf(ByteArray::isNotEmpty)
        val icon = candidates(host).firstNotNullOfOrNull(::download) ?: return@withContext null
        try {
            directory.mkdirs()
            file.writeBytes(icon)
        } catch (error: IOException) {
            Log.w(TAG, "An icon could not be kept", error)
        }
        icon
    }

    /** Where the icon of a site is, unless its page says otherwise. Hosts for searches often leave it to the one of the site. */
    private fun candidates(host: String): List<String> {
        val site = host.split('.').takeLast(2).joinToString(".")
        return listOf(host, "www.$site", site).distinct().flatMap { listOf("https://$it/apple-touch-icon.png", "https://$it/favicon.ico") }
    }

    private fun download(address: String): ByteArray? = try {
        val connection = URL(address).openConnection() as HttpsURLConnection
        connection.connectTimeout = TIMEOUT_IN_MILLISECONDS
        connection.readTimeout = TIMEOUT_IN_MILLISECONDS
        connection.setRequestProperty("User-Agent", "Mozilla/5.0")
        try {
            val isIcon = connection.responseCode == HttpsURLConnection.HTTP_OK && connection.contentType.orEmpty().startsWith("image/")
            if (isIcon) connection.inputStream.use { it.readAtMost(MAXIMUM_SIZE) } else null
        } finally {
            connection.disconnect()
        }
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val TAG = "SearchEngineIcons"
        const val TIMEOUT_IN_MILLISECONDS = 6_000
        const val MAXIMUM_SIZE = 256 * 1024
    }
}
