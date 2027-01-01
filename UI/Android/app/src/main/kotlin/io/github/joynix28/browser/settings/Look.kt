package io.github.joynix28.browser.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

/** Where the colors of the browser come from. */
@Serializable
enum class Accent(val argb: Int?) {
    /** The colors of the wallpaper. */
    Wallpaper(null),
    Teal(0xFF17807A.toInt()),
    Blue(0xFF2F6BFF.toInt()),
    Indigo(0xFF5B5BD6.toInt()),
    Violet(0xFF8E4EC6.toInt()),
    Pink(0xFFD6409F.toInt()),
    Red(0xFFE5484D.toInt()),
    Orange(0xFFF76B15.toInt()),
    Yellow(0xFFD9A400.toInt()),
    Lime(0xFF7CB518.toInt()),
    Green(0xFF2B9A66.toInt()),
    Cyan(0xFF0797B9.toInt()),
    Brown(0xFFA07553.toInt()),
    Gray(0xFF7D8590.toInt()),

    /** [Look.customAccent] */
    Custom(null),
}

/** How much of the accent the colors have. */
@Serializable
enum class Palette { Balanced, Vivid, Playful, Muted, Monochrome }

@Serializable
enum class Corners(val factor: Float) { Square(0f), Slight(0.4f), Round(1f), VeryRound(1.5f) }

/** The letters of the browser. Pages have their own. */
@Serializable
enum class TypeFace { Elegant, System }

@Serializable
enum class ButtonSize(val target: Int, val icon: Int) { Small(40, 20), Medium(48, 24), Large(56, 30), Huge(64, 36) }

@Serializable
enum class ToolbarPosition { Bottom, Top }

/** What there can be a button for in the toolbar. */
@Serializable
enum class ToolbarButton { Back, Forward, Home, NewTab, NewPrivateTab, Tabs, Bookmark, Bookmarks, History, Downloads, Share, Find, Reader, Menu }

@Serializable
enum class TabsLayout { Grid, List, Cards }

@Serializable
enum class ButtonPlace { Start, Center, End, Top }

@Serializable
enum class Backdrop { Plain, Glow, Aurora, Mesh }

@Serializable
enum class IconShape { Circle, Rounded, Square, Cookie, Clover, Sunny }

@Serializable
enum class MenuLayout { List, Grid }

@Serializable
data class ToolbarLook(
    val position: ToolbarPosition = ToolbarPosition.Bottom,
    /** Whether the toolbar is a shape of its own over the color around it, and not a part of the edge of the screen. */
    val isFloating: Boolean = true,
    val showsWholeAddress: Boolean = false,
    val centersAddress: Boolean = true,
    val before: List<ToolbarButton> = listOf(ToolbarButton.Back),
    val after: List<ToolbarButton> = listOf(ToolbarButton.Tabs, ToolbarButton.Menu),
) {
    val buttons: List<ToolbarButton> get() = before + after

    /** What the toolbar cannot be without, as nothing else leads to the settings that bring it back. */
    fun withMenu(): ToolbarLook = if (ToolbarButton.Menu in buttons) this else copy(after = after + ToolbarButton.Menu)
}

@Serializable
data class TabsLook(
    val layout: TabsLayout = TabsLayout.Grid,
    /** How many tabs are next to each other, or 0 for as many as fit. */
    val columns: Int = 0,
    val showsPictures: Boolean = true,
    val newestFirst: Boolean = false,
    val newTabButton: ButtonPlace = ButtonPlace.Center,
    val barPosition: ToolbarPosition = ToolbarPosition.Top,
)

@Serializable
data class NewTabLook(
    val backdrop: Backdrop = Backdrop.Aurora,
    val showsLogo: Boolean = false,
    val showsClock: Boolean = false,
    /** What a new tab says, or nothing for the words of the browser. */
    val greeting: String = "",
    val iconShape: IconShape = IconShape.Rounded,
    val iconSize: Int = DEFAULT_ICON_SIZE,
    val showsBookmarks: Boolean = true,
    val showsMostVisited: Boolean = true,
    val showsIconTitles: Boolean = true,
) {
    companion object {
        const val DEFAULT_ICON_SIZE = 56
        val ICON_SIZES = 40..88
    }
}

/** How the user wants the browser to look. Each part has a default, so that an older version reads what a later one wrote. */
@Serializable
data class Look(
    val accent: Accent = Accent.Indigo,
    val customAccent: Int = DEFAULT_CUSTOM_ACCENT,
    val palette: Palette = Palette.Balanced,
    /** Whether dark pages of the browser are black, which takes less power on most screens. */
    val isBlack: Boolean = false,
    val corners: Corners = Corners.Round,
    val typeFace: TypeFace = TypeFace.Elegant,
    val buttonSize: ButtonSize = ButtonSize.Medium,
    val toolbar: ToolbarLook = ToolbarLook(),
    val tabs: TabsLook = TabsLook(),
    val newTab: NewTabLook = NewTabLook(),
    val menu: MenuLayout = MenuLayout.List,
) {
    val accentColor: Int? get() = if (accent == Accent.Custom) customAccent else accent.argb

    fun toJson(): String = json.encodeToString(this)

    /** The same look, with what does not fit put right. */
    private fun checked() = copy(
        toolbar = toolbar.withMenu().run {
            val first = before.distinct().take(MAXIMUM_BUTTONS)
            copy(before = first, after = (after.distinct() - first.toSet()).take(MAXIMUM_BUTTONS))
        }.withMenu(),
        tabs = tabs.copy(columns = tabs.columns.coerceIn(0, MAXIMUM_COLUMNS)),
        newTab = newTab.copy(
            greeting = newTab.greeting.take(MAXIMUM_GREETING_LENGTH),
            iconSize = newTab.iconSize.coerceIn(NewTabLook.ICON_SIZES),
        ),
        customAccent = customAccent or OPAQUE,
    )

    companion object {
        const val MAXIMUM_BUTTONS = 4
        const val MAXIMUM_COLUMNS = 4
        const val MAXIMUM_GREETING_LENGTH = 80
        private const val OPAQUE = 0xFF000000.toInt()
        private const val DEFAULT_CUSTOM_ACCENT = 0xFF17807A.toInt()

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = false
        }

        /** Reads what [toJson] wrote, or returns null if it is anything else. */
        fun fromJson(text: String): Look? = try {
            json.decodeFromString<Look>(text).checked()
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

        private const val CODE_PREFIX = "elytre-look:"

        /** Reads a look that someone shared, which [Look.toCode] made, wherever it is in the text. */
        fun fromCode(text: String): Look? {
            val code = Regex("$CODE_PREFIX([A-Za-z0-9_-]{1,8000})").find(text)?.groupValues?.get(1) ?: return null
            return try {
                val bytes = Base64.getUrlDecoder().decode(code)
                fromJson(bytes.inflate())
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: DataFormatException) {
                null
            }
        }

        private fun ByteArray.inflate(): String {
            val inflater = Inflater()
            try {
                inflater.setInput(this)
                // A few bytes can stand for a lot of them, and what was shared can come from anyone.
                val output = ByteArray(MAXIMUM_JSON_SIZE)
                return String(output, 0, inflater.inflate(output), Charsets.UTF_8)
            } finally {
                inflater.end()
            }
        }

        private const val MAXIMUM_JSON_SIZE = 16 * 1024
    }

    /** The look as a short text, for someone else to paste. */
    fun toCode(): String {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            deflater.setInput(toJson().toByteArray())
            deflater.finish()
            val output = ByteArray(MAXIMUM_JSON_SIZE)
            val size = deflater.deflate(output)
            return CODE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(output.copyOf(size))
        } finally {
            deflater.end()
        }
    }
}

/** Looks to start from. */
enum class LookPreset(val look: Look) {
    Classic(Look()),
    Midnight(Look(accent = Accent.Indigo, isBlack = true, newTab = NewTabLook(backdrop = Backdrop.Glow))),
    Ocean(
        Look(
            accent = Accent.Cyan,
            palette = Palette.Vivid,
            toolbar = ToolbarLook(isFloating = true),
            newTab = NewTabLook(backdrop = Backdrop.Aurora, iconShape = IconShape.Circle),
        ),
    ),
    Candy(
        Look(
            accent = Accent.Pink,
            palette = Palette.Playful,
            corners = Corners.VeryRound,
            toolbar = ToolbarLook(isFloating = true, centersAddress = true),
            newTab = NewTabLook(backdrop = Backdrop.Mesh, iconShape = IconShape.Cookie),
        ),
    ),
    Forest(
        Look(
            accent = Accent.Green,
            newTab = NewTabLook(backdrop = Backdrop.Aurora, iconShape = IconShape.Clover, showsClock = true, showsLogo = false),
        ),
    ),
    Paper(
        Look(
            accent = Accent.Brown,
            palette = Palette.Muted,
            corners = Corners.Slight,
            toolbar = ToolbarLook(position = ToolbarPosition.Top),
            tabs = TabsLook(layout = TabsLayout.List),
            newTab = NewTabLook(iconShape = IconShape.Square, showsLogo = false),
        ),
    ),
    Terminal(
        Look(
            accent = Accent.Lime,
            palette = Palette.Vivid,
            isBlack = true,
            corners = Corners.Square,
            toolbar = ToolbarLook(showsWholeAddress = true),
            tabs = TabsLook(layout = TabsLayout.List, showsPictures = false),
            newTab = NewTabLook(iconShape = IconShape.Square, showsLogo = false, showsClock = true),
        ),
    ),
    OneHand(
        Look(
            accent = Accent.Blue,
            buttonSize = ButtonSize.Large,
            toolbar = ToolbarLook(
                before = listOf(ToolbarButton.Back),
                after = listOf(ToolbarButton.NewTab, ToolbarButton.Tabs, ToolbarButton.Menu),
            ),
            tabs = TabsLook(barPosition = ToolbarPosition.Bottom, newTabButton = ButtonPlace.Center),
        ),
    ),
}
