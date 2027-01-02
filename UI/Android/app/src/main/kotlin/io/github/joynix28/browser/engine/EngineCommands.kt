package io.github.joynix28.browser.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** The size of the page area in pixels, and the number of those in a CSS pixel. */
data class Viewport(val width: Int, val height: Int, val devicePixelRatio: Double, val framesPerSecond: Float) {
    /** The same area for a page that is as wide as on the screen of a computer, and so small that it fits on this one. */
    fun forDesktopSite(): Viewport = copy(devicePixelRatio = minOf(devicePixelRatio, width / DESKTOP_WIDTH))

    private companion object {
        /** About what the sites that only have one page for computers are made for. */
        const val DESKTOP_WIDTH = 1100.0
    }
}

/** A file that the user picked, which the engine closes once it has read it. */
data class PickedFile(val name: String, val descriptor: Int, val lastModified: Long?)

data class Position(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Double,
    val altitude: Double?,
    val altitudeAccuracy: Double?,
    val heading: Double?,
    val speed: Double?,
)

/** In the order of `Web::MediaContextMenuAction`. */
enum class MediaMenuAction { TogglePlay, ToggleMute, ToggleControls, ToggleLoop, ToggleStatistics, TogglePictureInPicture, ToggleFullscreen }

/** The number of the window of the browser. Each web application that is open has a window with a number of its own. */
const val BROWSER_WINDOW = 0

/** What the page of an extension is shown in, above that of the tab. It is that of `PageSurface::extension_popup`. */
const val EXTENSION_WINDOW = 1_000_000

/** What the application asks of the engine. `Engine.cpp` carries these out. */
class EngineCommands(private val send: (String) -> Unit) {
    /** The window that each view was last shown in. */
    internal val windowsOfViews = ConcurrentHashMap<Long, Int>()

    private fun command(name: String, build: JsonObjectBuilder.() -> Unit = {}) {
        send(
            buildJsonObject {
                put("command", name)
                build()
            }.toString(),
        )
    }

    private fun command(name: String, viewId: Long, build: JsonObjectBuilder.() -> Unit = {}) {
        command(name) {
            put("view", viewId)
            build()
        }
    }

    private fun JsonObjectBuilder.put(viewport: Viewport) {
        put("width", viewport.width)
        put("height", viewport.height)
        put("devicePixelRatio", viewport.devicePixelRatio)
        put("framesPerSecond", viewport.framesPerSecond)
    }

    // --- Tabs

    /**
     * The engine answers with [EngineEvent.TabCreated], which names the request.
     *
     * @param isNewAddress whether the user wants to go to the address, rather than to come back to the page that was there.
     */
    fun openTab(
        request: Long,
        viewport: Viewport,
        isPrivate: Boolean,
        prefersDark: Boolean,
        url: String? = null,
        navigation: String? = null,
        isNewAddress: Boolean = false,
        window: Int = BROWSER_WINDOW,
    ) = command("openTab") {
        put("request", request)
        put(viewport)
        put("isPrivate", isPrivate)
        put("prefersDark", prefersDark)
        url?.let { put("url", it) }
        navigation?.let { put("navigation", it) }
        put("isNewAddress", isNewAddress)
        put("window", window)
    }

    fun closeTab(viewId: Long) {
        windowsOfViews.remove(viewId)
        command("closeTab", viewId)
    }

    /** Closes the page of a tab, whose history the engine keeps until [openTab] asks for the same tab again. */
    fun putTabToSleep(viewId: Long, tabId: Long) = command("putTabToSleep", viewId) { put("tab", tabId) }

    /**
     * Fills in the fields around the one that the user last went into, each with the value for its autofill field name, as
     * long as the page still is of the origin.
     */
    fun fillInFields(viewId: Long, origin: String, fields: Map<String, String>) = command("fillInFields", viewId) {
        put("origin", origin)
        put("fields", jsonArrayOf(fields.keys.toList()))
        put("values", jsonArrayOf(fields.values.toList()))
    }

    /** The engine answers with [EngineEvent.ManifestFound]. */
    fun findManifest(viewId: Long) = command("findManifest", viewId)

    /** The user closed a tab that had no page at the time. */
    fun forgetTab(tabId: Long) = command("forgetTab") { put("tab", tabId) }

    /** The window for the video of a page has a size now. */
    fun resizePictureInPicture(viewId: Long, viewport: Viewport) = command("pictureInPictureResized", viewId) { put(viewport) }

    /** The user closed the window, or went back to the page, in which the video then goes on. */
    fun closePictureInPicture(viewId: Long, keepsPlaying: Boolean) =
        command("pictureInPictureClosed", viewId) { put("keepsPlaying", keepsPlaying) }

    /** Starts the processes of the engine again once they are gone. */
    /** @param arguments what the engine starts with from now on. */
    fun restart(arguments: List<String>? = null) = command("restart") { if (arguments != null) put("arguments", jsonArrayOf(arguments)) }

    /** Shows a page in the window that it was opened for. */
    fun showTab(viewId: Long, window: Int = BROWSER_WINDOW) {
        windowsOfViews[viewId] = window
        command("showTab", viewId) { put("window", window) }
    }

    fun hideTab(viewId: Long) = command("hideTab", viewId)

    fun setViewport(viewId: Long, viewport: Viewport) = command("setViewport", viewId) { put(viewport) }

    fun setFrameRate(viewId: Long, framesPerSecond: Float) =
        command("setFrameRate", viewId) { put("framesPerSecond", framesPerSecond) }

    fun setTheme(viewId: Long, prefersDark: Boolean) =
        command("setTheme", viewId) { put("prefersDark", prefersDark) }

    fun load(viewId: Long, url: String) = command("load", viewId) { put("url", url) }

    fun goBack(viewId: Long) = command("goBack", viewId)

    fun goForward(viewId: Long) = command("goForward", viewId)

    fun reload(viewId: Long, bypassCache: Boolean = false) =
        command("reload", viewId) { put("bypassCache", bypassCache) }

    fun stop(viewId: Long) = command("stop", viewId)

    fun zoomIn(viewId: Long) = command("zoomIn", viewId)

    fun zoomOut(viewId: Long) = command("zoomOut", viewId)

    fun resetZoom(viewId: Long) = command("resetZoom", viewId)

    fun toggleMute(viewId: Long) = command("toggleMute", viewId)

    fun viewSource(viewId: Long) = command("viewSource", viewId)

    fun takeSnapshot(viewId: Long, path: String) = command("takeSnapshot", viewId) { put("path", path) }

    fun setFullscreen(viewId: Long, isFullscreen: Boolean) =
        command("setFullscreen", viewId) { put("isFullscreen", isFullscreen) }

    fun exitFullscreen(viewId: Long) = command("exitFullscreen", viewId)

    // --- Finding in a page

    fun find(viewId: Long, query: String, matchesCase: Boolean = false) = command("find", viewId) {
        put("query", query)
        put("matchesCase", matchesCase)
    }

    fun findNext(viewId: Long) = command("findNext", viewId)

    fun findPrevious(viewId: Long) = command("findPrevious", viewId)

    fun endFind(viewId: Long) = command("findEnd", viewId)

    // --- Editing

    fun copy(viewId: Long) = command("copy", viewId)

    fun cut(viewId: Long) = command("cut", viewId)

    fun paste(viewId: Long) = command("paste", viewId)

    fun selectAll(viewId: Long) = command("selectAll", viewId)

    fun compose(viewId: Long, text: String) = command("compose", viewId) { put("text", text) }

    /** Puts the text at the caret, in place of [replacementLength] characters from [replacementStart] on, if any. */
    fun commit(viewId: Long, text: String, replacementStart: Int = 0, replacementLength: Int = 0) =
        command("commit", viewId) {
            put("text", text)
            put("replacementStart", replacementStart)
            put("replacementLength", replacementLength)
        }

    fun key(
        viewId: Long,
        isDown: Boolean,
        key: String = "",
        codePoint: Int = 0,
        isRepeat: Boolean = false,
        shift: Boolean = false,
        control: Boolean = false,
        alt: Boolean = false,
    ) = command("key", viewId) {
        put("isDown", isDown)
        put("key", key)
        put("codePoint", codePoint)
        put("isRepeat", isRepeat)
        put("shift", shift)
        put("control", control)
        put("alt", alt)
    }

    // --- The menu of a page

    fun openContextMenu(viewId: Long, x: Float, y: Float) = command("secondaryClick", viewId) {
        put("x", x)
        put("y", y)
    }

    /** Selects the word at a position, and then those up to where the finger goes. */
    fun selectText(viewId: Long, touch: PageInput.Touch, x: Float, y: Float) = command("selectText", viewId) {
        put("action", touch.ordinal)
        put("x", x)
        put("y", y)
    }

    /** The ends of a selection that a finger can take. Once it has one of them, that is the one that moves. */
    enum class SelectionHandle(val engineName: String) { Start("start"), End("end"), Moving("moving") }

    /** Moves an end of the selection to a position. */
    fun moveSelectionHandle(viewId: Long, handle: SelectionHandle, x: Float, y: Float) = command("moveSelectionHandle", viewId) {
        put("handle", handle.engineName)
        put("x", x.roundToInt())
        put("y", y.roundToInt())
    }

    /** The engine answers with [EngineEvent.InputMethodChanged], which tells where the selection is by now. */
    fun requestSelection(viewId: Long) = command("requestSelection", viewId)

    enum class MenuTarget(val engineName: String) { Link("link"), Resource("resource") }

    enum class MenuAction(val engineName: String) {
        Open("open"),
        OpenInNewTab("openInNewTab"),
        OpenInPrivateTab("openInPrivateTab"),
        Download("download"),
    }

    fun navigateFromMenu(viewId: Long, menu: Long, target: MenuTarget, action: MenuAction) =
        command("menuNavigation", viewId) {
            put("menu", menu)
            put("target", target.engineName)
            put("action", action.engineName)
        }

    fun controlMediaOfMenu(viewId: Long, action: MediaMenuAction) =
        command("menuMedia", viewId) { put("action", action.ordinal) }

    fun copyImageOfMenu(viewId: Long) = command("copyImage", viewId)

    // --- Accessibility

    fun requestAccessibilityTree(viewId: Long) = command("requestAccessibilityTree", viewId)

    fun performAccessibilityAction(viewId: Long, node: Long, action: String) =
        command("performAccessibilityAction", viewId) {
            put("node", node)
            put("action", action)
        }

    // --- Permissions

    fun setPermission(viewId: Long, origin: String, permission: Permission, decision: PermissionDecision?) =
        command("setPermission", viewId) {
            put("origin", origin)
            put("permission", permission.engineName)
            decision?.let { put("decision", it.ordinal) }
        }

    fun resetPermissions(viewId: Long, origin: String) =
        command("resetPermissions", viewId) { put("origin", origin) }

    fun captureAuthorizationChanged(permission: Permission, granted: Boolean) =
        command("captureAuthorizationChanged") {
            put("device", permission.engineName)
            put("granted", granted)
        }

    // --- Extensions

    /** Has the extensions run, once the engine was told of the tabs. */
    fun startExtensions() = command("startExtensions")

    /** The engine asks whether to go on with [Question.InstallExtension]. */
    fun installExtension(path: String) = command("installExtension") { put("path", path) }

    fun setExtensionEnabled(extensionId: String, isEnabled: Boolean) = command("setExtensionEnabled") {
        put("extension", extensionId)
        put("isEnabled", isEnabled)
    }

    fun setExtensionAllowedInPrivateTabs(extensionId: String, isAllowed: Boolean) =
        command("setExtensionAllowedInPrivateTabs") {
            put("extension", extensionId)
            put("isAllowed", isAllowed)
        }

    fun removeExtension(extensionId: String) = command("removeExtension") { put("extension", extensionId) }

    /** What the button of an extension does for the page in the view. */
    fun clickExtension(viewId: Long, button: ExtensionButton) = command("clickExtension", viewId) {
        put("extension", button.id)
        put("kind", button.kind)
    }

    fun openExtensionOptions(viewId: Long, extensionId: String) =
        command("openExtensionOptions", viewId) { put("extension", extensionId) }

    /** The user put the page of an extension away. */
    fun closeExtensionPopup(viewId: Long) = command("closeExtensionPopup", viewId)

    /**
     * Tells extensions of the tabs, in their order.
     *
     * @param views the views of the tabs, or null for a tab whose page is not loaded.
     */
    fun reportTabs(isPrivate: Boolean, views: List<Long?>, current: Int?, isFocused: Boolean, isClosing: Boolean) =
        command("reportTabs") {
            put("isPrivate", isPrivate)
            put("views", JsonArray(views.map { JsonPrimitive(it) }))
            current?.let { put("current", it) }
            put("isFocused", isFocused)
            put("isClosing", isClosing)
        }

    // --- Pages as files

    /** The engine answers with [EngineEvent.PictureWritten]. */
    fun writePicture(viewId: Long, path: String) = command("writePicture", viewId) { put("path", path) }

    /** The engine answers with [EngineEvent.SourceWritten]. */
    fun writeSource(viewId: Long, path: String) = command("writeSource", viewId) { put("path", path) }

    // --- Passkeys

    /** Asks for all passkeys with what signs with them, which the secret of the user opens. */
    fun exportPasskeys(secret: String) = command("exportPasskeys") { put("secret", secret) }

    fun importPasskeys(secret: String, passkeys: List<JsonObject>) = command("importPasskeys") {
        put("secret", secret)
        put("passkeys", JsonArray(passkeys))
    }

    // --- Answers

    private fun answer(question: Question, build: JsonObjectBuilder.() -> Unit = {}) = command("answer") {
        put("id", question.id)
        build()
    }

    fun answer(question: Question.Alert) = answer(question) {}

    fun answer(question: Question.Confirm, accepted: Boolean) = answer(question) { put("accepted", accepted) }

    fun answer(question: Question.Prompt, text: String?) = answer(question) { text?.let { put("text", it) } }

    fun answer(question: Question.LeavePage, accepted: Boolean) = answer(question) { put("accepted", accepted) }

    fun answer(question: Question.OpenExternalApplication, accepted: Boolean) =
        answer(question) { put("accepted", accepted) }

    /** Without a user name, the site shows the page for someone who did not sign in. */
    fun answer(question: Question.SignIn, userName: String?, password: String) = answer(question) {
        if (userName != null) {
            put("userName", userName)
            put("password", password)
        }
    }

    fun answer(question: Question.Paste, accepted: Boolean) = answer(question) { put("accepted", accepted) }

    fun answer(question: Question.AskPermission, outcome: PermissionOutcome) =
        answer(question) { put("outcome", outcome.engineName) }

    fun answer(question: Question.PickDate, value: String?) = answer(question) { value?.let { put("value", it) } }

    fun answer(question: Question.PasskeyChoice, index: Int?) = answer(question) { index?.let { put("index", it) } }

    fun answer(question: Question.PasskeySecret, secret: String?) = answer(question) { secret?.let { put("secret", it) } }

    fun answer(question: Question.Select, item: Long?) = answer(question) { item?.let { put("item", it) } }

    fun answer(question: Question.PickFiles, files: List<PickedFile>) = answer(question) {
        put(
            "files",
            JsonArray(
                files.map { file ->
                    buildJsonObject {
                        put("name", file.name)
                        put("descriptor", file.descriptor)
                        file.lastModified?.let { put("lastModified", it) }
                    }
                },
            ),
        )
    }

    fun answer(question: Question.CaptureAuthorization, granted: Boolean) =
        answer(question) { put("granted", granted) }

    fun answer(question: Question.InstallExtension, accepted: Boolean) = answer(question) { put("accepted", accepted) }

    fun answer(question: Question.GrantExtensionRights, accepted: Boolean) =
        answer(question) { put("accepted", accepted) }

    fun answer(question: Question.MediaKeys, reply: JsonObject) = answer(question) { put("answer", reply.toString()) }

    fun answer(question: Question.ReadClipboard, text: String?, html: String?) = answer(question) {
        text?.let { put("text", it) }
        html?.let { put("html", it) }
    }

    fun answer(question: Question.DownloadPath, path: String?) = answer(question) { path?.let { put("path", it) } }

    /** Without a position, [isDenied] tells whether the system keeps it from the browser. */
    fun answer(question: Question.Position, position: Position?, isDenied: Boolean) =
        answer(question) { put(position, isDenied) }

    fun answer(question: Question.ExternalHandler, handler: Long?, name: String?) = answer(question) {
        handler?.let { put("handler", it) }
        name?.let { put("name", it) }
    }

    fun answer(question: Question.ExternalLaunch, launched: Boolean) = answer(question) { put("launched", launched) }

    fun answer(question: Question.ClearHistory, success: Boolean) = answer(question) { put("success", success) }

    private fun JsonObjectBuilder.put(position: Position?, isDenied: Boolean) {
        if (position == null) {
            put("isDenied", isDenied)
            return
        }
        put("latitude", position.latitude)
        put("longitude", position.longitude)
        put("accuracy", position.accuracy)
        position.altitude?.let { put("altitude", it) }
        position.altitudeAccuracy?.let { put("altitudeAccuracy", it) }
        position.heading?.let { put("heading", it) }
        position.speed?.let { put("speed", it) }
    }

    fun sendPosition(watch: Long, position: Position?, isDenied: Boolean) = command("position") {
        put("watch", watch)
        put(position, isDenied)
    }

    /** The user goes on choosing until the picker is closed. */
    fun updateColorPicker(viewId: Long, picker: Long, color: Int?, isClosed: Boolean) =
        command("updateColorPicker", viewId) {
            put("picker", picker)
            color?.let { put("color", it) }
            put("isClosed", isClosed)
        }

    // --- Downloads, notifications and media

    fun cancelDownload(id: Long) = command("cancelDownload") { put("id", id) }

    fun pauseDownload(id: Long) = command("pauseDownload") { put("id", id) }

    fun resumeDownload(id: Long) = command("resumeDownload") { put("id", id) }

    fun retryDownload(id: Long) = command("retryDownload") { put("id", id) }

    fun removeDownload(id: Long) = command("removeDownload") { put("id", id) }

    fun notificationShown(id: Long) = command("notificationShown") { put("id", id) }

    fun notificationFailed(id: Long) = command("notificationFailed") { put("id", id) }

    fun notificationClicked(id: Long) = command("notificationClicked") { put("id", id) }

    fun notificationClosed(id: Long, byUser: Boolean) = command("notificationClosed") {
        put("id", id)
        put("byUser", byUser)
    }

    fun controlMedia(action: MediaSessionState.Action, seekTime: Double? = null) = command("mediaAction") {
        put("action", action.ordinal)
        seekTime?.let { put("seekTime", it) }
    }

    // --- The browser

    /** Changes the settings of the engine by those in the object. A null member goes back to its default. */
    fun updateSettings(changes: JsonObject) = command("updateSettings") { put("changes", changes.toString()) }

    fun updateEnvironment(environment: JsonObject) = command("updateEnvironment") {
        environment.forEach { (key, value) -> put(key, value) }
    }

    fun setUserAgent(userAgent: String) = command("setUserAgent") { put("userAgent", userAgent) }

    fun fetchSearchSuggestions(request: Long, engine: String, query: String, isPrivate: Boolean) =
        command("fetchSearchSuggestions") {
            put("request", request)
            put("engine", engine)
            put("query", query)
            put("isPrivate", isPrivate)
        }

    fun endPrivateSession() = command("endPrivateSession")

    fun setBlocksPopUps(blocks: Boolean) = command("setBlocksPopUps") { put("blocks", blocks) }

    /** Removes what sites left, and the files that the engine keeps to show pages faster. */
    /** @param since in milliseconds since 1970. */
    /** @param keptSites the sites whose data stays. */
    fun clearBrowsingData(cachedFiles: Boolean, siteData: Boolean, since: Long = 0, keptSites: Set<String> = emptySet()) = command("clearBrowsingData") {
        put("keptSites", JsonArray(keptSites.map(::JsonPrimitive)))
        put("cachedFiles", cachedFiles)
        put("siteData", siteData)
        put("since", since)
    }

    /** Removes what the sites with these hosts left. */
    fun clearDataOfHosts(hosts: List<String>) = command("clearDataOfHosts") { put("hosts", jsonArrayOf(hosts)) }

    fun timeZoneChanged() = command("timeZoneChanged")
}

internal fun jsonArrayOf(texts: List<String>): JsonElement = JsonArray(texts.map(::JsonPrimitive))
