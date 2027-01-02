// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ButtonSize
import io.github.joynix28.browser.settings.Command
import io.github.joynix28.browser.settings.Labels
import io.github.joynix28.browser.settings.Look

/** Which buttons there are in the toolbar and in the menu, in which order, and what there is to see of them. */
@Composable
fun ButtonSettings(settings: BrowserSettings, actions: SettingsActions) {
    val look = settings.look
    fun change(change: (Look) -> Look) = actions.change { it.copy(look = change(it.look)) }
    ListPage(stringResource(R.string.settings_buttons), actions::goBack) {
        item("preview") { LookPreview(look, settings.searchEngine) }
        item("size") {
            Setting(R.string.buttons_size) {
                Segments(ButtonSize.entries, look.buttonSize, { size -> change { it.copy(buttonSize = size) } }, { stringResource(it.label) }, { "size_${it.name}" })
            }
        }
        title(R.string.customize_toolbar)
        item("toolbar-labels") { LabelChoice(look.toolbarLabels, "toolbar") { labels -> change { it.copy(toolbarLabels = labels) } } }
        item("home-button") {
            SwitchRow(
                stringResource(R.string.home_button),
                look.hasHomeButton,
                { isOn -> change { it.copy(hasHomeButton = isOn) } },
                detail = stringResource(R.string.home_button_text),
            )
        }
        commands("toolbar", look.toolbarButtons, MAXIMUM_IN_TOOLBAR) { buttons -> change { it.copy(toolbarButtons = buttons) } }
        title(R.string.action_menu)
        item("menu-labels") { LabelChoice(look.menuLabels, "menu") { labels -> change { it.copy(menuLabels = labels) } } }
        commands("menu", look.menuButtons, Command.entries.size) { buttons -> change { it.copy(menuButtons = buttons) } }
    }
}

/** More buttons than these do not fit next to each other on a narrow phone. */
private const val MAXIMUM_IN_TOOLBAR = 7

/** What the menu cannot lead to, as it is in the menu itself. */
private val NOT_IN_MENU = setOf(Command.Menu, Command.Tabs, Command.Back, Command.Forward, Command.Reload)

/** All buttons, with those that are there first and in their order. */
private fun GroupedList.commands(place: String, chosen: List<Command>, maximum: Int, onChange: (List<Command>) -> Unit) {
    val possible = if (place == "menu") Command.entries - NOT_IN_MENU else Command.entries
    items(chosen + (possible - chosen.toSet()), key = { "$place-${it.name}" }) { command ->
        OrderedSwitch(
            stringResource(command.label),
            command,
            chosen,
            onChange,
            "${place}_button_${command.name}",
            icon = command.icon,
            // NB: Without the menu, there would be no way back here.
            isFixed = command == Command.Menu || command !in chosen && chosen.size >= maximum,
        )
    }
}

@Composable
private fun LabelChoice(selected: Labels, place: String, onSelect: (Labels) -> Unit) =
    Segments(Labels.entries, selected, onSelect, { stringResource(it.label) }, { "${place}_labels_${it.name}" })

/** Something that can be there or not, and that can change places with its neighbors. */
@Composable
fun <T> OrderedSwitch(
    title: String,
    item: T,
    chosen: List<T>,
    onChange: (List<T>) -> Unit,
    tag: String,
    @DrawableRes icon: Int? = null,
    isFixed: Boolean = false,
) {
    val index = chosen.indexOf(item)
    fun move(offset: Int) = onChange(chosen.toMutableList().apply { add(index + offset, removeAt(index)) })
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (index >= 0) {
            Row(Modifier.padding(start = 8.dp)) {
                IconButton({ move(-1) }, Modifier.testTag("${tag}_up"), enabled = index > 0) {
                    BrowserIcon(R.drawable.ic_arrow_up, stringResource(R.string.home_move_up, title), Modifier.size(20.dp))
                }
                IconButton({ move(1) }, Modifier.testTag("${tag}_down"), enabled = index < chosen.lastIndex) {
                    BrowserIcon(R.drawable.ic_arrow_down, stringResource(R.string.home_move_down, title), Modifier.size(20.dp))
                }
            }
        }
        SwitchRow(
            title,
            index >= 0,
            { isOn -> onChange(if (isOn) chosen + item else chosen - item) },
            Modifier.weight(1f).testTag(tag),
            icon = icon,
            isEnabled = !isFixed,
        )
    }
}

@get:StringRes
val Labels.label: Int
    get() = when (this) {
        Labels.Icons -> R.string.labels_icons
        Labels.IconsAndNames -> R.string.labels_both
        Labels.Names -> R.string.labels_names
    }

@get:StringRes
val ButtonSize.label: Int
    get() = when (this) {
        ButtonSize.Small -> R.string.size_small
        ButtonSize.Normal -> R.string.size_normal
        ButtonSize.Large -> R.string.size_large
    }
