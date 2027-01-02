package io.github.joynix28.browser.engine

import android.content.Context
import android.util.Base64
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.zip.ZipInputStream

/** The files that the engine needs, all of them in the storage that only this application can read. */
class EngineFiles(private val context: Context) {
    private val root = File(context.noBackupFilesDir, "engine")

    val resources = File(root, "resources")
    val certificates = File(root, "certificates.pem")
    val profile = File(root, "profile")
    val downloads = File(root, "downloads")

    /** What signs the user in without a password, which stays on this device. */
    val passkeys = File(root, "passkeys")
    val cache = File(context.cacheDir, "engine")
    val runtime = File(context.cacheDir, "run")

    /** Programs run from here alone: the system does not let an application run what it wrote itself. */
    val libraries: String = context.applicationInfo.nativeLibraryDir

    /**
     * @param accent the color that the user chose, in which pages show selected text, for light and for dark ones.
     */
    fun prepare(accent: Pair<Int, Int>) {
        listOf(root, profile, downloads, cache, runtime).forEach { directory ->
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("No directory at $directory")
        }
        unpackResources()
        colorTheme(File(resources, "themes/Default.ini"), accent.first)
        colorTheme(File(resources, "themes/Dark.ini"), accent.second)
        exportCertificates()
    }

    private fun colorTheme(file: File, accent: Int) {
        val text = file.readText()
        val colored = withAccent(text, accent)
        if (text != colored) file.writeText(colored)
    }

    private fun unpackResources() {
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val version = "${packageInfo.longVersionCode} ${packageInfo.lastUpdateTime}"
        val stamp = File(root, "resources.version")
        if (resources.isDirectory && stamp.isFile && stamp.readText() == version) return

        stamp.delete()
        resources.deleteRecursively()
        context.assets.open("engine-resources.zip").use { archive -> unpack(archive, resources) }
        stamp.writeText(version)
    }

    /**
     * Writes down the certificates that the system trusts, as the engine reads them from a file.
     *
     * NB: Certificates that the user added are left out, as other browsers do by default: whoever gets someone to add
     *     one could read along with all that they do otherwise.
     */
    private fun exportCertificates() {
        val store = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val text = encodeCertificates(
            store.aliases().asSequence()
                .filter { alias -> alias.startsWith("system:") }
                .mapNotNull { alias -> store.getCertificate(alias) as? X509Certificate }
                .toList(),
        )
        if (certificates.isFile && certificates.readText() == text) return
        val temporary = File(root, "certificates.pem.new")
        temporary.writeText(text)
        if (!temporary.renameTo(certificates)) throw IOException("The certificates could not be replaced")
    }

    companion object {
        /** How much of its color selected text has behind it, so that it can still be read. */
        private const val SELECTION_ALPHA = "59"

        /** The colors of pages, as the engine reads them when it starts, with another accent. */
        internal fun withAccent(theme: String, accent: Int): String {
            val color = "#%06x".format(Locale.ROOT, accent and 0xffffff)
            return theme.lines().joinToString("\n") { line ->
                when (val name = line.substringBefore('=')) {
                    "Accent" -> "$name=$color"
                    "Selection", "LightSelection", "DarkSelection" -> "$name=$color$SELECTION_ALPHA"
                    else -> line
                }
            }
        }

        internal fun encodeCertificates(certificates: List<X509Certificate>): String = buildString {
            certificates.map { it.encoded }.sortedBy { it.contentHashCode() }.forEach { encoded ->
                append("-----BEGIN CERTIFICATE-----\n")
                append(Base64.encodeToString(encoded, Base64.DEFAULT))
                append("-----END CERTIFICATE-----\n")
            }
        }

        internal fun unpack(archive: InputStream, destination: File) {
            val root = destination.canonicalFile
            ZipInputStream(archive.buffered()).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    val file = File(root, entry.name).canonicalFile
                    // A name such as ../../file would end up outside of the directory.
                    if (!file.toPath().startsWith(root.toPath())) throw IOException("${entry.name} is out of place")
                    if (entry.isDirectory) return@forEach
                    file.parentFile?.mkdirs()
                    file.outputStream().use { output -> zip.copyTo(output) }
                }
            }
        }
    }
}
