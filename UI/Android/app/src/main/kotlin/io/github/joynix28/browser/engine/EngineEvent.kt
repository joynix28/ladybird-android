package io.github.joynix28.browser.engine

import androidx.annotation.ColorInt
import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** What the engine tells of the page in a tab. The engine sends all of it again whenever any of it changes. */
data class PageState(
    val url: String = "",
    val displayedUrl: String = "",
    val title: String = "",
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val zoomLevel: Double = 1.0,
    val isMuted: Boolean = false,
    val hasCrashed: Boolean = false,
    val ranOutOfMemory: Boolean = false,
    val backgroundColor: Int = 0,
    /** The site as the blocker names it, for the sites on which it is off. */
    val site: String? = null,
    val origin: String? = null,
    val indicators: Set<Indicator> = emptySet(),
    val permissions: List<SitePermission> = emptyList(),
) {
    /** In the order of `WebView::TabIndicator`. */
    enum class Indicator { PlayingAudio, UsingLocation, UsingMicrophone, UsingCamera, SharingDisplay }
}

/** In the order of `WebView::PermissionDecision`. */
enum class PermissionDecision { Allow, AllowOnce, Block }

data class SitePermission(val permission: Permission, val decision: PermissionDecision?, val isRequested: Boolean)

enum class Permission(val engineName: String) {
    Camera("camera"),
    Location("geolocation"),
    Microphone("microphone"),
    Notifications("notifications"),
    ;

    companion object {
        fun fromEngineName(name: String?): Permission? = entries.find { it.engineName == name }
    }
}

enum class PermissionOutcome(val engineName: String) {
    AllowAlways("allowAlways"),
    AllowOnce("allowOnce"),
    Block("block"),
    Dismissed("dismissed"),
}

data class InputMethodState(
    val isEnabled: Boolean = false,
    val isSensitive: Boolean = false,
    val mode: Mode = Mode.Text,
    val cursor: Int = 0,
    val anchor: Int = 0,
    val textBefore: String = "",
    val textAfter: String = "",
    /** What is selected on the page, be it in a field or not. */
    val selection: TextSelection? = null,
) {
    enum class Mode { None, Text, Telephone, Url, Email, Numeric, Decimal, Search }
}

/** The line at one end of a selection, from its top on, in pixels of the page area. */
data class SelectionEnd(val x: Int, val y: Int, val height: Int) {
    val bottom: Int get() = y + height
}

data class TextSelection(val start: SelectionEnd, val end: SelectionEnd)

data class ContextMenu(
    val id: Long,
    val x: Int,
    val y: Int,
    val isEditable: Boolean,
    val selectedText: String?,
    val linkUrl: String?,
    val resourceUrl: String?,
    val canCopyImage: Boolean,
    val media: Media?,
) {
    data class Media(
        val isVideo: Boolean,
        val isPlaying: Boolean,
        val isMuted: Boolean,
        val isLooping: Boolean,
        val hasControls: Boolean,
        val url: String?,
    )

    val isEmpty: Boolean
        get() = !isEditable && selectedText == null && linkUrl == null && resourceUrl == null && media == null
}

data class SelectItem(
    val id: Long?,
    val label: String,
    val isSelected: Boolean,
    val isDisabled: Boolean,
    val group: String?,
    val isSeparator: Boolean,
)

/** What a page or the engine waits for an answer to. The answer names the question by its number. */
/** The colors along the top and the bottom of a page, which the browser goes on with up to the edges of the screen. */
@Immutable
data class PageEdges(@param:ColorInt val top: Int, @param:ColorInt val bottom: Int)

sealed interface Question {
    val id: Long

    /** None for a question that is not about one tab. */
    val viewId: Long?

    data class Alert(override val id: Long, override val viewId: Long?, val origin: String, val message: String) :
        Question

    data class Confirm(override val id: Long, override val viewId: Long?, val origin: String, val message: String) :
        Question

    data class Prompt(
        override val id: Long,
        override val viewId: Long?,
        val origin: String,
        val message: String,
        val defaultValue: String,
    ) : Question

    data class LeavePage(override val id: Long, override val viewId: Long?) : Question

    data class OpenExternalApplication(
        override val id: Long,
        override val viewId: Long?,
        val url: String,
        val origin: String,
        val application: String,
    ) : Question

    data class SignIn(override val id: Long, override val viewId: Long?, val url: String) : Question

    data class Paste(override val id: Long, override val viewId: Long?) : Question

    data class AskPermission(
        override val id: Long,
        override val viewId: Long?,
        val permission: Permission,
        val origin: String,
        val isDeniedBySystem: Boolean,
    ) : Question

    /** Which of the user's passkeys to sign in with, or whether to go on. The options are the names of the accounts. */
    data class PasskeyChoice(
        override val id: Long,
        override val viewId: Long?,
        val kind: Kind,
        val site: String,
        val options: List<String>,
    ) : Question {
        enum class Kind { Account, AccountForField, Authenticator, TryAgain }
    }

    /**
     * What opens the passkeys of the browser, which the application only gives once the system verified the user.
     *
     * @param isNew whether there are none yet, so that a secret has to be made.
     */
    data class PasskeySecret(override val id: Long, override val viewId: Long?, val site: String, val isNew: Boolean) :
        Question

    data class PickDate(
        override val id: Long,
        override val viewId: Long?,
        val type: String,
        val value: String,
        val minimum: String,
        val maximum: String,
    ) : Question

    data class Select(override val id: Long, override val viewId: Long?, val items: List<SelectItem>) : Question

    data class PickFiles(
        override val id: Long,
        override val viewId: Long?,
        val types: List<String>,
        val allowsMultiple: Boolean,
    ) : Question

    // The application answers the rest of these without asking the user, or has the system ask.

    data class CaptureAuthorization(override val id: Long, val permission: Permission) : Question {
        override val viewId = null
    }

    /** Whether an extension is installed, which may do what the groups say. */
    data class InstallExtension(
        override val id: Long,
        val title: String,
        val version: String,
        val rights: List<ExtensionRights>,
        /** Whether the developers of Firefox looked at it, and nobody changed it since. */
        val isSigned: Boolean,
        val isUpdate: Boolean,
    ) : Question {
        override val viewId = null
    }

    /** Whether an extension may do more than it could when it was installed. */
    data class GrantExtensionRights(override val id: Long, val title: String, val rights: List<ExtensionRights>) :
        Question {
        override val viewId = null
    }

    /** What a page asks of a key system of the device, as [io.github.joynix28.browser.drm.MediaKeysHost] reads it. */
    data class MediaKeys(
        override val id: Long,
        override val viewId: Long?,
        val origin: String,
        val request: JsonObject,
    ) : Question

    data class ReadClipboard(override val id: Long) : Question {
        override val viewId = null
    }

    data class DownloadPath(override val id: Long, val fileName: String) : Question {
        override val viewId = null
    }

    data class Position(override val id: Long) : Question {
        override val viewId = null
    }

    data class ExternalHandler(override val id: Long, val url: String) : Question {
        override val viewId = null
    }

    data class ExternalLaunch(override val id: Long, val handler: Long, val url: String) : Question {
        override val viewId = null
    }

    data class ClearHistory(override val id: Long, val since: Long) : Question {
        override val viewId = null
    }
}

data class DownloadState(
    val id: Long,
    val isPrivate: Boolean,
    val url: String,
    val destination: String,
    val status: Status,
    val downloadedSize: Long,
    val totalSize: Long?,
    val bytesPerSecond: Long?,
    val error: String?,
    val canResume: Boolean,
    val canRetry: Boolean,
    val createdAt: Long,
) {
    enum class Status(val engineName: String) {
        InProgress("inProgress"),
        Paused("paused"),
        Completed("completed"),
        Canceled("canceled"),
        Failed("failed"),
    }

    val fileName: String
        get() = destination.substringAfterLast('/')

    /** From 0 to 1, if the server told the size. */
    val progress: Float?
        get() = totalSize?.takeIf { it > 0 }?.let { (downloadedSize.toFloat() / it).coerceIn(0f, 1f) }
}

data class WebNotification(
    val id: Long,
    val replaces: Long?,
    val title: String,
    val body: String,
    val tag: String,
    val site: String,
    val isSilent: Boolean,
    val icon: String?,
)

data class MediaSessionState(
    val title: String,
    val artist: String,
    val album: String,
    val playback: Playback,
    val duration: Double?,
    val position: Double?,
    val playbackRate: Double,
    val actions: Set<Action>,
    val artwork: String?,
) {
    /** In the order of `MediaSessionPlaybackState` in MediaSession.idl. */
    enum class Playback { None, Paused, Playing }

    /** In the order of `MediaSessionAction` in MediaSession.idl. */
    enum class Action {
        Play,
        Pause,
        SeekBackward,
        SeekForward,
        PreviousTrack,
        NextTrack,
        SkipAd,
        Stop,
        SeekTo,
    }
}

/** A node of a page as assistive technology sees it. */
data class PageNode(
    val id: Long,
    val parentId: Long,
    val children: List<Long>,
    val role: String,
    val name: String,
    val display: String,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val headingLevel: Int,
    val url: String,
    val description: String,
    val value: String,
    val isFocused: Boolean,
    val isDisabled: Boolean,
    val isClickable: Boolean,
    val isSelected: Boolean,
    /** 0 if the node cannot be checked, then unchecked, checked and mixed. */
    val checked: Int,
    /** 0 if the node cannot be expanded, then collapsed and expanded. */
    val expanded: Int,
    val language: String,
)

/** What the engine tells the application. `HubConnection.cpp` sends these. */
sealed interface EngineEvent {
    data class Started(
        val userAgent: String,
        val compatibleUserAgent: String,
        val isSandboxDisabled: Boolean,
        val paintsWithGpu: Boolean,
    ) : EngineEvent

    data class FailedToStart(val reason: String) : EngineEvent

    data object Stopped : EngineEvent

    /** The pictures that the graphics chip makes of pages do not get to the screen of this device. */
    data class DisplayFailed(val reason: String) : EngineEvent

    /** The view is missing if the engine could not make one. */
    data class TabCreated(val request: Long, val viewId: Long?, val state: PageState) : EngineEvent

    data class TabOpened(
        val viewId: Long,
        val sourceViewId: Long?,
        val activate: Boolean,
        val isPrivate: Boolean?,
        val state: PageState,
    ) : EngineEvent

    data class OpenUrls(
        val urls: List<String>,
        val sourceViewId: Long?,
        val activate: Boolean,
        val isPrivate: Boolean,
    ) : EngineEvent

    data class OpenNavigation(
        val url: String,
        val navigation: String,
        val sourceViewId: Long?,
        val activate: Boolean,
        val isPrivate: Boolean,
    ) : EngineEvent

    data class TabActivated(val viewId: Long) : EngineEvent

    data class TabClosed(val viewId: Long) : EngineEvent

    data class TabChanged(val viewId: Long, val state: PageState) : EngineEvent

    /** The icon is a PNG in base64. */
    data class IconChanged(val viewId: Long, val icon: String?) : EngineEvent

    data class PageVisited(val viewId: Long, val url: String, val title: String?, val isReload: Boolean) : EngineEvent

    data class PageTitleChanged(val viewId: Long, val url: String, val title: String) : EngineEvent

    data class LoadFinished(val viewId: Long, val url: String) : EngineEvent

    data class PageCrashed(val viewId: Long, val ranOutOfMemory: Boolean) : EngineEvent

    data class InputMethodChanged(val viewId: Long, val state: InputMethodState) : EngineEvent

    data class FindResult(val viewId: Long, val current: Int, val total: Int?) : EngineEvent

    data class WakeLockChanged(val viewId: Long, val isHeld: Boolean) : EngineEvent

    data class FullscreenChanged(val viewId: Long, val isFullscreen: Boolean) : EngineEvent

    data class ValidationMessage(val viewId: Long, val x: Int, val y: Int, val message: String) : EngineEvent

    data class ContextMenuRequested(val viewId: Long, val menu: ContextMenu) : EngineEvent

    data class ColorPickerRequested(val viewId: Long, val picker: Long, val color: Int) : EngineEvent

    data class ColorPickerWithdrawn(val viewId: Long) : EngineEvent

    data class AccessibilityTree(val viewId: Long, val nodes: List<PageNode>) : EngineEvent

    data class AccessibilityTreeChanged(val viewId: Long) : EngineEvent

    data class AccessibilityFocusChanged(val viewId: Long, val node: Long) : EngineEvent

    data class QuestionAsked(val question: Question) : EngineEvent

    data class QuestionWithdrawn(val id: Long) : EngineEvent

    // --- Extensions

    data class ExtensionsInstalled(val extensions: List<InstalledExtension>) : EngineEvent

    data class ExtensionButtonsChanged(val buttons: List<ExtensionButton>) : EngineEvent

    /** What became of an extension that was installed or changed, or why that failed. */
    data class ExtensionNotice(val title: String, val text: String) : EngineEvent

    /** The page of an extension wants the user to pick a file with an extension. */
    data object ExtensionWanted : EngineEvent

    /**
     * The button of an extension opens a page, for the page in another view.
     *
     * @param height in the pixels of the page.
     */
    data class ExtensionPopupOpened(val viewId: Long, val ownerViewId: Long, val extensionId: String, val height: Int) :
        EngineEvent

    data class ExtensionPopupResized(val viewId: Long, val height: Int) : EngineEvent

    /** There is something to see of the page now. */
    data class ExtensionPopupReady(val viewId: Long) : EngineEvent

    data class ExtensionPopupClosed(val viewId: Long) : EngineEvent

    /** A page goes somewhere, which has not answered yet. */
    data class NavigationStarted(val viewId: Long, val url: String) : EngineEvent

    /** A picture of all of the page was asked for. */
    data class PictureWritten(val viewId: Long, val path: String, val isComplete: Boolean) : EngineEvent

    data class SourceWritten(val viewId: Long, val path: String, val isComplete: Boolean) : EngineEvent

    /** The passkeys with what signs with them, or null if the secret did not open them. */
    data class PasskeysExported(val passkeys: List<JsonObject>?) : EngineEvent {
        /** NB: Passkeys stay out of logs. */
        override fun toString() = "PasskeysExported(${passkeys?.size})"
    }

    /** How many of the passkeys that the application gave the engine has now, or null if the secret did not open the others. */
    data class PasskeysImported(val count: Int?) : EngineEvent

    data class ClipboardSet(val text: String?, val html: String?, val image: String?) : EngineEvent

    data class DownloadChanged(val download: DownloadState) : EngineEvent

    data class DownloadRemoved(val id: Long) : EngineEvent

    data class NotificationShown(val notification: WebNotification) : EngineEvent

    data class NotificationClosed(val id: Long) : EngineEvent

    data class MediaSessionChanged(val session: MediaSessionState?) : EngineEvent

    data class PositionWatchStarted(val watch: Long) : EngineEvent

    data class PositionWatchStopped(val watch: Long) : EngineEvent

    data class SearchSuggestions(val request: Long, val body: String?) : EngineEvent

    data class SnapshotTaken(val viewId: Long, val path: String?) : EngineEvent

    data class PageEdgesChanged(val viewId: Long, val edges: PageEdges) : EngineEvent

    /** The user went into a field that takes what the autofill field name says, such as "username". */
    data class AutofillFieldEntered(val viewId: Long, val origin: String, val field: String) : EngineEvent

    /** The user is about to submit these, by their autofill field names. */
    data class AutofillFieldsSubmitted(val viewId: Long, val origin: String, val fields: Map<String, String>) : EngineEvent {
        /** NB: Passwords stay out of logs. */
        override fun toString() = "AutofillFieldsSubmitted($viewId, $origin, ${fields.keys})"
    }

    /** The address of the manifest of the page, if it is a web application. */
    data class ManifestFound(val viewId: Long, val url: String?) : EngineEvent

    data class PasskeyPromptDismissed(val viewId: Long) : EngineEvent

    /** A page has its video go on in a small window. The video has a view of its own. */
    data class PictureInPictureOpened(val viewId: Long, val owner: Long, val width: Int, val height: Int) : EngineEvent

    data class PictureInPictureVideoChanged(val viewId: Long, val width: Int, val height: Int) : EngineEvent

    data class PictureInPictureClosed(val viewId: Long) : EngineEvent

    data class Failure(val message: String) : EngineEvent

    companion object {
        /** The event, or null for one that the application has no use for. */
        fun parse(json: JsonObject): EngineEvent? {
            val viewId = json.long("view") ?: 0
            return when (json.text("event")) {
                "engineStarted" -> Started(
                    json.text("userAgent").orEmpty(),
                    json.text("compatibleUserAgent").orEmpty(),
                    json.boolean("isSandboxDisabled"),
                    json.boolean("paintsWithGpu"),
                )
                "engineFailed" -> FailedToStart(json.text("reason").orEmpty())
                "engineStopped" -> Stopped
                "displayFailed" -> DisplayFailed(json.text("reason").orEmpty())
                "tabCreated" -> TabCreated(json.long("request") ?: 0, json.long("view"), parsePageState(json))
                "tabOpened" -> TabOpened(
                    viewId,
                    json.long("sourceView"),
                    json.boolean("activate"),
                    if ("isPrivate" in json) json.boolean("isPrivate") else null,
                    parsePageState(json),
                )
                "openUrls" -> OpenUrls(
                    json.texts("urls"),
                    json.long("sourceView"),
                    json.boolean("activate"),
                    json.boolean("isPrivate"),
                )
                "openNavigation" -> OpenNavigation(
                    json.text("url").orEmpty(),
                    json.text("navigation") ?: return null,
                    json.long("sourceView"),
                    json.boolean("activate"),
                    json.boolean("isPrivate"),
                )
                "tabActivated" -> TabActivated(viewId)
                "tabClosed" -> TabClosed(viewId)
                "tabChanged" -> TabChanged(viewId, parsePageState(json))
                "iconChanged" -> IconChanged(viewId, json.text("icon"))
                "pageVisited" -> PageVisited(
                    viewId,
                    json.text("url") ?: return null,
                    json.text("title"),
                    json.boolean("isReload"),
                )
                "pageTitleChanged" -> PageTitleChanged(
                    viewId,
                    json.text("url") ?: return null,
                    json.text("title").orEmpty(),
                )
                "loadFinished" -> LoadFinished(viewId, json.text("url").orEmpty())
                "navigationStarted" -> NavigationStarted(viewId, json.text("url") ?: return null)
                "pictureWritten" -> PictureWritten(viewId, json.text("path") ?: return null, json.boolean("isComplete"))
                "sourceWritten" -> SourceWritten(viewId, json.text("path") ?: return null, json.boolean("isComplete"))
                "passkeysExported" -> PasskeysExported(if ("passkeys" in json) json.objects("passkeys") else null)
                "passkeysImported" -> PasskeysImported(json.int("count"))
                "extensionPopupOpened" -> ExtensionPopupOpened(
                    viewId,
                    json.long("owner") ?: return null,
                    json.text("extension") ?: return null,
                    json.int("height") ?: 0,
                )
                "extensionPopupResized" -> ExtensionPopupResized(viewId, json.int("height") ?: 0)
                "extensionPopupReady" -> ExtensionPopupReady(viewId)
                "extensionPopupClosed" -> ExtensionPopupClosed(viewId)
                "pageCrashed" -> PageCrashed(viewId, json.boolean("ranOutOfMemory"))
                "inputMethodChanged" -> InputMethodChanged(viewId, parseInputMethodState(json))
                "findResult" -> FindResult(viewId, json.int("current") ?: 0, json.int("total"))
                "wakeLockChanged" -> WakeLockChanged(viewId, json.boolean("isHeld"))
                "fullscreenChanged" -> FullscreenChanged(viewId, json.boolean("isFullscreen"))
                "validationMessage" -> ValidationMessage(
                    viewId,
                    json.int("x") ?: 0,
                    json.int("y") ?: 0,
                    json.text("message").orEmpty(),
                )
                "contextMenu" -> ContextMenuRequested(viewId, parseContextMenu(json))
                "colorPicker" -> ColorPickerRequested(
                    viewId,
                    json.long("picker") ?: return null,
                    json.int("color") ?: 0,
                )
                "colorPickerWithdrawn" -> ColorPickerWithdrawn(viewId)
                "accessibilityTree" -> AccessibilityTree(viewId, placeOnPage(json.objects("nodes").mapNotNull(::parsePageNode)))
                "accessibilityTreeChanged" -> AccessibilityTreeChanged(viewId)
                "accessibilityFocusChanged" -> AccessibilityFocusChanged(viewId, json.long("node") ?: return null)
                "question" -> QuestionAsked(parseQuestion(json) ?: return null)
                "questionWithdrawn" -> QuestionWithdrawn(json.long("id") ?: return null)
                "installedExtensions" -> ExtensionsInstalled(parseInstalledExtensions(json))
                "extensionButtons" -> ExtensionButtonsChanged(parseExtensionButtons(json))
                "extensionNotice" -> ExtensionNotice(json.text("title").orEmpty(), json.text("text").orEmpty())
                "chooseExtension" -> ExtensionWanted
                "clipboardSet" -> ClipboardSet(json.text("text"), json.text("html"), json.text("image"))
                "downloadChanged" -> DownloadChanged(parseDownload(json) ?: return null)
                "downloadRemoved" -> DownloadRemoved(json.long("id") ?: return null)
                "notificationShown" -> NotificationShown(parseNotification(json) ?: return null)
                "notificationClosed" -> NotificationClosed(json.long("id") ?: return null)
                "mediaSessionChanged" -> MediaSessionChanged(json.objectAt("session")?.let(::parseMediaSession))
                "positionWatchStarted" -> PositionWatchStarted(json.long("watch") ?: return null)
                "positionWatchStopped" -> PositionWatchStopped(json.long("watch") ?: return null)
                "searchSuggestions" -> SearchSuggestions(json.long("request") ?: return null, json.text("body"))
                "snapshotTaken" -> SnapshotTaken(viewId, json.text("path"))
                "pageEdgesChanged" -> PageEdgesChanged(viewId, PageEdges(json.int("top") ?: 0, json.int("bottom") ?: 0))
                "autofillFieldEntered" ->
                    AutofillFieldEntered(viewId, json.text("origin").orEmpty(), json.text("field").orEmpty())
                "autofillFieldsSubmitted" ->
                    AutofillFieldsSubmitted(viewId, json.text("origin").orEmpty(), json.texts("fields").zip(json.texts("values")).toMap())
                "manifestFound" -> ManifestFound(viewId, json.text("url"))
                "passkeyPromptDismissed" -> PasskeyPromptDismissed(viewId)
                "pictureInPictureOpened" ->
                    PictureInPictureOpened(viewId, json.long("owner") ?: return null, json.int("width") ?: 0, json.int("height") ?: 0)
                "pictureInPictureVideoChanged" ->
                    PictureInPictureVideoChanged(viewId, json.int("width") ?: 0, json.int("height") ?: 0)
                "pictureInPictureClosed" -> PictureInPictureClosed(viewId)
                "error" -> Failure(json.text("message").orEmpty())
                else -> null
            }
        }
    }
}

private inline fun <reified T : Enum<T>> ordinalOrNull(value: Int?): T? = value?.let { enumValues<T>().getOrNull(it) }

private inline fun <reified T : Enum<T>> JsonObject.ordinals(key: String): Set<T> =
    array(key).mapNotNull { ordinalOrNull<T>((it as? JsonPrimitive)?.intOrNull) }.toSet()

private fun parsePageState(json: JsonObject): PageState {
    val state = json.objectAt("state") ?: return PageState()
    return PageState(
        url = state.text("url").orEmpty(),
        displayedUrl = state.text("displayedUrl").orEmpty(),
        title = state.text("title").orEmpty(),
        isLoading = state.boolean("isLoading"),
        canGoBack = state.boolean("canGoBack"),
        canGoForward = state.boolean("canGoForward"),
        zoomLevel = state.double("zoomLevel") ?: 1.0,
        isMuted = state.boolean("isMuted"),
        hasCrashed = state.boolean("hasCrashed"),
        ranOutOfMemory = state.boolean("ranOutOfMemory"),
        backgroundColor = state.int("backgroundColor") ?: 0,
        site = state.text("site"),
        origin = state.text("origin"),
        indicators = state.ordinals("indicators"),
        permissions = state.objects("permissions").mapNotNull { row ->
            SitePermission(
                Permission.fromEngineName(row.text("name")) ?: return@mapNotNull null,
                ordinalOrNull<PermissionDecision>(row.int("decision")),
                row.boolean("isRequested"),
            )
        },
    )
}

private fun parseInputMethodState(json: JsonObject) = InputMethodState(
    isEnabled = json.boolean("isEnabled"),
    isSensitive = json.boolean("isSensitive"),
    mode = InputMethodState.Mode.entries.find { it.name.equals(json.text("mode"), ignoreCase = true) }
        ?: InputMethodState.Mode.Text,
    cursor = json.int("cursor") ?: 0,
    anchor = json.int("anchor") ?: 0,
    textBefore = json.text("textBefore").orEmpty(),
    textAfter = json.text("textAfter").orEmpty(),
    selection = json.objectAt("selection")?.let { selection ->
        val start = selection.objectAt("start")?.let(::parseSelectionEnd)
        val end = selection.objectAt("end")?.let(::parseSelectionEnd)
        if (start != null && end != null) TextSelection(start, end) else null
    },
)

private fun parseSelectionEnd(json: JsonObject): SelectionEnd? {
    return SelectionEnd(json.int("x") ?: return null, json.int("y") ?: return null, json.int("height") ?: return null)
}

private fun parseContextMenu(json: JsonObject) = ContextMenu(
    id = json.long("menu") ?: 0,
    x = json.int("x") ?: 0,
    y = json.int("y") ?: 0,
    isEditable = json.boolean("isEditable"),
    selectedText = json.text("selectedText")?.takeIf { json.boolean("hasSelection") },
    linkUrl = json.text("linkUrl"),
    resourceUrl = json.text("resourceUrl"),
    canCopyImage = json.boolean("canCopyImage"),
    media = json.objectAt("media")?.let { media ->
        ContextMenu.Media(
            isVideo = media.boolean("isVideo"),
            isPlaying = media.boolean("isPlaying"),
            isMuted = media.boolean("isMuted"),
            isLooping = media.boolean("isLooping"),
            hasControls = media.boolean("hasControls"),
            url = media.text("url"),
        )
    },
)

/**
 * The engine counts the place of a node from the corner of its nearest ancestor that has one, so that few nodes change when a
 * page scrolls. This counts them from the corner of the page area. An ancestor is always before the nodes below it.
 */
private fun placeOnPage(nodes: List<PageNode>): List<PageNode> {
    val corners = HashMap<Long, Pair<Int, Int>>()
    return nodes.map { node ->
        val (left, top) = corners[node.parentId] ?: (0 to 0)
        val hasPlace = node.x != 0 || node.y != 0 || node.width != 0 || node.height != 0
        val placed = if (hasPlace) node.copy(x = left + node.x, y = top + node.y) else node
        corners[node.id] = if (hasPlace) placed.x to placed.y else left to top
        placed
    }
}

private fun parsePageNode(json: JsonObject): PageNode? {
    return PageNode(
        id = json.long("id") ?: return null,
        parentId = json.long("parent") ?: -1,
        children = json.array("children").mapNotNull { (it as? JsonPrimitive)?.content?.toLongOrNull() },
        role = json.text("role").orEmpty(),
        name = json.text("name").orEmpty(),
        display = json.text("display").orEmpty(),
        x = json.int("x") ?: 0,
        y = json.int("y") ?: 0,
        width = json.int("width") ?: 0,
        height = json.int("height") ?: 0,
        headingLevel = json.int("headingLevel") ?: 0,
        url = json.text("url").orEmpty(),
        description = json.text("description").orEmpty(),
        value = json.text("value").orEmpty(),
        isFocused = json.boolean("isFocused"),
        isDisabled = json.boolean("isDisabled"),
        isClickable = json.boolean("isClickable"),
        isSelected = json.boolean("isSelected"),
        checked = json.int("checked") ?: 0,
        expanded = json.int("expanded") ?: 0,
        language = json.text("language").orEmpty(),
    )
}

private fun parseSelectItem(json: JsonObject) = SelectItem(
    id = json.long("id"),
    label = json.text("label").orEmpty(),
    isSelected = json.boolean("isSelected"),
    isDisabled = json.boolean("isDisabled"),
    group = json.text("group"),
    isSeparator = json.boolean("isSeparator"),
)

private fun parseQuestion(json: JsonObject): Question? {
    val id = json.long("id") ?: return null
    val viewId = json.long("view")
    val origin = json.text("origin").orEmpty()
    val message = json.text("message").orEmpty()
    val url = json.text("url").orEmpty()
    return when (json.text("question")) {
        "alert" -> Question.Alert(id, viewId, origin, message)
        "confirm" -> Question.Confirm(id, viewId, origin, message)
        "prompt" -> Question.Prompt(id, viewId, origin, message, json.text("defaultValue").orEmpty())
        "leavePage" -> Question.LeavePage(id, viewId)
        "openExternalApplication" ->
            Question.OpenExternalApplication(id, viewId, url, origin, json.text("application").orEmpty())
        "signIn" -> Question.SignIn(id, viewId, url)
        "paste" -> Question.Paste(id, viewId)
        "permission" -> Question.AskPermission(
            id,
            viewId,
            Permission.fromEngineName(json.text("permission")) ?: return null,
            origin,
            json.boolean("isDeniedBySystem"),
        )
        "passkeyChoice" -> Question.PasskeyChoice(
            id,
            viewId,
            Question.PasskeyChoice.Kind.entries.find { it.name.equals(json.text("kind"), ignoreCase = true) } ?: return null,
            json.text("site").orEmpty(),
            json.texts("options"),
        )
        "passkeySecret" ->
            Question.PasskeySecret(id, viewId, json.text("site").orEmpty(), json.boolean("isNew"))
        "date" -> Question.PickDate(
            id,
            viewId,
            json.text("type").orEmpty(),
            json.text("value").orEmpty(),
            json.text("minimum").orEmpty(),
            json.text("maximum").orEmpty(),
        )
        "select" -> Question.Select(id, viewId, json.objects("items").map(::parseSelectItem))
        "files" -> Question.PickFiles(id, viewId, json.texts("types"), json.boolean("allowsMultiple"))
        "captureAuthorization" ->
            Question.CaptureAuthorization(id, Permission.fromEngineName(json.text("device")) ?: return null)
        "extensionInstall" -> Question.InstallExtension(
            id,
            json.text("title").orEmpty(),
            json.text("version").orEmpty(),
            parseExtensionRights(json, "groups"),
            json.boolean("isSigned"),
            json.boolean("isUpdate"),
        )
        "extensionPermissions" ->
            Question.GrantExtensionRights(id, json.text("title").orEmpty(), parseExtensionRights(json, "groups"))
        "mediaKeys" -> Question.MediaKeys(id, viewId, origin, json.text("request")?.let(::jsonObjectOf) ?: return null)
        "clipboard" -> Question.ReadClipboard(id)
        "downloadPath" -> Question.DownloadPath(id, json.text("file").orEmpty())
        "position" -> Question.Position(id)
        "externalHandler" -> Question.ExternalHandler(id, url)
        "externalLaunch" -> Question.ExternalLaunch(id, json.long("handler") ?: 0, url)
        "clearHistory" -> Question.ClearHistory(id, json.long("since") ?: 0)
        else -> null
    }
}

private fun parseDownload(json: JsonObject): DownloadState? {
    return DownloadState(
        id = json.long("id") ?: return null,
        isPrivate = json.boolean("isPrivate"),
        url = json.text("url").orEmpty(),
        destination = json.text("destination").orEmpty(),
        status = DownloadState.Status.entries.find { it.engineName == json.text("status") } ?: return null,
        downloadedSize = json.long("downloadedSize") ?: 0,
        totalSize = json.long("totalSize"),
        bytesPerSecond = json.long("bytesPerSecond"),
        error = json.text("error"),
        canResume = json.boolean("canResume"),
        canRetry = json.boolean("canRetry"),
        createdAt = json.long("createdAt") ?: 0,
    )
}

private fun parseNotification(json: JsonObject): WebNotification? {
    return WebNotification(
        id = json.long("id") ?: return null,
        replaces = json.long("replaces"),
        title = json.text("title").orEmpty(),
        body = json.text("body").orEmpty(),
        tag = json.text("tag").orEmpty(),
        site = json.text("site").orEmpty(),
        isSilent = json.boolean("isSilent"),
        icon = json.text("icon"),
    )
}

private fun parseMediaSession(json: JsonObject) = MediaSessionState(
    title = json.text("title").orEmpty(),
    artist = json.text("artist").orEmpty(),
    album = json.text("album").orEmpty(),
    playback = ordinalOrNull<MediaSessionState.Playback>(json.int("playbackState")) ?: MediaSessionState.Playback.None,
    duration = json.double("duration"),
    position = json.double("position"),
    playbackRate = json.double("playbackRate") ?: 1.0,
    actions = json.ordinals("actions"),
    artwork = json.text("artwork"),
)
