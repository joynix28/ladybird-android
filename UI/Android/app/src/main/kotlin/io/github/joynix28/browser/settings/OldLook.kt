// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import io.github.joynix28.browser.engine.boolean
import io.github.joynix28.browser.engine.text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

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

    private val corners = mapOf("Slight" to Corners.Soft, "VeryRound" to Corners.Round)

    fun update(saved: JsonObject): JsonObject {
        val look = saved.toMutableMap()
        fun put(key: String, value: Enum<*>?) {
            if (value != null) look[key] = JsonPrimitive(value.name)
        }
        // Until beta 14, there was one color instead of a water.
        if ("water" !in saved) put("water", waters[saved.text("accent")])
        saved["customAccent"]?.let { look.putIfAbsent("customColor", it) }
        put("icon", icons[saved.text("icon")])
        put("corners", corners[saved.text("corners")])
        if (saved.boolean("hasLargeButtons") || saved.text("buttonSize") == "Huge") put("buttonSize", ButtonSize.Large)
        // Until beta 13, the toolbar, the tabs and the new tab each had a part of their own.
        (saved["toolbar"] as? JsonObject)?.let { updateToolbar(it, look) }
        if ((saved["tabs"] as? JsonObject)?.text("layout") == TabsLayout.List.name) put("tabsLayout", TabsLayout.List)
        (saved["newTab"] as? JsonObject)?.let { newTab -> look.putIfAbsent("home", updateHome(newTab)) }
        // In beta 14, each thing in a new tab was on or off, and there was one button to choose.
        (look["home"] as? JsonObject)?.let { look["home"] = updateBlocks(it) }
        if ("shortcut" in saved && "toolbarButtons" !in saved) {
            val buttons = listOfNotNull("Back", "Forward", (saved["shortcut"] as? JsonPrimitive)?.contentOrNull, "Tabs", "Menu")
            look["toolbarButtons"] = JsonArray(buttons.map(::JsonPrimitive))
        }
        return JsonObject(look)
    }

    private fun updateToolbar(toolbar: JsonObject, look: MutableMap<String, JsonElement>) {
        toolbar["position"]?.let { look.putIfAbsent("toolbarPosition", it) }
        toolbar["showsWholeAddress"]?.let { look.putIfAbsent("showsWholeAddress", it) }
        val before = toolbar["before"] as? JsonArray ?: JsonArray(listOf(JsonPrimitive("Back")))
        val after = toolbar["after"] as? JsonArray ?: JsonArray(listOf(JsonPrimitive("Tabs"), JsonPrimitive("Menu")))
        if ("before" !in toolbar && "after" !in toolbar) return
        look.putIfAbsent("toolbarLayout", JsonPrimitive(ToolbarLayout.Simple.name))
        look.putIfAbsent("toolbarButtons", JsonArray(before + after))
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
            listOf("showsClock", "showsBookmarks").forEach { key -> newTab[key]?.let { put(key, it) } }
            newTab["showsMostVisited"]?.let { put("showsShortcuts", it) }
            newTab["showsIconTitles"]?.let { put("showsSiteNames", it) }
            val size = when ((newTab["iconSize"] as? JsonPrimitive)?.intOrNull ?: return@buildMap) {
                in 0..49 -> ButtonSize.Small
                in 50..63 -> ButtonSize.Normal
                else -> ButtonSize.Large
            }
            put("siteSize", JsonPrimitive(size.name))
        },
    )
}
