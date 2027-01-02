package io.github.joynix28.browser.settings

import io.github.joynix28.browser.engine.boolean
import io.github.joynix28.browser.engine.text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * What earlier versions wrote down about the look of the browser, in the way that this one reads it.
 *
 * NB: Whoever updates the browser finds it the way it was. A change to [Look] needs its counterpart here, and a sample of what the
 *     version before wrote in LookTest.
 */
internal object OldLook {
    /** The water that is closest to each color that there was. */
    private val waters = mapOf(
        "Green" to Water.Mangrove, "Lime" to Water.Mangrove,
        "Blue" to Water.Glacier, "Indigo" to Water.Glacier, "Gray" to Water.Glacier,
        "Teal" to Water.Lagoon, "Turquoise" to Water.Lagoon, "Cyan" to Water.Lagoon,
        "Violet" to Water.Dusk, "Purple" to Water.Dusk, "Orange" to Water.Dusk, "Yellow" to Water.Dusk, "Brown" to Water.Dusk,
        "Pink" to Water.Coral, "Red" to Water.Coral,
        "Wallpaper" to Water.Wallpaper, "Custom" to Water.Custom,
    )
    private val icons = mapOf("Green" to AppIcon.Lagoon, "Light" to AppIcon.Sand, "Dark" to AppIcon.Deep, "Orange" to AppIcon.Night)

    fun update(saved: JsonObject): JsonObject {
        val look = saved.toMutableMap()
        // Until beta 14, there was one color instead of a water.
        saved.text("accent")?.let(waters::get)?.let { look.putIfAbsent("water", JsonPrimitive(it.name)) }
        saved["customAccent"]?.let { look.putIfAbsent("customColor", it) }
        saved.text("icon")?.let(icons::get)?.let { look["icon"] = JsonPrimitive(it.name) }
        // Until beta 13, the toolbar, the tabs and the new tab each had a part of their own.
        (saved["toolbar"] as? JsonObject)?.let { updateToolbar(it, look) }
        (saved["tabs"] as? JsonObject)?.text("layout")?.let { layout ->
            look.putIfAbsent("tabsLayout", JsonPrimitive(if (layout == TabsLayout.List.name) layout else TabsLayout.Grid.name))
        }
        (saved["newTab"] as? JsonObject)?.let { newTab -> look.putIfAbsent("home", updateHome(newTab)) }
        // In betas 14, each thing in a new tab was on or off.
        (look["home"] as? JsonObject)?.let { look["home"] = updateBlocks(it) }
        if (saved.boolean("hasLargeButtons") || saved.text("buttonSize") == "Huge") look["buttonSize"] = JsonPrimitive(ButtonSize.Large.name)
        // Until then, there was one button to choose, next to those for the tabs and the menu.
        if ("shortcut" in look && "toolbarButtons" !in look) {
            val shortcut = (look["shortcut"] as? JsonPrimitive)?.contentOrNull
            val buttons = listOfNotNull("Back", "Forward", shortcut, "Tabs", "Menu").distinct()
            look["toolbarButtons"] = JsonArray(buttons.map(::JsonPrimitive))
        }
        return JsonObject(look)
    }

    private fun updateToolbar(toolbar: JsonObject, look: MutableMap<String, JsonElement>) {
        toolbar["position"]?.let { look.putIfAbsent("toolbarPosition", it) }
        toolbar["showsWholeAddress"]?.let { look.putIfAbsent("showsWholeAddress", it) }
        val buttons = listOf("before", "after").flatMap { (toolbar[it] as? JsonArray).orEmpty() }
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        if (buttons.isEmpty()) return
        look.putIfAbsent("toolbarLayout", JsonPrimitive(ToolbarLayout.Simple.name))
        // These have a place of their own now.
        val shortcut = (buttons - listOf("Back", "Forward", "Tabs", "Menu")).firstOrNull { name -> Command.entries.any { it.name == name } }
        if (shortcut != null) look.putIfAbsent("shortcut", JsonPrimitive(shortcut))
    }

    private fun updateBlocks(home: JsonObject): JsonObject {
        val isOn = mapOf(
            HomeBlock.Shortcuts to "showsShortcuts",
            HomeBlock.Library to "showsLibrary",
            HomeBlock.LastPage to "showsLastPage",
            HomeBlock.Bookmarks to "showsBookmarks",
            HomeBlock.History to "showsHistory",
        )
        if ("blocks" in home || isOn.values.none(home::contains)) return home
        val usual = setOf(HomeBlock.Shortcuts, HomeBlock.LastPage, HomeBlock.Bookmarks)
        // Only what was not as usual is there.
        val blocks = HomeBlock.entries.filter { block -> home.boolean(isOn.getValue(block), block in usual) }
        return JsonObject(home - isOn.values.toSet() + ("blocks" to JsonArray(blocks.map { JsonPrimitive(it.name) })))
    }

    private fun updateHome(newTab: JsonObject): JsonObject = JsonObject(
        buildMap {
            put("showsClock", JsonPrimitive(newTab.boolean("showsClock")))
            newTab["showsBookmarks"]?.let { put("showsBookmarks", it) }
            newTab["showsMostVisited"]?.let { put("showsShortcuts", it) }
        },
    )
}
