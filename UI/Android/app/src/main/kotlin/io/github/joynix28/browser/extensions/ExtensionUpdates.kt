package io.github.joynix28.browser.extensions

import android.util.Log
import io.github.joynix28.browser.engine.jsonObjectOf
import io.github.joynix28.browser.engine.objectAt
import io.github.joynix28.browser.engine.text
import io.github.joynix28.browser.readAtMost
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Where a later version of an extension is. */
data class ExtensionRelease(val version: String, val url: String, val sha256: String?)

/**
 * Gets the later versions of the extensions that the browser comes with once a day, from where their authors publish them.
 * The engine only takes what Mozilla signed, so whoever changes a package on the way gets nowhere.
 */
class ExtensionUpdates(private val directory: File, private val lastLook: File) {
    suspend fun run(versionOf: (BundledExtension) -> String?, install: suspend (BundledExtension, File) -> Unit) {
        while (true) {
            val sinceLastLook = System.currentTimeMillis() - lastLook.lastModified()
            // A clock that was set back must not keep the browser from looking.
            if (sinceLastLook !in 0 until INTERVAL.inWholeMilliseconds) {
                withContext(Dispatchers.IO) { lastLook.writeText("") }
                for (extension in BundledExtension.entries) {
                    val version = versionOf(extension) ?: continue
                    val file = withContext(Dispatchers.IO) { getLaterThan(extension, version) } ?: continue
                    install(extension, file)
                    file.delete()
                }
            }
            delay(1.hours)
        }
    }

    private fun getLaterThan(extension: BundledExtension, version: String): File? = try {
        val release = find(extension)?.takeIf { isLaterVersion(it.version, version) }
        release?.let { download(extension, it) }
    } catch (exception: IOException) {
        Log.i(TAG, "No later version of ${extension.title} could be looked for", exception)
        null
    }

    private fun find(extension: BundledExtension): ExtensionRelease? = when (extension) {
        BundledExtension.Ghostery -> releaseOfMozilla(read(URL("https://addons.mozilla.org/api/v5/addons/addon/ghostery/")))
        BundledExtension.UBlockOriginLite -> releaseOfGitHub(
            addressOfLatest("https://github.com/uBlockOrigin/uBOL-home/releases/latest"),
        )
    }

    private fun open(url: URL): HttpsURLConnection {
        val connection = url.openConnection() as? HttpsURLConnection ?: throw IOException("The address is not secure")
        connection.connectTimeout = TIMEOUT_IN_MILLISECONDS
        connection.readTimeout = TIMEOUT_IN_MILLISECONDS
        return connection
    }

    private fun read(url: URL, maximumSize: Int = 1024 * 1024): ByteArray {
        val connection = open(url)
        try {
            if (connection.responseCode != HttpsURLConnection.HTTP_OK) throw IOException("The server answered ${connection.responseCode}")
            return connection.inputStream.use { it.readAtMost(maximumSize) }
        } finally {
            connection.disconnect()
        }
    }

    private fun addressOfLatest(url: String): String? {
        val connection = open(URL(url))
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "HEAD"
            return connection.getHeaderField("Location")
        } finally {
            connection.disconnect()
        }
    }

    private fun download(extension: BundledExtension, release: ExtensionRelease): File {
        val bytes = read(URL(release.url), MAXIMUM_PACKAGE_SIZE)
        val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        if (release.sha256 != null && release.sha256 != sha256) throw IOException("The package was damaged on the way")
        directory.mkdirs()
        return File(directory, "update-${extension.name}.xpi").also { it.writeBytes(bytes) }
    }

    companion object {
        private const val TAG = "Extensions"
        private const val TIMEOUT_IN_MILLISECONDS = 20_000
        private const val MAXIMUM_PACKAGE_SIZE = 64 * 1024 * 1024
        private val INTERVAL = 24.hours

        /** What https://mozilla.github.io/addons-server/topics/api/addons.html#detail says. */
        internal fun releaseOfMozilla(answer: ByteArray): ExtensionRelease? {
            val version = jsonObjectOf(answer.decodeToString())?.objectAt("current_version") ?: return null
            val file = version.objectAt("file") ?: return null
            val url = file.text("url")?.takeIf { it.startsWith("https://addons.mozilla.org/") } ?: return null
            return ExtensionRelease(version.text("version") ?: return null, url, file.text("hash")?.substringAfter("sha256:"))
        }

        /** The address of the latest release ends in its version, which the name of the package has too. */
        internal fun releaseOfGitHub(address: String?): ExtensionRelease? {
            val version = address?.substringAfter("/releases/tag/", "")?.takeIf { Regex("""[\d.]{1,32}""").matches(it) } ?: return null
            val url = "https://github.com/uBlockOrigin/uBOL-home/releases/download/$version/uBOLite_$version.firefox.signed.xpi"
            return ExtensionRelease(version, url, sha256 = null)
        }
    }
}
