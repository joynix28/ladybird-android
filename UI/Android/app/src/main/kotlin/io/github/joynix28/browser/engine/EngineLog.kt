package io.github.joynix28.browser.engine

import android.content.Context
import android.os.Build
import io.github.joynix28.browser.BuildConfig
import io.github.joynix28.browser.media.ProtectedMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** What the browser and its engine wrote to the log of the system, of which an application only ever gets to see its own part. */
object EngineLog {
    suspend fun read(): List<String> = withContext(Dispatchers.IO) {
        try {
            ProcessBuilder("logcat", "-d", "-v", "time", "-t", MAXIMUM_LINE_COUNT.toString()).redirectErrorStream(true).start()
                .inputStream.bufferedReader().useLines { lines -> lines.filter { line -> TAGS.any { it in line } }.toList() }
        } catch (_: IOException) {
            emptyList()
        }
    }

    /** What the log was written on. */
    fun about(context: Context, status: Engine.Status): List<String> = buildList {
        add("${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        add("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.first()}")
        val display = context.resources.displayMetrics
        add("${display.widthPixels} × ${display.heightPixels}, ${display.densityDpi} dpi")
        add("DRM: " + ProtectedMedia.keySystems().joinToString { it.title }.ifEmpty { "-" })
        if (status is Engine.Status.Running) {
            add("GPU: " + if (status.paintsWithGpu) "Vulkan" else "-")
            add(status.userAgent)
        }
    }

    private const val MAXIMUM_LINE_COUNT = 4_000
    private val TAGS = listOf("Engine", "Browser", "Download", "Updater", "AndroidRuntime", "libc", "DEBUG", "MediaDrm", "MediaCodec", "Page")
}
