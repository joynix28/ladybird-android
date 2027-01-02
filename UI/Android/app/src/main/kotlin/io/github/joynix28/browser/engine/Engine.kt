package io.github.joynix28.browser.engine

import android.system.Os
import android.util.Log
import android.view.Surface
import io.github.joynix28.browser.engine.PageInput.TouchAnswer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.security.GeneralSecurityException

/**
 * The browser engine, which runs in processes of its own.
 *
 * Its events arrive on the main thread, each once the one before has been handled.
 */
class Engine(
    private val files: EngineFiles,
    private val scope: CoroutineScope,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    sealed interface Status {
        data object Starting : Status

        data class Running(
            val userAgent: String,
            /** What the browser says that it is to a site that turns away those that it does not know. */
            val compatibleUserAgent: String,
            val isSandboxDisabled: Boolean,
            val paintsWithGpu: Boolean,
        ) : Status

        /** The engine ran, and then ended by mistake, or because the system needed the memory. */
        data object Stopped : Status

        data class Failed(val reason: String) : Status
    }

    fun interface TouchListener {
        fun onTouchHandled(viewId: Long, action: Int, answer: TouchAnswer)
    }

    private val _status = MutableStateFlow<Status>(Status.Starting)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _events = MutableSharedFlow<EngineEvent>()
    val events: SharedFlow<EngineEvent> = _events.asSharedFlow()

    val commands = EngineCommands(NativeEngine::send)

    /** The tab whose frames the page area shows by now. */
    private val _shownFramesOf = MutableStateFlow<Map<Int, Long>>(emptyMap())

    /** The view whose frame each window shows. */
    val shownFramesOf: StateFlow<Map<Int, Long>> = _shownFramesOf.asStateFlow()

    private val touchListeners = mutableSetOf<TouchListener>()
    private val rawEvents = Channel<String>(Channel.UNLIMITED)
    private var hasStarted = false
    private val surfaces = mutableMapOf<Int, Surface>()

    private val listener = object : NativeEngine.Listener {
        override fun onEvent(event: String) {
            rawEvents.trySend(event)
        }

        override fun onTouchHandled(viewId: Long, action: Int, answer: Int) {
            scope.launch {
                touchListeners.toList().forEach { it.onTouchHandled(viewId, action, TouchAnswer.entries[answer]) }
            }
        }

        override fun onFrameShown(viewId: Long) {
            val window = commands.windowsOfViews[viewId] ?: BROWSER_WINDOW
            _shownFramesOf.update { if (it[window] == viewId) it else it + (window to viewId) }
        }
    }

    /**
     * Starts the engine, once in the life of the process.
     *
     * @param environment what the engine has to know of the device and of its user, as [EngineCommands.updateEnvironment]
     *     takes it.
     * @param setup what the engine starts with.
     * @param accent the color that the user chose, for light and for dark pages.
     */
    fun start(
        environment: suspend () -> JsonObject,
        setup: suspend () -> EngineSetup,
        accent: suspend () -> Pair<Int, Int>,
    ) {
        if (hasStarted) return
        hasStarted = true
        scope.launch {
            for (text in rawEvents) {
                val event = withContext(background) { parse(text) } ?: continue
                follow(event)
                _events.emit(event)
            }
        }
        scope.launch {
            try {
                val colors = accent()
                val first = setup()
                withContext(Dispatchers.IO) {
                    files.prepare(colors)
                    exportEnvironmentVariables()
                    export(first.variables)
                    NativeEngine.load()
                }
                NativeEngine.listener = listener
                // The window is there long before the engine.
                surfaces.forEach(NativeEngine::setSurface)
                NativeEngine.start(configuration(environment(), first.arguments).toString())
            } catch (error: IOException) {
                fail("The files of the engine could not be unpacked", error)
            } catch (error: GeneralSecurityException) {
                fail("The certificates of the system could not be read", error)
            } catch (error: UnsatisfiedLinkError) {
                fail("The engine is not made for this device", error)
            }
        }
    }

    /** Starts the engine again with another setup. The tabs get their pages back. */
    fun restart(setup: EngineSetup) {
        if (NativeEngine.listener == null) return
        export(setup.variables)
        _status.value = Status.Starting
        commands.restart(complete(setup.arguments))
    }

    private fun export(variables: Map<String, String?>) = variables.forEach { (name, value) ->
        if (value != null) Os.setenv(name, value, true) else Os.unsetenv(name)
    }

    private fun fail(reason: String, error: Throwable) {
        Log.e(TAG, reason, error)
        _status.value = Status.Failed(reason)
    }

    /** Starts the engine again after it stopped. */
    fun restart() {
        _status.value = Status.Starting
        commands.restart()
    }

    private fun follow(event: EngineEvent) {
        when (event) {
            is EngineEvent.Started -> _status.value =
                Status.Running(event.userAgent, event.compatibleUserAgent, event.isSandboxDisabled, event.paintsWithGpu)
            is EngineEvent.FailedToStart -> _status.value = Status.Failed(event.reason)
            EngineEvent.Stopped -> _status.value = Status.Stopped
            else -> {}
        }
    }

    private fun parse(text: String): EngineEvent? = try {
        EngineEvent.parse(Json.parseToJsonElement(text).jsonObject)
    } catch (error: SerializationException) {
        Log.w(TAG, "The engine sent an event that is not valid", error)
        null
    }

    private fun configuration(environment: JsonObject, arguments: List<String>) = buildJsonObject {
        environment.forEach { (key, value) -> put(key, value) }
        put("libraryDirectory", files.libraries)
        put("arguments", jsonArrayOf(complete(arguments)))
    }

    private fun complete(arguments: List<String>) = arguments + "--certificate=${files.certificates.path}"

    /** The processes of the engine inherit these, and find their files through them. */
    private fun exportEnvironmentVariables() {
        val variables = mapOf(
            "HOME" to files.profile.path,
            "TMPDIR" to files.runtime.path,
            "LADYBIRD_PASSKEYS_DIRECTORY" to files.passkeys.path,
            "LADYBIRD_RESOURCE_ROOT" to files.resources.path,
            // The sandbox keeps the network program from the service that marks sockets. Unmarked ones use the same network.
            "ANDROID_NO_USE_FWMARK_CLIENT" to "1",
            "SSL_CERT_FILE" to files.certificates.path,
            "XDG_CACHE_HOME" to files.cache.path,
            "XDG_CONFIG_HOME" to files.profile.resolve("config").path,
            "XDG_DATA_HOME" to files.profile.resolve("data").path,
            "XDG_DOWNLOAD_DIR" to files.downloads.path,
            "XDG_RUNTIME_DIR" to files.runtime.path,
        )
        variables.forEach { (name, value) -> Os.setenv(name, value, true) }
    }

    /**
     * Has the engine show the pages of a window on a surface from now on. Returns once the engine no longer uses the one
     * before.
     */
    fun setSurface(window: Int, surface: Surface?) {
        if (surface == null) surfaces.remove(window) else surfaces[window] = surface
        if (NativeEngine.listener != null) NativeEngine.setSurface(window, surface)
    }

    /** Has the engine show a video on a surface of its own. Returns once the engine no longer uses the one before. */
    fun setPictureInPictureSurface(surface: Surface?) = NativeEngine.setPictureInPictureSurface(surface)

    fun addTouchListener(listener: TouchListener) {
        touchListeners += listener
    }

    fun removeTouchListener(listener: TouchListener) {
        touchListeners -= listener
    }

    private companion object {
        const val TAG = "Engine"
    }
}
