// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.extensions

import android.content.Context
import android.net.Uri
import android.util.Log
import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.ExtensionButton
import io.github.joynix28.browser.engine.InstalledExtension
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.tabs.TabsState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/** The page that the button of an extension opened, for the page in another view. */
data class ExtensionPopup(val viewId: Long, val ownerViewId: Long, val extensionId: String, val height: Int, val isReady: Boolean)

/** The extensions: those that the browser comes with, and those that the user added. */
class Extensions(
    private val context: Context,
    private val commands: EngineCommands,
    private val updates: ExtensionUpdates,
    private val scope: CoroutineScope,
    private val removed: RemovedExtensions,
) {
    private val mutableInstalled = MutableStateFlow<List<InstalledExtension>?>(null)
    val installed: StateFlow<List<InstalledExtension>?> = mutableInstalled.asStateFlow()

    private val mutableButtons = MutableStateFlow<List<ExtensionButton>>(emptyList())
    val buttons: StateFlow<List<ExtensionButton>> = mutableButtons.asStateFlow()

    /**
     * Whether Ghostery is on and blocks nothing yet, as the mark on its button says. It starts once the user agrees to its terms,
     * which it asks for on a page of its own. That is between the user and Ghostery, so the browser only shows the way there.
     */
    val isGhosteryWaiting: Flow<Boolean> = buttons.map { all ->
        all.any { it.id == BundledExtension.Ghostery.id && it.stateIn(null).badge == MARK_OF_WAITING }
    }.distinctUntilChanged()

    private val mutablePopup = MutableStateFlow<ExtensionPopup?>(null)
    val popup: StateFlow<ExtensionPopup?> = mutablePopup.asStateFlow()

    /** Why the last extension that the user wanted could not be installed. */
    private val mutableNotice = MutableStateFlow<EngineEvent.ExtensionNotice?>(null)
    val notice: StateFlow<EngineEvent.ExtensionNotice?> = mutableNotice.asStateFlow()

    /** Where packages wait for the engine to read them. */
    private val directory = File(context.cacheDir, "extensions")

    /** One is installed at a time, so that it is clear which one the engine asks about. */
    private val lock = Mutex()

    /** What the engine is installing without the user having to answer for it, and whether it did. */
    private var bundledInstall: CompletableDeferred<Boolean>? = null

    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.ExtensionsInstalled -> mutableInstalled.value = event.extensions
            is EngineEvent.ExtensionButtonsChanged -> mutableButtons.value = event.buttons
            is EngineEvent.ExtensionNotice -> {
                Log.i(TAG, "${event.title}: ${event.text}")
                val install = bundledInstall
                if (install != null) install.complete(false) else mutableNotice.value = event
            }
            is EngineEvent.ExtensionPopupOpened ->
                mutablePopup.value = ExtensionPopup(event.viewId, event.ownerViewId, event.extensionId, event.height, isReady = false)
            is EngineEvent.ExtensionPopupResized -> changePopup(event.viewId) { it.copy(height = event.height) }
            is EngineEvent.ExtensionPopupReady -> changePopup(event.viewId) { it.copy(isReady = true) }
            is EngineEvent.ExtensionPopupClosed -> changePopup(event.viewId) { null }
            EngineEvent.Stopped -> {
                mutableInstalled.value = null
                mutableButtons.value = emptyList()
                mutablePopup.value = null
            }
            else -> {}
        }
    }

    private fun changePopup(viewId: Long, change: (ExtensionPopup) -> ExtensionPopup?) {
        val popup = mutablePopup.value ?: return
        if (popup.viewId == viewId) mutablePopup.value = change(popup)
    }

    /** Tells extensions of the tabs from now on, each time that the engine starts. */
    fun follow(tabs: StateFlow<TabsState>, status: StateFlow<Engine.Status>) {
        val reports = TabReports(commands)
        var isStarted = false
        scope.launch {
            combine(tabs.filter { it.isRestored }, status, ::Pair).collect { (state, status) ->
                if (status !is Engine.Status.Running) {
                    reports.forget()
                    isStarted = false
                    return@collect
                }
                reports.report(state)
                if (!isStarted) commands.startExtensions()
                isStarted = true
            }
        }
    }

    /** Installs what the browser comes with, unless the user removed it, and keeps it up to date. */
    fun start() {
        scope.launch {
            val installed = mutableInstalled.filterNotNull().first()
            for (extension in BundledExtension.entries) {
                if (extension.id in removed.ids()) continue
                val file = copy(extension) ?: continue
                val version = withContext(Dispatchers.IO) { ExtensionPackage.read(file)?.version } ?: continue
                val current = installed.find { it.id == extension.id }
                if (current == null || isLaterVersion(version, current.version)) install(extension, file, isNew = current == null)
                file.delete()
            }
            updates.run(
                versionOf = { extension -> mutableInstalled.value?.find { it.id == extension.id }?.version },
                install = { extension, file -> install(extension, file, isNew = false) },
            )
        }
    }

    private suspend fun copy(extension: BundledExtension): File? = withContext(Dispatchers.IO) {
        try {
            directory.mkdirs()
            val file = File(directory, extension.asset.substringAfterLast('/'))
            context.assets.open(extension.asset).use { source -> file.outputStream().use(source::copyTo) }
            file
        } catch (_: IOException) {
            // A build without the packages goes without them.
            null
        }
    }

    private suspend fun install(extension: BundledExtension, file: File, isNew: Boolean) {
        val isInstalled = lock.withLock {
            val install = CompletableDeferred<Boolean>()
            bundledInstall = install
            commands.installExtension(file.path)
            val wasAccepted = withTimeoutOrNull(TIME_TO_INSTALL) { install.await() } ?: false
            bundledInstall = null
            wasAccepted && withTimeoutOrNull(TIME_TO_INSTALL) {
                mutableInstalled.first { all -> all.orEmpty().any { it.id == extension.id } }
            } != null
        }
        Log.i(TAG, "${extension.title} was installed: $isInstalled")
        // What the browser comes with protects the private tabs too, which the user has to allow for other extensions.
        if (isInstalled && isNew) commands.setExtensionAllowedInPrivateTabs(extension.id, isAllowed = true)
    }

    /** Answers for the extensions that the browser comes with. Returns false for what the user has to answer. */
    fun answer(question: Question.InstallExtension): Boolean {
        val install = bundledInstall ?: return false
        commands.answer(question, accepted = question.isSigned)
        install.complete(question.isSigned)
        return true
    }

    /** Installs a package that the browser got, which the engine asks the user about. */
    fun installFrom(file: File) {
        scope.launch { lock.withLock { commands.installExtension(file.path) } }
    }

    /** Installs the package that the user picked, which the engine asks the user about. */
    fun installFrom(uri: Uri) {
        scope.launch {
            lock.withLock {
                val file = withContext(Dispatchers.IO) {
                    try {
                        directory.mkdirs()
                        val file = File(directory, "picked.xpi")
                        context.contentResolver.openInputStream(uri)?.use { source -> file.outputStream().use(source::copyTo) }
                        file
                    } catch (_: IOException) {
                        null
                    }
                }
                if (file != null) commands.installExtension(file.path)
            }
        }
    }

    fun putBack(extension: BundledExtension) {
        removed.remove(extension.id)
        scope.launch {
            val file = copy(extension) ?: return@launch
            install(extension, file, isNew = true)
            file.delete()
        }
    }

    fun setEnabled(extensionId: String, isEnabled: Boolean) = commands.setExtensionEnabled(extensionId, isEnabled)

    fun setAllowedInPrivateTabs(extensionId: String, isAllowed: Boolean) =
        commands.setExtensionAllowedInPrivateTabs(extensionId, isAllowed)

    fun remove(extensionId: String) {
        if (BundledExtension.of(extensionId) != null) removed.add(extensionId)
        commands.removeExtension(extensionId)
    }

    fun closePopup() {
        mutablePopup.value?.let { commands.closeExtensionPopup(it.viewId) }
        mutablePopup.value = null
    }

    fun forgetNotice() {
        mutableNotice.value = null
    }

    private companion object {
        const val TAG = "Extensions"

        /** What Ghostery puts on its button until the user agreed, see its src/background/action.js. */
        const val MARK_OF_WAITING = "!"
        val TIME_TO_INSTALL = 60.seconds
    }
}
