package io.github.joynix28.browser.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The color of the buttons, the links and what is switched on. Everything else of the browser is black, white or gray. */
@Serializable
enum class Accent(val argb: Int?) {
    Green(0xFF0B6B4B.toInt()),
    Blue(0xFF1D5FC2.toInt()),
    Turquoise(0xFF0B7A80.toInt()),
    Purple(0xFF6A4FA3.toInt()),
    Pink(0xFFAF3A73.toInt()),
    Red(0xFFB4362D.toInt()),
    Orange(0xFFB3590E.toInt()),
    Gray(0xFF4B5654.toInt()),

    /** The color of the wallpaper. */
    Wallpaper(null),

    /** [Look.customAccent] */
    Custom(null),
}

/** The icon that the browser has among the other applications. */
@Serializable
enum class AppIcon { Green, Light, Dark, Orange }

@Serializable
enum class ToolbarPosition { Bottom, Top }

@Serializable
enum class ToolbarLayout {
    /** The address, the tabs and the menu in one row. */
    Simple,

    /** A row for the address, and a row for the buttons. */
    Expanded,
}

/** What there can be a button for next to the address. */
@Serializable
enum class ToolbarButton { NewTab, Share, Bookmark, Home, Back, Forward, Reload, Find, Reader, Downloads }

@Serializable
enum class TabsLayout { Grid, List }

/** What the user does with the page and the toolbar by moving a finger. */
@Serializable
data class Gestures(
    val pullsToReload: Boolean = true,
    val hidesToolbar: Boolean = false,
    val swipesBetweenTabs: Boolean = true,
    val swipesUpToTabs: Boolean = true,
)

/** What a new tab shows. */
@Serializable
data class HomeLook(
    val showsShortcuts: Boolean = true,
    val showsLastPage: Boolean = true,
    val showsBookmarks: Boolean = true,
    val showsHistory: Boolean = false,
    val showsClock: Boolean = false,
    /** Whether the picture that the user chose is behind it, which is in [HomePicture]. */
    val hasPicture: Boolean = false,
    /** The page that the home button opens, or nothing for a new tab. */
    val address: String = "",
)

/** How the user wants the browser to look. Each part has a default, so that an older version reads what a later one wrote. */
@Serializable
data class Look(
    val accent: Accent = Accent.Green,
    val customAccent: Int = DEFAULT_CUSTOM_ACCENT,
    val icon: AppIcon = AppIcon.Green,
    /** Whether dark pages of the browser are black, which takes less power on most screens. */
    val isBlack: Boolean = false,
    val toolbarPosition: ToolbarPosition = ToolbarPosition.Bottom,
    val toolbarLayout: ToolbarLayout = ToolbarLayout.Expanded,
    /** The button next to the address in the simple toolbar, if there is one. */
    val shortcut: ToolbarButton? = ToolbarButton.NewTab,
    val showsWholeAddress: Boolean = false,
    val hasLargeButtons: Boolean = false,
    val tabsLayout: TabsLayout = TabsLayout.Grid,
    val home: HomeLook = HomeLook(),
    val gestures: Gestures = Gestures(),
) {
    val accentColor: Int? get() = if (accent == Accent.Custom) customAccent else accent.argb

    fun toJson(): String = json.encodeToString(this)

    companion object {
        private const val DEFAULT_CUSTOM_ACCENT = 0xFF0B6B4B.toInt()
        private const val OPAQUE = 0xFF000000.toInt()

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            explicitNulls = true
            encodeDefaults = false
        }

        /** Reads what [toJson] wrote, or returns null if it is anything else. */
        fun fromJson(text: String): Look? = try {
            // A color that can be seen through would show what is behind the browser.
            json.decodeFromString<Look>(text).let { it.copy(customAccent = it.customAccent or OPAQUE) }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
