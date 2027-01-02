// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.updates

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import io.github.joynix28.browser.BuildConfig
import io.github.joynix28.browser.readAtMost
import io.github.joynix28.browser.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext

/** A later version of the browser than the one that runs. */
data class Update(
    val versionCode: Long,
    val versionName: String,
    val title: String,
    val notes: String,
    val isBeta: Boolean,
    val url: String,
    val file: UpdateFile,
)

sealed interface UpdateState {
    /** The one that runs is the latest, as far as is known. */
    data object Current : UpdateState

    data object Checking : UpdateState

    data class Available(val update: Update) : UpdateState

    /** @param progress from 0 to 1. */
    data class Downloading(val update: Update, val progress: Float) : UpdateState

    data class Ready(val update: Update, val apk: File) : UpdateState

    data class Installing(val update: Update) : UpdateState

    data class Failed(val reason: Reason, val update: Update? = null) : UpdateState

    enum class Reason { Connection, Damaged, NotOurs }
}

/**
 * Keeps the browser itself up to date, from what the project publishes on GitHub.
 *
 * Android only installs an update that is signed with the key of the version that is there, so nobody but the owner of
 * that key can make one. The browser looks at the same things before it asks for that, to say early what is wrong.
 */
class Updater(
    private val context: Context,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Current)
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    private val directory = File(context.cacheDir, "updates")
    private val installer = UpdateInstaller(context)
    private var work: Job? = null

    /** Looks for updates now and then, if the user wants that. */
    fun start() {
        scope.launch {
            removeOldFiles()
            while (true) {
                val wait = settings.lastUpdateCheck.first() + CHECK_INTERVAL_IN_MILLISECONDS - System.currentTimeMillis()
                // A clock that was set back must not keep the browser from looking.
                if (wait in 1..CHECK_INTERVAL_IN_MILLISECONDS) delay(wait)
                if (settings.settings.first().looksForUpdates && state.value == UpdateState.Current) check()
                delay(MINIMUM_WAIT_IN_MILLISECONDS)
            }
        }
    }

    fun check() = run {
        mutableState.value = UpdateState.Checking
        val update = find(includesBetas = settings.settings.first().getsBetas)
        settings.setLastUpdateCheck(System.currentTimeMillis())
        mutableState.value = update?.let(UpdateState::Available) ?: UpdateState.Current
    }

    fun download(update: Update) = run(update) {
        mutableState.value = UpdateState.Downloading(update, 0f)
        directory.mkdirs()
        val apk = File(directory, "${update.versionCode}.apk")
        val sha256 = download(update, apk)
        mutableState.value = when {
            sha256 != update.file.sha256 -> UpdateState.Failed(UpdateState.Reason.Damaged, update)
            !isOurs(apk, update) -> UpdateState.Failed(UpdateState.Reason.NotOurs, update)
            else -> UpdateState.Ready(update, apk)
        }
        if (mutableState.value is UpdateState.Failed) apk.delete()
    }

    fun install(ready: UpdateState.Ready) = run(ready.update) {
        mutableState.value = UpdateState.Installing(ready.update)
        installer.install(ready.apk) { mutableState.value = UpdateState.Ready(ready.update, ready.apk) }
    }

    fun cancel() {
        val update = (state.value as? UpdateState.Downloading)?.update ?: return
        work?.cancel()
        mutableState.value = UpdateState.Available(update)
    }

    private fun run(update: Update? = null, action: suspend () -> Unit) {
        work?.cancel()
        work = scope.launch(Dispatchers.IO) {
            try {
                action()
            } catch (error: IOException) {
                Log.w(TAG, "The update could not be loaded", error)
                mutableState.value = UpdateState.Failed(UpdateState.Reason.Connection, update)
            }
        }
    }

    private fun find(includesBetas: Boolean): Update? {
        val releases = Release.parseAll(read(RELEASES_URL)).filter { includesBetas || !it.isBeta }
        for (release in releases.take(MAXIMUM_RELEASES)) {
            val manifest = release.manifestUrl?.let { UpdateManifest.parse(read(it)) } ?: continue
            if (manifest.versionCode <= BuildConfig.VERSION_CODE) return null
            val file = manifest.fileFor(Build.SUPPORTED_ABIS.toList()) ?: continue
            return Update(
                manifest.versionCode,
                manifest.versionName,
                release.title,
                release.notes,
                release.isBeta,
                release.urlOf(file) ?: continue,
                file,
            )
        }
        return null
    }

    /** Downloads the APK, and returns its fingerprint. */
    private suspend fun download(update: Update, apk: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        open(update.url) { source ->
            apk.outputStream().use { target ->
                val buffer = ByteArray(BUFFER_SIZE)
                var size = 0L
                while (true) {
                    coroutineContext.ensureActive()
                    val count = source.read(buffer)
                    if (count < 0) break
                    size += count
                    if (size > update.file.size) throw IOException("The file is larger than it should be")
                    digest.update(buffer, 0, count)
                    target.write(buffer, 0, count)
                    mutableState.value = UpdateState.Downloading(update, size.toFloat() / update.file.size)
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Whether an APK is this browser, in a later version and by the same hands. */
    private fun isOurs(apk: File, update: Update): Boolean {
        val manager = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val theirs = manager.getPackageArchiveInfo(apk.path, flags) ?: return false
        val ours = manager.getPackageInfo(context.packageName, flags)
        return theirs.packageName == ours.packageName && theirs.longVersionCode == update.versionCode &&
            theirs.longVersionCode > ours.longVersionCode &&
            theirs.signingInfo?.apkContentsSigners?.toSet() == ours.signingInfo?.apkContentsSigners?.toSet()
    }

    private fun removeOldFiles() {
        directory.listFiles().orEmpty().filter { (it.nameWithoutExtension.toLongOrNull() ?: 0) <= BuildConfig.VERSION_CODE }
            .forEach(File::delete)
    }

    private fun read(url: String): String = openNow(url) { it.readAtMost(MAXIMUM_TEXT_SIZE).decodeToString() }

    private suspend fun open(url: String, read: suspend (InputStream) -> Unit) = withContext(Dispatchers.IO) {
        val connection = connect(url)
        try {
            connection.inputStream.use { read(it) }
        } finally {
            connection.disconnect()
        }
    }

    private fun <T> openNow(url: String, read: (InputStream) -> T): T {
        val connection = connect(url)
        return try {
            connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }

    private fun connect(url: String): HttpsURLConnection {
        val connection = URL(url).openConnection() as HttpsURLConnection
        connection.connectTimeout = TIMEOUT_IN_MILLISECONDS
        connection.readTimeout = TIMEOUT_IN_MILLISECONDS
        connection.setRequestProperty("User-Agent", PROJECT)
        return connection
    }

    private companion object {
        const val TAG = "Updater"
        const val RELEASES_URL = "https://api.github.com/repos/$PROJECT/releases?per_page=10"
        const val MAXIMUM_RELEASES = 5
        const val MAXIMUM_TEXT_SIZE = 1024 * 1024
        const val BUFFER_SIZE = 64 * 1024
        const val TIMEOUT_IN_MILLISECONDS = 20_000
        const val CHECK_INTERVAL_IN_MILLISECONDS = 24 * 60 * 60 * 1000L
        const val MINIMUM_WAIT_IN_MILLISECONDS = 60 * 60 * 1000L
    }
}
