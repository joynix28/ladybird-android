// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * The water that the browser lies on, which all of its colors come from.
 *
 * @param deep the color far from the shore.
 * @param middle the color on the way there.
 * @param shallow the color at the shore.
 * @param sand the color of the ground that is dry.
 */
@Serializable
enum class Water(val deep: Int, val middle: Int, val shallow: Int, val sand: Int) {
    Lagoon(0xFF00465E.toInt(), 0xFF009FA8.toInt(), 0xFF86EBDC.toInt(), 0xFFFFE3A8.toInt()),
    Coral(0xFF7A2540.toInt(), 0xFFF4746C.toInt(), 0xFFFFC9B0.toInt(), 0xFFFFE9C9.toInt()),
    Dusk(0xFF22234F.toInt(), 0xFFB4567F.toInt(), 0xFFFFAE72.toInt(), 0xFFFFDC9E.toInt()),
    Mangrove(0xFF0E3B30.toInt(), 0xFF2C9168.toInt(), 0xFFB4E6AE.toInt(), 0xFFF3E6A9.toInt()),
    Glacier(0xFF2A568A.toInt(), 0xFF7FB6DF.toInt(), 0xFFDDF2FA.toInt(), 0xFFE6DDF7.toInt()),
    Abyss(0xFF020A18.toInt(), 0xFF07506F.toInt(), 0xFF2FD3C9.toInt(), 0xFFB9F3E4.toInt()),

    /** The colors of the wallpaper. */
    Wallpaper(0, 0, 0, 0),

    /** The colors around [Look.customColor]. */
    Custom(0, 0, 0, 0),
}

/** The icon that the browser has among the other applications. */
@Serializable
enum class AppIcon(
    /** The name of it in the manifest. NB: Another name would take the icon off the home screen of whoever has it there. */
    val alias: String,
) {
    Lagoon("IconGreen"),
    Deep("IconDark"),
    Night("IconOrange"),
    Sand("IconLight"),
}

@Serializable
enum class ToolbarPosition { Bottom, Top }

@Serializable
enum class ToolbarLayout {
    /** The address, the tabs and the menu in one row. */
    Simple,

    /** A row for the address, and a row for the buttons. */
    Expanded,
}

/** What there can be a button for, in the toolbar and in the menu. */
@Serializable
enum class Command {
    Back,
    Forward,
    Reload,
    Home,
    NewTab,
    NewPrivateTab,
    Tabs,
    Menu,
    Share,
    Bookmark,
    Find,
    Reader,
    Listen,
    CopyText,
    Desktop,
    Scan,
    AddShortcut,
    AddToHomeScreen,
    Source,
    Bookmarks,
    History,
    Downloads,
    Passwords,
    Extensions,
    Settings,

    /** Closes the browser, which forgets what the user wants to be forgotten then. */
    Quit,
}

/** What there is to see of a button. */
@Serializable
enum class Labels { Icons, IconsAndNames, Names }

@Serializable
enum class ButtonSize { Small, Normal, Large }

/** The corners of fields, buttons and pictures. */
@Serializable
enum class Corners { Square, Soft, Round }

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

/** What there can be on the shore of a new tab. */
@Serializable
enum class HomeBlock {
    Shortcuts,

    /** The ways to the bookmarks, the history, the downloads and the passwords. */
    Library,
    LastPage,
    Bookmarks,
    History,
}

/** How much of a new tab is water. */
@Serializable
enum class WaterHeight { Low, Half, Full }

/** What a new tab shows. */
@Serializable
data class HomeLook(
    val water: WaterHeight = WaterHeight.Full,
    /** What is below the water, from the top to the bottom. */
    @Serializable(with = HomeBlocks::class)
    val blocks: List<HomeBlock> = listOf(HomeBlock.Shortcuts),
    val siteSize: ButtonSize = ButtonSize.Normal,
    val showsSiteNames: Boolean = true,
    val showsClock: Boolean = false,
    /** Whether the browser says hello. */
    val greets: Boolean = false,
    /** What to call the user, or nothing. It stays on the device. */
    val name: String = "",
    /** Whether the picture that the user chose is behind it, which is in [HomePicture]. */
    val hasPicture: Boolean = false,
    /** The page that the home button opens, or nothing for a new tab. */
    val address: String = "",
    /** Whether a new tab opens that page too. */
    val opensInNewTabs: Boolean = false,
)

/** How the user wants the browser to look. Each part has a default, so that an older version reads what a later one wrote. */
@Serializable
data class Look(
    val water: Water = Water.Lagoon,
    val customColor: Int = DEFAULT_CUSTOM_COLOR,
    /** Whether the water moves. */
    val isWaterMoving: Boolean = true,
    val icon: AppIcon = AppIcon.Lagoon,
    /** Whether dark pages of the browser are black, which takes less power on most screens. */
    val isBlack: Boolean = false,
    val toolbarPosition: ToolbarPosition = ToolbarPosition.Bottom,
    val toolbarLayout: ToolbarLayout = ToolbarLayout.Expanded,
    /** Whether the toolbar has room around it, rather than being a part of the edge of the screen. */
    val isToolbarFloating: Boolean = false,
    @Serializable(with = Commands::class)
    val toolbarButtons: List<Command> = listOf(Command.Back, Command.Forward, Command.NewTab, Command.Tabs, Command.Menu),
    val toolbarLabels: Labels = Labels.Icons,
    /** Whether there is a button for the home page next to the address. */
    val hasHomeButton: Boolean = true,
    val showsWholeAddress: Boolean = false,
    val buttonSize: ButtonSize = ButtonSize.Normal,
    val corners: Corners = Corners.Soft,
    @Serializable(with = Commands::class)
    val menuButtons: List<Command> = MENU,
    val menuLabels: Labels = Labels.IconsAndNames,
    val tabsLayout: TabsLayout = TabsLayout.Grid,
    val home: HomeLook = HomeLook(),
    val gestures: Gestures = Gestures(),
) {
    fun toJson(): String = json.encodeToString(this)

    companion object {
        /** What the menu has to begin with. */
        private val MENU = listOf(
            Command.NewTab, Command.NewPrivateTab, Command.Bookmark, Command.Share,
            Command.Find, Command.Reader, Command.Listen, Command.Desktop,
            Command.Bookmarks, Command.History, Command.Downloads, Command.Passwords,
            Command.AddToHomeScreen, Command.CopyText, Command.Extensions, Command.Settings,
        )

        private const val DEFAULT_CUSTOM_COLOR = 0xFF7A5CD6.toInt()
        private const val OPAQUE = 0xFF000000.toInt()

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            explicitNulls = true
            encodeDefaults = false
        }

        /** Reads what [toJson] wrote in this version or in an earlier one, or returns null if it is anything else. */
        fun fromJson(text: String): Look? = try {
            val saved = json.parseToJsonElement(text) as? JsonObject
            // A color that can be seen through would show what is behind the browser.
            saved?.let { json.decodeFromJsonElement<Look>(OldLook.update(it)) }?.let { it.copy(customColor = it.customColor or OPAQUE) }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

/** The names of things out of a set. What another version of the browser wrote can have names that this one does not know. */
internal abstract class KnownNames<T : Enum<T>>(private val entries: List<T>) : KSerializer<List<T>> {
    private val names = ListSerializer(String.serializer())
    override val descriptor: SerialDescriptor = names.descriptor

    override fun serialize(encoder: Encoder, value: List<T>) = names.serialize(encoder, value.map { it.name })

    override fun deserialize(decoder: Decoder): List<T> =
        names.deserialize(decoder).mapNotNull { name -> entries.find { it.name == name } }.distinct()
}

internal object Commands : KnownNames<Command>(Command.entries)

internal object HomeBlocks : KnownNames<HomeBlock>(HomeBlock.entries)
