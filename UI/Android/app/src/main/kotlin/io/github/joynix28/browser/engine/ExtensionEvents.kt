package io.github.joynix28.browser.engine

import android.util.Base64
import kotlinx.serialization.json.JsonObject

/** What an extension may do, in the words of the engine. */
data class ExtensionRights(val heading: String, val lines: List<String>)

/** An extension that is there, whether it runs or not. */
data class InstalledExtension(
    val id: String,
    val name: String,
    val version: String,
    val isEnabled: Boolean,
    val isRunning: Boolean,
    val isAllowedInPrivateTabs: Boolean,
    val hasOptions: Boolean,
    /** Why it does not run although it is enabled. */
    val error: String?,
    val rights: List<ExtensionRights>,
)

/** What the button of an extension shows. */
data class ExtensionButtonState(
    val title: String,
    /** A few characters, such as how much the extension blocked. */
    val badge: String,
    val isEnabled: Boolean,
    private val lightIcon: PngImage?,
    private val darkIcon: PngImage?,
) {
    fun icon(isDark: Boolean): PngImage? = if (isDark) darkIcon ?: lightIcon else lightIcon ?: darkIcon
}

/** The button of an extension that runs, which opens its own page or does something with the page of the tab. */
data class ExtensionButton(
    val id: String,
    val name: String,
    val kind: Int,
    val hasOptions: Boolean,
    val runsInPrivateTabs: Boolean,
    private val state: ExtensionButtonState,
    private val statesInViews: Map<Long, ExtensionButtonState>,
) {
    /** What the button shows for the page in the view. */
    fun stateIn(viewId: Long?): ExtensionButtonState = statesInViews[viewId] ?: state
}

/** A picture that is the same as another one if its bytes are. */
class PngImage(val bytes: ByteArray) {
    override fun equals(other: Any?): Boolean = other is PngImage && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = bytes.contentHashCode()
}

internal fun parseInstalledExtensions(json: JsonObject): List<InstalledExtension> = json.objects("extensions").mapNotNull { item ->
    if (item.boolean("removed")) return@mapNotNull null
    InstalledExtension(
        id = item.text("id") ?: return@mapNotNull null,
        name = item.text("name").orEmpty(),
        version = item.text("version").orEmpty(),
        isEnabled = item.boolean("enabled"),
        isRunning = item.boolean("loaded"),
        isAllowedInPrivateTabs = item.boolean("privateBrowsingAllowed"),
        hasOptions = item.boolean("hasOptions"),
        error = item.text("loadError"),
        rights = parseExtensionRights(item, "permissions"),
    )
}

internal fun parseExtensionRights(json: JsonObject, key: String): List<ExtensionRights> =
    json.objects(key).map { group -> ExtensionRights(group.text("heading").orEmpty(), group.texts("lines")) }

internal fun parseExtensionButtons(json: JsonObject): List<ExtensionButton> = json.objects("buttons").mapNotNull { item ->
    ExtensionButton(
        id = item.text("id") ?: return@mapNotNull null,
        name = item.text("name").orEmpty(),
        kind = item.int("kind") ?: 0,
        hasOptions = item.boolean("hasOptions"),
        runsInPrivateTabs = item.boolean("runsInPrivateTabs"),
        state = parseExtensionButtonState(item.objectAt("state") ?: return@mapNotNull null),
        statesInViews = item.objects("tabs").mapNotNull { tab ->
            val view = tab.long("view") ?: return@mapNotNull null
            view to parseExtensionButtonState(tab.objectAt("state") ?: return@mapNotNull null)
        }.toMap(),
    )
}

private fun parseExtensionButtonState(json: JsonObject) = ExtensionButtonState(
    title = json.text("title").orEmpty(),
    badge = json.text("badge").orEmpty(),
    isEnabled = json.boolean("isEnabled"),
    lightIcon = json.image("icon"),
    darkIcon = json.image("darkIcon"),
)

private fun JsonObject.image(key: String): PngImage? = try {
    text(key)?.let { PngImage(Base64.decode(it, Base64.DEFAULT)) }
} catch (_: IllegalArgumentException) {
    null
}
